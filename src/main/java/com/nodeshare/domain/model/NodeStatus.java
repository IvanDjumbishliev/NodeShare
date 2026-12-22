package com.nodeshare.domain.model;

/**
 * Availability of a provider node.
 */
public enum NodeStatus {

    /** The node is reachable and can host new rentals. */
    ONLINE,

    /** The node is unreachable and must not host new rentals. */
    OFFLINE
}
