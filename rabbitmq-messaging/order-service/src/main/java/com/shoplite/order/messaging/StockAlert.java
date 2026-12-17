package com.shoplite.order.messaging;

/** Sent by catalog when an order leaves a product low on stock or sold out. */
public record StockAlert(String sku, String name, int remaining) {}
