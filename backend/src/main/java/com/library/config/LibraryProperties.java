package com.library.config;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;

/**
 * Circulation rules from {@code library.*} properties (see application.yml).
 */
@Component
@Validated
@ConfigurationProperties(prefix = "library")
@Getter
@Setter
public class LibraryProperties {

    @Min(value = 1, message = "library.loan-days must be at least 1")
    @Max(value = 365, message = "library.loan-days must be at most 365")
    private int loanDays = 30;

    @Min(value = 0, message = "library.max-renew must not be negative")
    private int maxRenew = 2;

    @DecimalMin(value = "0.00", message = "library.fine-per-day must not be negative")
    private BigDecimal finePerDay = new BigDecimal("0.50");

    private String overdueCron = "0 0 2 * * *";
}
