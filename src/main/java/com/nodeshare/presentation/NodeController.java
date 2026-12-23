package com.nodeshare.presentation;

import com.nodeshare.application.port.AuthenticatedUser;
import com.nodeshare.application.service.MarketplaceService;
import com.nodeshare.application.service.MarketplaceService.NodeAvailability;
import com.nodeshare.domain.model.Node;
import com.nodeshare.domain.model.NodeStatus;
import com.nodeshare.domain.model.ResourceVector;
import com.nodeshare.presentation.dto.NodeResponse;
import com.nodeshare.presentation.dto.RegisterNodeRequest;
import com.nodeshare.presentation.dto.UpdateNodeRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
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

    @PatchMapping("/{id}")
    public NodeResponse update(@AuthenticationPrincipal AuthenticatedUser principal, @PathVariable @Positive Long id,
            @Valid @RequestBody UpdateNodeRequest request) {
        return NodeResponse.from(marketplace.updateNode(
                principal.userId(), id, request.cpuUnits(), request.ramMb(), request.diskGb(), request.status()));
    }
}
