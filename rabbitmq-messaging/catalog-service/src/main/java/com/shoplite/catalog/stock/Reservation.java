package com.shoplite.catalog.stock;

import com.shoplite.catalog.messaging.OrderResult;
import com.shoplite.catalog.messaging.StockAlert;

import java.util.List;

/** The answer for the order, plus any stock alerts this order caused. */
public record Reservation(OrderResult result, List<StockAlert> lowStock, List<StockAlert> soldOut) {

    static Reservation of(OrderResult result) {
        return new Reservation(result, List.of(), List.of());
    }
}
