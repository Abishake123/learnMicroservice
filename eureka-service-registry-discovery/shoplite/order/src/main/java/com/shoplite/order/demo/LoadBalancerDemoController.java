package com.shoplite.order.demo;

import com.shoplite.order.client.CatalogClient;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Teaching endpoint: call catalog many times and report which copy got each request. */
@RestController
@RequestMapping("/api/v1/lb-demo")
class LoadBalancerDemoController {

    private final CatalogClient catalog;
    private final DiscoveryClient discovery;
    private final Environment environment;

    LoadBalancerDemoController(CatalogClient catalog, DiscoveryClient discovery, Environment environment) {
        this.catalog = catalog;
        this.discovery = discovery;
        this.environment = environment;
    }

    @GetMapping
    Map<String, Object> run(@RequestParam(defaultValue = "12") int calls) {
        List<String> instances = discovery.getInstances("catalog").stream()
                .map(i -> i.getInstanceId() + " (weight " + i.getMetadata().getOrDefault("weight", "1") + ")")
                .sorted()
                .toList();

        List<String> sequence = new ArrayList<>();
        Map<String, Integer> totals = new TreeMap<>();
        for (int n = 0; n < Math.min(Math.max(calls, 1), 100); n++) {
            String servedBy;
            try {
                servedBy = catalog.whoServes(1L);
            } catch (RuntimeException e) { // dead or no instance: show it instead of failing the demo
                servedBy = "FAILED";
            }
            sequence.add(servedBy);
            totals.merge(servedBy, 1, Integer::sum);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("strategy", strategy());
        result.put("instancesInRegistry", instances);
        result.put("totals", totals);
        result.put("sequence", sequence);
        return result;
    }

    private String strategy() {
        if ("random".equals(environment.getProperty("lb.strategy"))) return "random";
        if ("weighted".equals(environment.getProperty("spring.cloud.loadbalancer.configurations"))) {
            return "weighted round robin";
        }
        return "round robin (default)";
    }
}
