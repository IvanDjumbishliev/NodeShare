package com.nodeshare.domain.model;

import com.nodeshare.domain.exception.DomainValidationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResourceVectorAndInstanceRefTest {

    @Test
    void resourceVectorRejectsNegativeCpuRamOrDisk() {
        assertThrows(DomainValidationException.class, () -> new ResourceVector(-1, 0, 0));
        assertThrows(DomainValidationException.class, () -> new ResourceVector(0, -1, 0));
        assertThrows(DomainValidationException.class, () -> new ResourceVector(0, 0, -1));
    }

    @Test
    void zeroVectorHasAllZeroComponentsAndNoPositiveComponent() {
        assertEquals(0, ResourceVector.ZERO.cpu());
        assertEquals(0, ResourceVector.ZERO.ramMb());
        assertEquals(0, ResourceVector.ZERO.diskGb());
        assertFalse(ResourceVector.ZERO.hasPositiveComponent());
    }

    @Test
    void hasPositiveComponentReturnsTrueWhenAnySingleComponentIsPositive() {
        assertTrue(new ResourceVector(1, 0, 0).hasPositiveComponent());
        assertTrue(new ResourceVector(0, 1, 0).hasPositiveComponent());
        assertTrue(new ResourceVector(0, 0, 1).hasPositiveComponent());
    }

    @Test
    void fitsWithinReturnsTrueForSmallerOrEqualVectorsAndFalseWhenExceeding() {
        ResourceVector requested = new ResourceVector(2, 1024, 20);

        assertTrue(requested.fitsWithin(new ResourceVector(2, 1024, 20)));
        assertTrue(requested.fitsWithin(new ResourceVector(4, 2048, 40)));
        assertFalse(requested.fitsWithin(new ResourceVector(1, 1024, 20)));
        assertFalse(requested.fitsWithin(new ResourceVector(2, 512, 20)));
        assertFalse(requested.fitsWithin(new ResourceVector(2, 1024, 19)));
    }

    @Test
    void fitsWithinRejectsNullLimit() {
        ResourceVector resources = new ResourceVector(2, 1024, 20);

        assertThrows(DomainValidationException.class, () -> resources.fitsWithin(null));
    }

    @Test
    void addReturnsComponentWiseSum() {
        ResourceVector first = new ResourceVector(2, 1024, 20);
        ResourceVector second = new ResourceVector(4, 512, 30);

        assertEquals(new ResourceVector(6, 1536, 50), first.add(second));
    }

    @Test
    void addRejectsIntegerOverflowAndNullOperand() {
        ResourceVector maxCpu = new ResourceVector(Integer.MAX_VALUE, 0, 0);
        ResourceVector maxRam = new ResourceVector(0, Integer.MAX_VALUE, 0);
        ResourceVector maxDisk = new ResourceVector(0, 0, Integer.MAX_VALUE);

        assertThrows(DomainValidationException.class, () -> maxCpu.add(new ResourceVector(1, 0, 0)));
        assertThrows(DomainValidationException.class, () -> maxRam.add(new ResourceVector(0, 1, 0)));
        assertThrows(DomainValidationException.class, () -> maxDisk.add(new ResourceVector(0, 0, 1)));
        assertThrows(DomainValidationException.class, () -> maxCpu.add(null));
    }

    @Test
    void subtractReturnsComponentWiseDifference() {
        ResourceVector total = new ResourceVector(6, 2048, 50);
        ResourceVector allocated = new ResourceVector(2, 512, 20);

        assertEquals(new ResourceVector(4, 1536, 30), total.subtract(allocated));
        assertEquals(ResourceVector.ZERO, allocated.subtract(allocated));
    }

    @Test
    void subtractRejectsUnderflowAndNullOperand() {
        ResourceVector available = new ResourceVector(2, 1024, 20);

        assertThrows(
                DomainValidationException.class,
                () -> available.subtract(new ResourceVector(3, 1024, 20)));
        assertThrows(
                DomainValidationException.class,
                () -> available.subtract(new ResourceVector(2, 2048, 20)));
        assertThrows(
                DomainValidationException.class,
                () -> available.subtract(new ResourceVector(2, 1024, 21)));
        assertThrows(DomainValidationException.class, () -> available.subtract(null));
    }

    @Test
    void instanceRefTrimsSurroundingWhitespace() {
        InstanceRef instanceRef = new InstanceRef("  container-instance-01  ");

        assertEquals("container-instance-01", instanceRef.value());
    }

    @Test
    void instanceRefRejectsNullEmptyAndWhitespaceOnlyValues() {
        assertThrows(DomainValidationException.class, () -> new InstanceRef(null));
        assertThrows(DomainValidationException.class, () -> new InstanceRef(""));
        assertThrows(DomainValidationException.class, () -> new InstanceRef("   \t\n  "));
    }

    @Test
    void instanceRefAcceptsExact255CharacterBoundaryAndRejects256Characters() {
        String exactBoundary = "a".repeat(InstanceRef.MAX_LENGTH);
        String paddedExactBoundary = "  " + exactBoundary + "  ";
        String overBoundary = "a".repeat(InstanceRef.MAX_LENGTH + 1);

        assertEquals(exactBoundary, new InstanceRef(exactBoundary).value());
        assertEquals(exactBoundary, new InstanceRef(paddedExactBoundary).value());
        assertThrows(DomainValidationException.class, () -> new InstanceRef(overBoundary));
    }

    @Test
    void containerServiceTypeRequiresPositiveCpuRamAndDisk() {
        assertTrue(ServiceType.CONTAINER.supportsResources(new ResourceVector(2, 1024, 20)));
        assertFalse(ServiceType.CONTAINER.supportsResources(new ResourceVector(0, 1024, 20)));
        assertFalse(ServiceType.CONTAINER.supportsResources(new ResourceVector(2, 0, 20)));
        assertFalse(ServiceType.CONTAINER.supportsResources(new ResourceVector(2, 1024, 0)));
        assertFalse(ServiceType.CONTAINER.supportsResources(null));
    }

    @Test
    void vpsServiceTypeRequiresPositiveCpuRamAndDisk() {
        assertTrue(ServiceType.VPS.supportsResources(new ResourceVector(4, 4096, 80)));
        assertFalse(ServiceType.VPS.supportsResources(new ResourceVector(0, 4096, 80)));
        assertFalse(ServiceType.VPS.supportsResources(new ResourceVector(4, 0, 80)));
        assertFalse(ServiceType.VPS.supportsResources(new ResourceVector(4, 4096, 0)));
        assertFalse(ServiceType.VPS.supportsResources(null));
    }

    @Test
    void storageServiceTypeRequiresPositiveDiskAndAllowsOptionalCpuAndRam() {
        assertTrue(ServiceType.STORAGE.supportsResources(new ResourceVector(0, 0, 50)));
        assertTrue(ServiceType.STORAGE.supportsResources(new ResourceVector(2, 1024, 50)));
        assertFalse(ServiceType.STORAGE.supportsResources(new ResourceVector(0, 0, 0)));
        assertFalse(ServiceType.STORAGE.supportsResources(new ResourceVector(2, 1024, 0)));
        assertFalse(ServiceType.STORAGE.supportsResources(null));
    }

    @Test
    void computeServiceTypeRequiresPositiveCpuAndRamWithOptionalDisk() {
        assertTrue(ServiceType.COMPUTE.supportsResources(new ResourceVector(2, 1024, 0)));
        assertTrue(ServiceType.COMPUTE.supportsResources(new ResourceVector(2, 1024, 50)));
        assertFalse(ServiceType.COMPUTE.supportsResources(new ResourceVector(0, 1024, 0)));
        assertFalse(ServiceType.COMPUTE.supportsResources(new ResourceVector(2, 0, 0)));
        assertFalse(ServiceType.COMPUTE.supportsResources(new ResourceVector(0, 1024, 50)));
        assertFalse(ServiceType.COMPUTE.supportsResources(new ResourceVector(2, 0, 50)));
        assertFalse(ServiceType.COMPUTE.supportsResources(null));
    }

    @Test
    void validateResourcesPassesForSupportedShapesAndThrowsForInvalidOrNull() {
        assertDoesNotThrow(
                () -> ServiceType.CONTAINER.validateResources(new ResourceVector(1, 512, 10)));
        assertDoesNotThrow(
                () -> ServiceType.VPS.validateResources(new ResourceVector(2, 2048, 40)));
        assertDoesNotThrow(
                () -> ServiceType.STORAGE.validateResources(new ResourceVector(0, 0, 50)));
        assertDoesNotThrow(
                () -> ServiceType.COMPUTE.validateResources(new ResourceVector(2, 1024, 0)));

        assertThrows(
                DomainValidationException.class,
                () -> ServiceType.CONTAINER.validateResources(new ResourceVector(1, 512, 0)));
        assertThrows(
                DomainValidationException.class,
                () -> ServiceType.VPS.validateResources(new ResourceVector(0, 2048, 40)));
        assertThrows(
                DomainValidationException.class,
                () -> ServiceType.STORAGE.validateResources(new ResourceVector(2, 1024, 0)));
        assertThrows(
                DomainValidationException.class,
                () -> ServiceType.COMPUTE.validateResources(new ResourceVector(2, 0, 50)));
        assertThrows(
                DomainValidationException.class,
                () -> ServiceType.CONTAINER.validateResources(null));
    }
}
