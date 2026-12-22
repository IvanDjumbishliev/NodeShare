package com.nodeshare.domain.model;

import com.nodeshare.domain.exception.DomainValidationException;

/**
 * Kind of service a provider offers, together with the resource shape each kind requires.
 */
public enum ServiceType {

    /** Container workload: needs CPU, RAM and disk. */
    CONTAINER,

    /** Virtual private server: needs CPU, RAM and disk. */
    VPS,

    /** Storage service: needs disk; CPU and RAM are optional. */
    STORAGE,

    /** Compute service: needs CPU and RAM; disk is optional. */
    COMPUTE;

    /**
     * Tells whether the given resources form a valid shape for this service type.
     *
     * @param resources the resources to check
     * @return {@code true} if the resources are non-null and satisfy this service type's requirements
     */
    public boolean supportsResources(ResourceVector resources) {
        if (resources == null) {
            return false;
        }
        return switch (this) {
            case CONTAINER, VPS -> resources.cpu() > 0 && resources.ramMb() > 0 && resources.diskGb() > 0;
            case STORAGE -> resources.diskGb() > 0;
            case COMPUTE -> resources.cpu() > 0 && resources.ramMb() > 0;
        };
    }

    /**
     * Validates that the given resources form a valid shape for this service type.
     *
     * @param resources the resources to validate
     * @throws DomainValidationException if the resources are {@code null} or unsupported by this service type
     */
    public void validateResources(ResourceVector resources) {
        if (resources == null) {
            throw new DomainValidationException("Resources must not be null for service type " + this);
        }
        if (!supportsResources(resources)) {
            throw new DomainValidationException(
                    "Resources " + resources + " are not supported by service type " + this);
        }
    }
}
