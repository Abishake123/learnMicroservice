package com.shoplite.catalog.common;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** Teaching aid: says which instance answered, so you can SEE load balancing. */
@Component
class ServedByFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(ServedByFilter.class);

    private final String instanceId;

    ServedByFilter(@Value("${eureka.instance.instance-id}") String instanceId) {
        this.instanceId = instanceId;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        response.setHeader("X-Served-By", instanceId);
        if (request.getRequestURI().startsWith("/api/")) { // not health checks
            log.info(">>> {} handling {} {}", instanceId, request.getMethod(), request.getRequestURI());
        }
        chain.doFilter(request, response);
    }
}
