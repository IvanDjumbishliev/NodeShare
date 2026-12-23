package com.nodeshare.application.port;

import com.nodeshare.domain.model.InstanceRef;
import com.nodeshare.domain.model.Rental;

/**
 * Outbound port for provisioning and releasing runtime compute instances backing rentals.
 */
public interface ComputeProvider {

    /**
     * Provisions a compute instance for an active, persisted rental.
     * If the rental already has an assigned instance reference, or is provisioned concurrently/repeatedly
     * while active, implementations should return the consistent reference without allocating a duplicate.
     *
     * @param rental the active persisted rental
     * @return the unique reference of the provisioned runtime instance
     */
    InstanceRef provision(Rental rental);

    /**
     * Releases a previously provisioned runtime instance idempotently.
     *
     * @param instanceRef the instance reference to release
     */
    void release(InstanceRef instanceRef);
}
