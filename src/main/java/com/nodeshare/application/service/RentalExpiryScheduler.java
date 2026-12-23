package com.nodeshare.application.service;

import com.nodeshare.domain.repository.RentalRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "nodeshare.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class RentalExpiryScheduler {

    private static final Logger LOG = LoggerFactory.getLogger(RentalExpiryScheduler.class);

    private final RentalRepository rentals;
    private final RentalTransactions transactions;
    private final Clock clock;

    public RentalExpiryScheduler(RentalRepository rentals, RentalTransactions transactions, Clock clock) {
        this.rentals = rentals;
        this.transactions = transactions;
        this.clock = clock;
    }

    @Scheduled(fixedDelay = 30_000)
    public void expireDueRentals() {
        Instant cutoff = clock.instant().truncatedTo(ChronoUnit.MICROS);
        for (Long rentalId : rentals.findOverdueActiveRentalIds(cutoff)) {
            try {
                transactions.expire(rentalId, cutoff);
            } catch (RuntimeException exception) {
                LOG.error("Could not expire rental {}", rentalId, exception);
            }
        }
    }
}
