package com.shoplite.order.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Lesson 04: this interface IS the HTTP client. Feign writes the implementation at startup.
 * "catalog" is the other service's spring.application.name: Eureka and the load balancer
 * turn it into a real host and port for every call.
 */
@FeignClient(name = "catalog", path = "/api/v1/products")
public interface CatalogApi {

    /** ResponseEntity (not ProductDto) so we can also read the X-Served-By header. */
    @GetMapping("/{id}")
    ResponseEntity<ProductDto> getProduct(@PathVariable("id") Long id);
}
