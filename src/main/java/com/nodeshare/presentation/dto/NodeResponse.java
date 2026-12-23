package com.nodeshare.presentation.dto;

import com.nodeshare.application.service.MarketplaceService.NodeAvailability;
import com.nodeshare.domain.model.Node;
import com.nodeshare.domain.model.NodeStatus;
import com.nodeshare.domain.model.ResourceVector;

public record NodeResponse(
        Long id,
        NodeStatus status,
        ResourceVector capacity,
        ResourceVector availableCapacity) {

    public static NodeResponse from(NodeAvailability availability) {
        Node node = availability.node();
        return new NodeResponse(node.id(), node.status(), node.capacity(), availability.availableCapacity());
    }
}
