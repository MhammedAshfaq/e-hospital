package com.ehospital;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.netflix.eureka.server.EnableEurekaServer;

/**
 * ServiceRegistryApplication - Eureka Server for service discovery.
 *
 * Purpose:
 *   Acts as a central registry where all microservices register themselves
 *   on startup. Other services (like API Gateway) discover service locations
 *   dynamically instead of using hardcoded URLs.
 *
 * How it works:
 *   1. Eureka Server starts on port 8761
 *   2. Each microservice (auth, user, notification) registers itself as a client
 *   3. API Gateway queries Eureka to find service instances by name
 *   4. If a service goes down, Eureka removes it after the heartbeat timeout
 *
 * Dashboard: http://localhost:8761
 * Port: 8761
 */
@SpringBootApplication
@EnableEurekaServer
public class ServiceRegistryApplication {
    public static void main(String[] args) {
        SpringApplication.run(ServiceRegistryApplication.class, args);
    }
}
