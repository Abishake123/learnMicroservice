# REST communication with a manual service registry (no Eureka)

`order-service` calls `catalog-service` over HTTP. The address is **typed by hand** in order's config.

| Service | Port | MySQL schema |
|---------|------|--------------|
| catalog-service | 9001 | `rest_catalog` |
| order-service | 9002 | `rest_order` |

## Flow
```mermaid
sequenceDiagram
    participant U as You
    participant O as order-service :9002
    participant C as catalog-service :9001
    Note over O: reads services.catalog.url<br/>from application.properties
    U->>O: POST /api/v1/orders (productId, quantity)
    O->>C: GET /api/v1/products/{id}
    C-->>O: name, sku, price
    O->>O: save order with a price snapshot
    O-->>U: 201 order created
```

## The code to read (order-service)
| File | Role |
|------|------|
| `src/main/resources/application.properties` | the manual registry: `services.catalog.url`, timeouts |
| `client/ServicesProperties.java` | binds those properties to Java |
| `client/CatalogClient.java` | `RestClient` call, timeouts, error mapping |
| `order/OrderService.java` | calls the client, then saves (no DB transaction during the HTTP call) |

> Run these commands from the repository root. MySQL passwords are the placeholder `changeme`:
> set your own in `db/init-mysql.sql` and pass `DB_PASSWORD` when starting each service.

## 1. One-time database setup (asks for MySQL root password)
```bash
/usr/local/mysql/bin/mysql -u root -p < rest-communication/db/init-mysql.sql
```

## 2. Start (one tab each)
```bash
cd rest-communication/catalog-service && ./mvnw spring-boot:run
```
```bash
cd rest-communication/order-service && ./mvnw spring-boot:run
```

## 3. Test the communication
```bash
curl localhost:9001/api/v1/products
```
```bash
curl -i -X POST localhost:9002/api/v1/orders -H 'Content-Type: application/json' -d '{"customerEmail":"a@b.com","items":[{"productId":1,"quantity":2}]}'
```
```bash
curl localhost:9002/api/v1/orders
```

## 4. Break it
| Do | Expected from POST order |
|----|--------------------------|
| use `"productId":999` | 422, product does not exist |
| Ctrl+C catalog-service | 503, catalog unavailable (GET orders still works) |
| catalog accepts but never answers | 503 after about 3s (read timeout) |
| start catalog on another port: `./mvnw spring-boot:run -Dspring-boot.run.arguments=--server.port=9005` (stop the 9001 one) | 503: order still looks at 9001 |
| restart order with `CATALOG_URL=http://localhost:9005 ./mvnw spring-boot:run` | 201 again |

## 5. Stop
Ctrl+C in each tab.

## Manual registry vs Eureka
| | Manual (this project) | Eureka (`../eureka-service-registry-discovery/shoplite`) |
|---|---|---|
| Address | written in config | looked up by name |
| Service moves | edit config, restart caller | registers its new address itself |
| Several instances | one URL; needs an external load balancer | caller can balance across them (needs a load-balanced client) |
| Extra moving parts | none | a registry server to run |
| Good for | few, stable services | many or frequently changing instances |
