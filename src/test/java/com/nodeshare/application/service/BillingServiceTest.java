package com.nodeshare.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.model.Offer;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class BillingServiceTest {

    private final BillingService billing = new BillingService();

    @Test
    void roundsTheWholeChargeOnceAndSupportsZeroRate() {
        assertThat(billing.chargeFor(new BigDecimal("0.9000"), 1)).isEqualTo(new BigDecimal("0.02"));
        assertThat(billing.chargeFor(new BigDecimal("0.9000"), 2)).isEqualTo(new BigDecimal("0.03"));
        assertThat(billing.chargeFor(BigDecimal.ZERO, 59)).isEqualTo(new BigDecimal("0.00"));
    }

    @Test
    void rejectsNonpositiveDurationAndOutOfRangeCharge() {
        assertThatThrownBy(() -> billing.chargeFor(BigDecimal.ONE, 0))
                .isInstanceOf(DomainValidationException.class);
        assertThatThrownBy(() -> billing.chargeFor(Offer.MAX_HOURLY_RATE, Integer.MAX_VALUE))
                .isInstanceOf(DomainValidationException.class);
    }
}
