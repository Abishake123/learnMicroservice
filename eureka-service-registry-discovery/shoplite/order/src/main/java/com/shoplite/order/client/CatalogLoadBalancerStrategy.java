package com.shoplite.order.client;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.loadbalancer.core.RandomLoadBalancer;
import org.springframework.cloud.loadbalancer.core.ReactorLoadBalancer;
import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier;
import org.springframework.cloud.loadbalancer.support.LoadBalancerClientFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

/**
 * Deliberately NOT annotated with @Configuration: component scanning must not pick it up,
 * it belongs only to the catalog load balancer.
 * Without lb.strategy=random nothing is defined here and Spring's default (round robin) is used.
 */
class CatalogLoadBalancerStrategy {

    @Bean
    @ConditionalOnProperty(name = "lb.strategy", havingValue = "random")
    ReactorLoadBalancer<ServiceInstance> randomLoadBalancer(Environment environment,
                                                            LoadBalancerClientFactory factory) {
        String service = environment.getProperty(LoadBalancerClientFactory.PROPERTY_NAME);
        return new RandomLoadBalancer(
                factory.getLazyProvider(service, ServiceInstanceListSupplier.class), service);
    }
}
