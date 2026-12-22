package com.nodeshare.domain.repository;

import com.nodeshare.domain.model.NodeMetric;
import java.util.List;
import java.util.Optional;

/**
 * Persistence port for {@link NodeMetric} samples.
 */
public interface NodeMetricRepository {

    /**
     * Inserts a metric sample.
     *
     * @param metric the metric to persist
     * @return the persisted metric, including its generated identifier
     */
    NodeMetric save(NodeMetric metric);

    /**
     * Finds the most recent metric samples of a node, newest first.
     *
     * @param nodeId the node identifier
     * @param limit the maximum number of samples to return
     * @return up to {@code limit} samples, possibly empty
     */
    List<NodeMetric> findRecentByNodeId(Long nodeId, int limit);

    /**
     * Finds the latest metric sample of a node.
     *
     * @param nodeId the node identifier
     * @return the latest sample, or empty if the node has none
     */
    Optional<NodeMetric> findLatestByNodeId(Long nodeId);
}
