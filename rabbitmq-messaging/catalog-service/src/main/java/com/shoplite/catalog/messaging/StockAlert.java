package com.shoplite.catalog.messaging;

/** Published to the DIRECT exchange. The routing key is "low-stock" or "out-of-stock". */
public record StockAlert(String sku, String name, int remaining) {}
