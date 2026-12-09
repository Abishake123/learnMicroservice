package com.shoplite.order.client;

import com.shoplite.order.common.DownstreamException;
import com.shoplite.order.common.UnknownProductException;
import feign.FeignException;
import feign.RetryableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Wraps the Feign interface and turns its exceptions into our own, so the rest of order
 * does not know catalog is remote (and does not know Feign exists).
 */
@Component
public class CatalogClient {

    private static final Logger log = LoggerFactory.getLogger(CatalogClient.class);

    private final CatalogApi api;

    public CatalogClient(CatalogApi api) {
        this.api = api;
    }

    /** Used by the load balancer demo: which copy answered this request? */
    public String whoServes(Long productId) {
        return api.getProduct(productId).getHeaders().getFirst("X-Served-By");
    }

    public ProductDto getProduct(Long id) {
        try {
            var response = api.getProduct(id);
            log.info("Product {} served by {}", id, response.getHeaders().getFirst("X-Served-By"));
            return response.getBody();
        } catch (FeignException.NotFound e) {
            throw new UnknownProductException("Product " + id + " does not exist in catalog");
        } catch (RetryableException e) { // connection refused or timeout
            log.warn("Call to catalog failed: {}", e.getMessage());
            throw new DownstreamException(HttpStatus.SERVICE_UNAVAILABLE, "catalog is unavailable", e);
        } catch (FeignException e) {      // any other answer, including 503 when no instance is registered
            log.warn("Call to catalog failed: {}", e.getMessage());
            HttpStatus status = e.status() == 503 ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.BAD_GATEWAY;
            throw new DownstreamException(status, status == HttpStatus.SERVICE_UNAVAILABLE
                    ? "catalog is unavailable" : "catalog returned an error", e);
        }
    }
}
