package com.nodeshare.application.service;

import com.nodeshare.domain.allocation.AllocationRequest;
import com.nodeshare.domain.allocation.AllocationStrategy;
import com.nodeshare.domain.allocation.AllocationStrategyType;
import com.nodeshare.domain.allocation.OfferCandidate;
import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.exception.ResourceNotFoundException;
import com.nodeshare.domain.model.Node;
import com.nodeshare.domain.model.NodeStatus;
import com.nodeshare.domain.model.Offer;
import com.nodeshare.domain.model.ResourceVector;
import com.nodeshare.domain.model.ServiceType;
import com.nodeshare.domain.model.User;
import com.nodeshare.domain.repository.NodeRepository;
import com.nodeshare.domain.repository.OfferRepository;
import com.nodeshare.domain.repository.RentalRepository;
import com.nodeshare.domain.repository.UserRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MarketplaceService {

    private final UserRepository users;
    private final NodeRepository nodes;
    private final OfferRepository offers;
    private final RentalRepository rentals;
    private final Map<AllocationStrategyType, AllocationStrategy> strategies;

    public MarketplaceService(UserRepository users, NodeRepository nodes, OfferRepository offers,
            RentalRepository rentals, List<AllocationStrategy> strategies) {
        this.users = users;
        this.nodes = nodes;
        this.offers = offers;
        this.rentals = rentals;
        this.strategies = strategies.stream()
                .collect(Collectors.toUnmodifiableMap(AllocationStrategy::type, Function.identity()));
    }

    @Transactional
    public Node registerNode(Long providerId, ResourceVector capacity, NodeStatus status) {
        requireProvider(providerId);
        return nodes.save(Node.register(providerId, capacity, status));
    }

    @Transactional
    public NodeAvailability updateNode(Long providerId, Long nodeId, Integer cpuUnits, Integer ramMb,
            Integer diskGb, NodeStatus status) {
        Node node = lockOwnedNode(providerId, nodeId);
        ResourceVector allocated = rentals.sumActiveAllocationsByNodeId(nodeId);
        if (cpuUnits != null || ramMb != null || diskGb != null) {
            ResourceVector current = node.capacity();
            node.updateCapacity(new ResourceVector(
                    cpuUnits == null ? current.cpu() : cpuUnits,
                    ramMb == null ? current.ramMb() : ramMb,
                    diskGb == null ? current.diskGb() : diskGb), allocated);
            offers.findByNodeId(nodeId).stream()
                    .filter(Offer::isEnabled)
                    .forEach(offer -> requireOfferFitsNode(offer, node));
        }
        if (status != null) {
            node.changeStatus(status);
        }
        Node updated = nodes.save(node);
        return new NodeAvailability(updated, updated.availableCapacity(allocated));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<NodeAvailability> listOwnedNodes(Long providerId) {
        requireProvider(providerId);
        List<Node> ownedNodes = nodes.findByOwnerId(providerId);
        Map<Long, ResourceVector> allocated = allocations(ownedNodes.stream().map(Node::id).toList());
        return ownedNodes.stream()
                .map(node -> new NodeAvailability(node, availableCapacity(node, allocated)))
                .toList();
    }

    @Transactional
    public Offer publishOffer(Long providerId, Long nodeId, ServiceType serviceType,
            BigDecimal hourlyRate, ResourceVector maxResources) {
        Node node = lockOwnedNode(providerId, nodeId);
        Offer offer = Offer.publish(nodeId, serviceType, hourlyRate, maxResources);
        requireOfferFitsNode(offer, node);
        return offers.save(offer);
    }

    @Transactional
    public Offer updateOffer(Long providerId, Long offerId, BigDecimal hourlyRate,
            Integer maxCpu, Integer maxRamMb, Integer maxDiskGb, Boolean enabled) {
        Long nodeId = offers.findNodeIdByOfferId(offerId)
                .orElseThrow(() -> new ResourceNotFoundException("Offer not found"));
        Node node = lockOwnedNode(providerId, nodeId);
        Offer offer = offers.findById(offerId)
                .orElseThrow(() -> new ResourceNotFoundException("Offer not found"));
        if (hourlyRate != null) {
            offer.updateHourlyRate(hourlyRate);
        }
        if (maxCpu != null || maxRamMb != null || maxDiskGb != null) {
            ResourceVector existing = offer.maxResources();
            offer.updateMaxResources(new ResourceVector(
                    maxCpu == null ? existing.cpu() : maxCpu,
                    maxRamMb == null ? existing.ramMb() : maxRamMb,
                    maxDiskGb == null ? existing.diskGb() : maxDiskGb));
        }
        if (enabled != null) {
            offer.setEnabled(enabled);
        }
        if (offer.isEnabled() || maxCpu != null || maxRamMb != null || maxDiskGb != null) {
            requireOfferFitsNode(offer, node);
        }
        return offers.save(offer);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<OfferCandidate> browse(ServiceType serviceType, ResourceVector minimum, BigDecimal maxHourlyRate) {
        validateMaxHourlyRate(maxHourlyRate);
        return candidates(serviceType, minimum, maxHourlyRate);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Optional<OfferCandidate> recommend(AllocationRequest request, AllocationStrategyType strategy) {
        if (strategy == null || !strategies.containsKey(strategy)) {
            throw new DomainValidationException("A supported allocation strategy is required");
        }
        request.serviceType().validateResources(request.requestedResources());
        return strategies.get(strategy).select(
                candidates(request.serviceType(), request.requestedResources(), request.maxHourlyRate()), request);
    }

    private List<OfferCandidate> candidates(ServiceType serviceType, ResourceVector minimum, BigDecimal maxHourlyRate) {
        List<Offer> matching = offers.findAvailableOffers(serviceType, minimum, maxHourlyRate);
        if (matching.isEmpty()) {
            return List.of();
        }
        List<Long> nodeIds = matching.stream().map(Offer::nodeId).distinct().toList();
        Map<Long, Node> byId = nodes.findAllByIdIn(nodeIds).stream()
                .collect(Collectors.toMap(Node::id, Function.identity()));
        Map<Long, ResourceVector> allocated = allocations(nodeIds);
        return matching.stream()
                .map(offer -> {
                    Node node = byId.get(offer.nodeId());
                    return new OfferCandidate(offer, node, availableCapacity(node, allocated));
                })
                .filter(candidate -> minimum.fitsWithin(rentableResources(candidate)))
                .filter(candidate -> candidate.offer().serviceType().supportsResources(rentableResources(candidate)))
                .toList();
    }

    private Map<Long, ResourceVector> allocations(List<Long> nodeIds) {
        return rentals.sumActiveAllocationsByNodeIds(nodeIds);
    }

    private static ResourceVector availableCapacity(Node node, Map<Long, ResourceVector> allocated) {
        return node.availableCapacity(allocated.getOrDefault(node.id(), ResourceVector.ZERO));
    }

    public static ResourceVector rentableResources(OfferCandidate candidate) {
        ResourceVector available = candidate.nodeAvailableCapacity();
        ResourceVector maximum = candidate.offer().maxResources();
        return new ResourceVector(
                Math.min(available.cpu(), maximum.cpu()),
                Math.min(available.ramMb(), maximum.ramMb()),
                Math.min(available.diskGb(), maximum.diskGb()));
    }

    private void requireProvider(Long providerId) {
        User provider = users.findById(providerId)
                .orElseThrow(() -> new ResourceNotFoundException("Provider account not found"));
        provider.requireProviderCapability();
    }

    private Node lockOwnedNode(Long providerId, Long nodeId) {
        requireProvider(providerId);
        Node node = nodes.findByIdForUpdate(nodeId)
                .orElseThrow(() -> new ResourceNotFoundException("Node not found"));
        node.requireOwnedBy(providerId);
        return node;
    }

    private static void requireOfferFitsNode(Offer offer, Node node) {
        if (!offer.fitsWithinNodeCapacity(node.capacity())) {
            throw new DomainValidationException("Offer maximum resources exceed node capacity");
        }
    }

    private static void validateMaxHourlyRate(BigDecimal rate) {
        if (rate != null && (rate.signum() < 0 || rate.compareTo(Offer.MAX_HOURLY_RATE) > 0
                || rate.stripTrailingZeros().scale() > Offer.RATE_SCALE)) {
            throw new DomainValidationException("Maximum hourly rate is outside supported bounds");
        }
    }

    public record NodeAvailability(Node node, ResourceVector availableCapacity) {
    }
}
