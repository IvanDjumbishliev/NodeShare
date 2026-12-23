package com.nodeshare.presentation;

import com.nodeshare.application.port.AuthenticatedUser;
import com.nodeshare.application.service.MarketplaceService;
import com.nodeshare.application.service.MarketplaceService.NodeAvailability;
import com.nodeshare.domain.model.Node;
import com.nodeshare.domain.model.NodeStatus;
import com.nodeshare.domain.model.ResourceVector;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/nodes")
public class NodeController {

    private final MarketplaceService marketplace;

    public NodeController(MarketplaceService marketplace) {
        this.marketplace = marketplace;
    }

    @PostMapping
    public ResponseEntity<NodeResponse> register(@AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody RegisterNodeRequest request) {
        ResourceVector capacity = new ResourceVector(request.cpuUnits(), request.ramMb(), request.diskGb());
        NodeStatus status = request.status() == null ? NodeStatus.ONLINE : request.status();
        Node node = marketplace.registerNode(principal.userId(), capacity, status);
        return ResponseEntity.status(HttpStatus.CREATED).body(NodeResponse.from(new NodeAvailability(node, capacity)));
    }

    @GetMapping
    public List<NodeResponse> listOwned(@AuthenticationPrincipal AuthenticatedUser principal) {
        return marketplace.listOwnedNodes(principal.userId()).stream().map(NodeResponse::from).toList();
    }

    public record RegisterNodeRequest(
            @NotNull @PositiveOrZero Integer cpuUnits,
            @NotNull @PositiveOrZero Integer ramMb,
            @NotNull @PositiveOrZero Integer diskGb,
            NodeStatus status) {
    }

    public record NodeResponse(Long id, NodeStatus status, ResourceVector capacity, ResourceVector availableCapacity) {

        private static NodeResponse from(NodeAvailability availability) {
            Node node = availability.node();
            return new NodeResponse(node.id(), node.status(), node.capacity(), availability.availableCapacity());
        }
    }
}
