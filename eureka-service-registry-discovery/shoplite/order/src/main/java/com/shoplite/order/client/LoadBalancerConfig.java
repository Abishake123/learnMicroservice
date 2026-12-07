package com.shoplite.order.client;

import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClient;
import org.springframework.context.annotation.Configuration;

/** "When calling the service named catalog, apply the settings in CatalogLoadBalancerStrategy." */
@Configuration
@LoadBalancerClient(name = "catalog", configuration = CatalogLoadBalancerStrategy.class)
class LoadBalancerConfig {
}
