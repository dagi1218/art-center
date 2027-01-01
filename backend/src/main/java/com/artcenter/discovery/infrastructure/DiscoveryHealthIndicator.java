package com.artcenter.discovery.infrastructure;

import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;


@Component("discovery")
public class DiscoveryHealthIndicator implements HealthIndicator {

    private final PythonDiscoveryClient discoveryClient;

    public DiscoveryHealthIndicator(PythonDiscoveryClient discoveryClient) {
        this.discoveryClient = discoveryClient;
    }

    @Override
    public Health health() {
        if (discoveryClient.isHealthy()) {
            return Health.up().build();
        }

        return Health.down().build();
    }
}