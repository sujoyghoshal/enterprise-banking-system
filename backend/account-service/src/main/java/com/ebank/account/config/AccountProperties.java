package com.ebank.account.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** @param maxPerCustomer open or pending accounts a customer may hold */
@ConfigurationProperties(prefix = "ebank.accounts")
public record AccountProperties(Integer maxPerCustomer) {

    public AccountProperties {
        maxPerCustomer = maxPerCustomer == null ? 5 : maxPerCustomer;
    }
}
