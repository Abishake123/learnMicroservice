package com.shoplite.catalog.common;

import com.shoplite.catalog.product.Product;
import com.shoplite.catalog.product.ProductRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;

@Configuration
class SeedData {

    @Bean
    CommandLineRunner seed(ProductRepository repo) {
        return args -> {
            if (repo.count() > 0) return;
            repo.save(new Product("KB-001", "Mechanical Keyboard", "Tenkeyless, brown switches", new BigDecimal("79.99"), 10));
            repo.save(new Product("MS-001", "Wireless Mouse", "Ergonomic, 2.4GHz", new BigDecimal("29.50"), 5));
            repo.save(new Product("MN-001", "27in Monitor", "1440p IPS", new BigDecimal("289.00"), 2));
        };
    }
}
