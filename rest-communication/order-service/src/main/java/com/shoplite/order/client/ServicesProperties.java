package com.shoplite.order.client;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** The "manual registry": addresses come from application.properties (services.*), not from Eureka. */
@ConfigurationProperties(prefix = "services")
public record ServicesProperties(Target catalog) {

    public record Target(String url, Duration connectTimeout, Duration readTimeout) {}
}
