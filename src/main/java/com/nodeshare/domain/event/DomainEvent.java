package com.nodeshare.domain.event;

import java.time.Instant;

/**
 * Marker for business events raised by the domain; the set of events is closed.
 */
public sealed interface DomainEvent permits RentalActivatedEvent, RentalReleasedEvent {

    /**
     * Returns the time the event occurred.
     *
     * @return the occurrence time
     */
    Instant occurredAt();
}
