package com.shoplite.order.client;

import com.shoplite.order.common.DownstreamException;
import com.shoplite.order.common.UnknownProductException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** All HTTP knowledge about catalog lives here; the rest of order does not know it is remote. */
@Component
public class CatalogClient {

    private static final Logger log = LoggerFactory.getLogger(CatalogClient.class);

    private final RestClient restClient;

    public CatalogClient(@LoadBalanced RestClient.Builder builder) {
        // "catalog" is the other service's spring.application.name: no host, no port.
        this.restClient = builder.baseUrl("http://catalog").build();
    }

    /** Used by the load balancer demo: which copy answered this request? */
    public String whoServes(Long productId) {
        return restClient.get()
                .uri("/api/v1/products/{id}", productId)
                .retrieve()
                .toBodilessEntity()
                .getHeaders()
                .getFirst("X-Served-By");
    }

    public ProductDto getProduct(Long id) {
        try {
            var response = restClient.get()
                    .uri("/api/v1/products/{id}", id)
                    .retrieve()
                    .toEntity(ProductDto.class);
            log.info("Product {} served by {}", id, response.getHeaders().getFirst("X-Served-By"));
            return response.getBody();
        } catch (HttpClientErrorException.NotFound e) {
            throw new UnknownProductException("Product " + id + " does not exist in catalog");
        } catch (ResourceAccessException e) { // refused or timeout
            log.warn("Call to catalog failed: {}", e.getMessage());
            throw new DownstreamException(HttpStatus.SERVICE_UNAVAILABLE, "catalog is unavailable", e);
        } catch (IllegalStateException e) {   // load balancer: no instance of catalog registered
            log.warn("Call to catalog failed: {}", e.getMessage());
            throw new DownstreamException(HttpStatus.SERVICE_UNAVAILABLE, "catalog is unavailable", e);
        } catch (RestClientException e) {     // any other bad answer
            throw new DownstreamException(HttpStatus.BAD_GATEWAY, "catalog returned an error", e);
        }
    }
}
