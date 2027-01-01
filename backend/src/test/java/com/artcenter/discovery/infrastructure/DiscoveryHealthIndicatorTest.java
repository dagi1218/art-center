package com.artcenter.discovery.infrastructure;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.actuate.health.Status;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DiscoveryHealthIndicatorTest {

    @Mock
    private PythonDiscoveryClient discoveryClient;

    @InjectMocks
    private DiscoveryHealthIndicator healthIndicator;

    @Test
    void healthShouldBeUpWhenDiscoveryIsAvailable() {
        when(discoveryClient.isHealthy()).thenReturn(true);

        assertEquals(Status.UP, healthIndicator.health().getStatus());
    }

    @Test
    void healthShouldBeDownWhenDiscoveryIsUnavailable() {
        when(discoveryClient.isHealthy()).thenReturn(false);

        assertEquals(Status.DOWN, healthIndicator.health().getStatus());
    }
}