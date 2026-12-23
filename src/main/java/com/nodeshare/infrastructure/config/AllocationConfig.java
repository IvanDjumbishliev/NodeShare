package com.nodeshare.infrastructure.config;

import com.nodeshare.domain.allocation.BestFitStrategy;
import com.nodeshare.domain.allocation.CheapestStrategy;
import com.nodeshare.domain.allocation.OfferEligibilityPolicy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class AllocationConfig {

    @Bean
    OfferEligibilityPolicy offerEligibilityPolicy() {
        return new OfferEligibilityPolicy();
    }

    @Bean
    CheapestStrategy cheapestStrategy(OfferEligibilityPolicy eligibilityPolicy) {
        return new CheapestStrategy(eligibilityPolicy);
    }

    @Bean
    BestFitStrategy bestFitStrategy(OfferEligibilityPolicy eligibilityPolicy) {
        return new BestFitStrategy(eligibilityPolicy);
    }
}
