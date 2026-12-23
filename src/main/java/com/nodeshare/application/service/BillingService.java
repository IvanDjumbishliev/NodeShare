package com.nodeshare.application.service;

import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.model.Offer;
import com.nodeshare.domain.model.User;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Service;

@Service
public class BillingService {

    private static final BigDecimal MINUTES_PER_HOUR = BigDecimal.valueOf(60);

    public BigDecimal chargeFor(BigDecimal hourlyRate, long durationMinutes) {
        if (durationMinutes <= 0) {
            throw new DomainValidationException("Rental duration must be positive");
        }
        if (hourlyRate == null || hourlyRate.signum() < 0 || hourlyRate.compareTo(Offer.MAX_HOURLY_RATE) > 0) {
            throw new DomainValidationException("Hourly rate is outside the supported range");
        }
        BigDecimal charge = hourlyRate.multiply(BigDecimal.valueOf(durationMinutes))
                .divide(MINUTES_PER_HOUR, User.BALANCE_SCALE, RoundingMode.HALF_UP);
        if (charge.compareTo(User.MAX_BALANCE) > 0) {
            throw new DomainValidationException("Rental charge exceeds the supported balance range");
        }
        return charge;
    }
}
