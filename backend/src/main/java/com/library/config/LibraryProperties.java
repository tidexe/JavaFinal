package com.library.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * Circulation rules from {@code library.*} properties (see application.yml).
 */
@Component
@ConfigurationProperties(prefix = "library")
@Getter
@Setter
public class LibraryProperties {

    private int loanDays = 30;
    private int maxRenew = 2;
    private BigDecimal finePerDay = new BigDecimal("0.50");
    private String overdueCron = "0 0 2 * * *";
}
