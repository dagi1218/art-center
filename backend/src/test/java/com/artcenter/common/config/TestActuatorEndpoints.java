package com.artcenter.common.config;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
class TestActuatorEndpoints {

    @GetMapping("/actuator/health/dependencies")
    Map<String, String> dependencies() {
        return Map.of("status", "UP");
    }

    @GetMapping("/actuator/health/readiness")
    Map<String, String> readiness() {
        return Map.of("status", "UP");
    }

    @GetMapping("/actuator/health/liveness")
    Map<String, String> liveness() {
        return Map.of("status", "UP");
    }
}