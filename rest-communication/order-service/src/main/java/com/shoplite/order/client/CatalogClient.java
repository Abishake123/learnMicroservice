package com.shoplite.order.client;

import com.shoplite.order.common.DownstreamException;
import com.shoplite.order.common.UnknownProductException;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;

/** All HTTP knowledge about catalog-service lives here; the rest of order does not know it is remote. */
@Component
public class CatalogClient {

    private final RestClient restClient;

    public CatalogClient(ServicesProperties services) {
        var catalog = services.catalog();
        // Always set timeouts: without them a hanging catalog would hang order's threads too.
        var factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(catalog.connectTimeout()).build());
        factory.setReadTimeout(catalog.readTimeout());
        this.restClient = RestClient.builder()
                .baseUrl(catalog.url())
                .requestFactory(factory)
                .build();
    }

    public ProductDto getProduct(Long id) {
        try {
            return restClient.get()
                    .uri("/api/v1/products/{id}", id)
                    .retrieve()
                    .body(ProductDto.class);
        } catch (HttpClientErrorException.NotFound e) {
            throw new UnknownProductException("Product " + id + " does not exist in catalog");
        } catch (ResourceAccessException e) { // refused, unknown host, timeout
            throw new DownstreamException(HttpStatus.SERVICE_UNAVAILABLE, "catalog-service is unavailable", e);
        } catch (RestClientException e) {     // any other bad answer
            throw new DownstreamException(HttpStatus.BAD_GATEWAY, "catalog-service returned an error", e);
        }
    }
}
