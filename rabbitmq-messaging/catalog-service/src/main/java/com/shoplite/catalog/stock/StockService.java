package com.shoplite.catalog.stock;

import com.shoplite.catalog.messaging.OrderPlaced;
import com.shoplite.catalog.messaging.OrderResult;
import com.shoplite.catalog.messaging.StockAlert;
import com.shoplite.catalog.product.Product;
import com.shoplite.catalog.product.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class StockService {

    private static final Logger log = LoggerFactory.getLogger(StockService.class);

    private final ProductRepository products;
    private final ProcessedOrderRepository processed;
    private final JsonMapper json;

    public StockService(ProductRepository products, ProcessedOrderRepository processed, JsonMapper json) {
        this.products = products;
        this.processed = processed;
        this.json = json;
    }

    /**
     * Decide an order: all lines or nothing. Stock change and the "processed" record are saved in ONE
     * transaction. A repeated message gets the same answer again and takes no stock.
     */
    @Transactional
    public Reservation reserve(OrderPlaced event) {
        var earlier = processed.findById(event.orderId());
        if (earlier.isPresent()) {
            log.info("Order {} was already processed; sending the same answer again", event.orderId());
            return Reservation.of(json.readValue(earlier.get().getResultJson(), OrderResult.class));
        }

        Reservation reservation = decide(event);
        processed.save(new ProcessedOrder(event.orderId(), json.writeValueAsString(reservation.result())));
        return reservation;
    }

    /** At or below this many left, we send a "low-stock" alert. */
    static final int LOW_STOCK_LEVEL = 2;

    private Reservation decide(OrderPlaced event) {
        Map<Long, Integer> wanted = new LinkedHashMap<>(); // same product twice: add up
        event.items().forEach(i -> wanted.merge(i.productId(), i.quantity(), Integer::sum));

        List<Product> found = new ArrayList<>();
        for (var entry : wanted.entrySet()) {
            Product p = products.findById(entry.getKey()).orElse(null);
            if (p == null) {
                return rejected(event, "Product " + entry.getKey() + " does not exist");
            }
            if (entry.getValue() > p.getStock()) {
                return rejected(event, "Not enough stock for " + p.getSku()
                        + " (wanted " + entry.getValue() + ", have " + p.getStock() + ")");
            }
            found.add(p);
        }

        List<StockAlert> low = new ArrayList<>();
        List<StockAlert> out = new ArrayList<>();
        for (Product p : found) {
            p.take(wanted.get(p.getId()));
            var alert = new StockAlert(p.getSku(), p.getName(), p.getStock());
            if (p.getStock() == 0) out.add(alert);
            else if (p.getStock() <= LOW_STOCK_LEVEL) low.add(alert);
        }
        log.info("Order {}: stock reserved", event.orderId());
        var result = new OrderResult(event.orderId(), true, null, found.stream()
                .map(p -> new OrderResult.Line(p.getId(), p.getSku(), p.getName(), p.getPrice())).toList());
        return new Reservation(result, low, out);
    }

    private Reservation rejected(OrderPlaced event, String reason) {
        log.info("Order {}: rejected, {}", event.orderId(), reason);
        return Reservation.of(new OrderResult(event.orderId(), false, reason, List.of()));
    }
}
