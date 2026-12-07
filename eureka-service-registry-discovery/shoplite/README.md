# ShopLite — Lesson 02: calling a service by name (Eureka + load balancing)

Roadmap: [`../ROADMAP.md`](../ROADMAP.md)

**Contents:** [About](#1-what-this-lesson-is-about) · [How it works](#2-how-it-works) · [Code](#3-code-to-read) ·
[Setup](#4-setup-once) · [Run](#5-run-it) · [Success checks](#6-success-checks) ·
[Failure checks](#7-failure-checks) · [Stop](#8-stop-everything) · [Troubleshooting](#9-troubleshooting) ·
[Quiz](#10-check-your-understanding)

---

## 1. What this lesson is about

**Problem:** `order` needs the product price from `catalog`. A fixed URL such as `http://localhost:8091`
breaks when catalog moves, and cannot spread work over several copies.

**Solution:** services register in **Eureka**. `order` calls `http://catalog/...` (a *name*), and a
**load balancer inside order** picks a live instance.

**After this lesson you can:**
- explain registration, discovery and client-side load balancing
- make one Spring Boot service call another by name
- predict what happens when one instance, all instances, or Eureka itself fails

| Lesson | Topic | Where |
|--------|-------|-------|
| 01 | Eureka server and clients (no calls between services) | git tag `lesson-01-eureka` |
| 02 | `order` calls `catalog` through Eureka | this guide |

| Service | Port | Database | Job |
|---------|------|----------|-----|
| discovery-server | 8761 | none (in memory) | service registry + dashboard |
| catalog | 8091 (second copy 8191) | MySQL `shoplite_catalog` | products and prices |
| order | 8092 | MySQL `shoplite_order` | orders |

## 2. How it works

```mermaid
sequenceDiagram
    participant U as You
    participant O as order (+ load balancer)
    participant E as Eureka
    participant C1 as catalog 8091
    participant C2 as catalog 8191

    C1->>E: 1. register as CATALOG, send heartbeats
    C2->>E: 1. register as CATALOG, send heartbeats
    O->>E: 2. fetch registry every 5s and keep a copy
    U->>O: 3. POST /api/v1/orders (productId, quantity)
    O->>O: 4. "catalog" - pick an instance (round robin)
    O->>C1: 5. GET /api/v1/products/{id}
    C1-->>O: name, sku, price
    O-->>U: 6. 201 (saved with a price snapshot)
    Note over O,C2: the next order goes to the other copy
```

- Eureka is **not** in the request path. It only supplies the list.
- `order` uses its cached copy, so the list can be a few seconds out of date.

## 3. Code to read

Java files are under `<service>/src/main/java/com/shoplite/<service>/`.

| Service | File | What to notice |
|---------|------|----------------|
| order | `client/HttpClientConfig.java` | `@LoadBalanced` builder with timeouts (connect 2s, read 3s), plus a plain `@Primary` builder for everything else |
| order | `client/CatalogClient.java` | `baseUrl("http://catalog")`; turns failures into 422 / 503 / 502 |
| order | `order/OrderService.java` | calls catalog first, then saves; no DB transaction open during the HTTP call |
| order | `order/CreateOrderRequest.java` | the caller sends only `productId` and `quantity` |
| catalog | `common/ServedByFilter.java` | adds `X-Served-By` so you can see which copy answered |

## 4. Setup (once)

> Every command with a path starts from the `eureka-service-registry-discovery` folder of your clone,
> so open each new terminal tab there. If `mysql` is on your PATH, use it instead of the full path.

You need Java 17, MySQL running on port 3306, and ports 8761, 8091, 8092, 8191 free.

Create the databases and users. It asks for your MySQL **root** password; no output means success.
```bash
/usr/local/mysql/bin/mysql -u root -p < shoplite/db/init-mysql.sql
```
The script and the services both use the placeholder password `changeme`, so no extra setup is needed.
If you pick other passwords, or the users already exist with different ones, set `DB_PASSWORD` in each
service's tab. `DB_URL` and `DB_USER` override the other defaults. Hibernate creates the tables.

## 5. Run it

One terminal tab per service, in this order. Ready means the log shows `Started ...Application`.

**Tab 1: Eureka**
```bash
cd shoplite/discovery-server && ./mvnw spring-boot:run
```
**Tab 2: catalog**
```bash
cd shoplite/catalog && ./mvnw spring-boot:run
```
**Tab 3: order**
```bash
cd shoplite/order && ./mvnw spring-boot:run
```
Wait about 10 seconds so `order` has fetched the registry. Use **Tab 4** for the checks.

## 6. Success checks

### S1. All services are healthy
```bash
curl localhost:8761/actuator/health; echo; curl localhost:8091/actuator/health; echo; curl localhost:8092/actuator/health
```
✅ Each shows `"status":"UP"`.

### S2. Both services are registered
```bash
open http://localhost:8761
```
✅ `CATALOG` (`catalog:8091`) and `ORDER` (`order:8092`) are listed as UP.
A self-preservation warning is expected (learning setting).

### S3. Place an order (the service-to-service call)
```bash
curl -i -X POST localhost:8092/api/v1/orders -H 'Content-Type: application/json' -d '{"customerEmail":"a@b.com","items":[{"productId":1,"quantity":2}]}'
```
✅ `201`, with the product name, `unitPrice` 79.99 and `total` 159.98. You never sent a price.
✅ **Tab 3 log:** `Product 1 served by catalog:8091`.

### S4. Load balancing across two copies
**New tab:**
```bash
cd shoplite/catalog && ./mvnw spring-boot:run -Dspring-boot.run.arguments=--server.port=8191
```
Wait about 10 seconds, then repeat S3 several times.
✅ The dashboard shows two `CATALOG` instances.
✅ The Tab 3 log alternates between `catalog:8091` and `catalog:8191`.

## 7. Failure checks

Run these one at a time. "Place an order" means the S3 request.

### F1. Bad input
```bash
curl -i -X POST localhost:8092/api/v1/orders -H 'Content-Type: application/json' -d '{"customerEmail":"bad","items":[{"productId":1,"quantity":0}]}'
```
❌ `400`, listing the failing fields. Catalog is never called.

### F2. Product does not exist
```bash
curl -i -X POST localhost:8092/api/v1/orders -H 'Content-Type: application/json' -d '{"customerEmail":"a@b.com","items":[{"productId":999,"quantity":1}]}'
```
❌ `422` "Product 999 does not exist in catalog".

### F3. Cancel the same order twice
Replace `1` with the id of an order you just created.
```bash
curl -i -X POST localhost:8092/api/v1/orders/1/cancel
```
First time `200`, second time ❌ `409`.

### F4. One of two copies crashes
With both copies running (S4):
```bash
lsof -ti tcp:8191 -sTCP:LISTEN | xargs kill -9
```
Place several orders **immediately**: ❌ about every second one is `503`.
Try again after 30 seconds: ✅ all `201`.
**Why:** `kill -9` sends no goodbye, so the cached list still contains the dead copy.

### F5. catalog hangs (alive but not answering)
Run only the 8091 copy, then freeze it:
```bash
kill -STOP $(lsof -ti tcp:8091 -sTCP:LISTEN)
```
Place an order: ❌ `503` after about **3 seconds**, the read timeout.
Resume it:
```bash
kill -CONT $(lsof -ti tcp:8091 -sTCP:LISTEN)
```
Wait about 10 seconds: ✅ `201` again.
**Why it matters:** without a timeout, order's request would keep waiting.

### F6. No catalog at all
Press Ctrl+C in every catalog tab, wait about 15 seconds, place an order.
❌ `503` "catalog is unavailable".
✅ `curl localhost:8092/api/v1/orders` still works, because reading orders does not need catalog.
Start catalog again and wait about 10 seconds: ✅ `201`.

### F7. Eureka goes down
With catalog and order running, press Ctrl+C in the Eureka tab, wait 20 seconds, place an order.
✅ **Still `201`**: order uses its cached copy of the registry. Services log connection errors meanwhile.
Start Eureka again: both services register again within seconds.
**Limit:** while Eureka is down, order cannot learn about new or moved instances.

## 8. Stop everything
Press **Ctrl+C** in each tab: order, then catalog, then Eureka.
If a tab was closed but its service still runs, stop it by port (8761, 8091, 8092 or 8191):
```bash
lsof -ti tcp:8092 -sTCP:LISTEN | xargs kill
```
No output from this means everything is stopped:
```bash
lsof -nP -iTCP:8761 -iTCP:8091 -iTCP:8092 -iTCP:8191 -sTCP:LISTEN
```
MySQL keeps running and your data is kept.

## 9. Troubleshooting

| Symptom | Likely cause / fix |
|---------|--------------------|
| `Port ... was already in use` | an old copy is running; stop it by port (step 8) |
| `Access denied for user '..._app'` | run the setup in step 4, or set `DB_PASSWORD` |
| `Communications link failure` | MySQL is not running |
| `503` right after startup | order has not fetched the registry yet; wait 10 seconds |
| Service missing on the dashboard | restart it so it runs the latest code; refresh |
| `Connection refused` to 8761 in logs | Eureka is not running |

## 10. Check your understanding
1. Why does `order` use `http://catalog` without a port?
2. Who chooses the instance: Eureka or order?
3. Why did F4 fail only some of the time?
4. Why does F7 still succeed, and when would it stop succeeding?
5. Why must a service-to-service call have a timeout?

<details><summary>Answers</summary>

1. `catalog` is the service name; the load balancer swaps in a real host and port.
2. Order. Eureka only provides the list.
3. Round robin still included the dead copy, so only the calls sent to it failed.
4. Order has a cached registry. It stops working once that list no longer matches reality.
5. Otherwise a hanging dependency ties up the caller's requests and the failure spreads.
</details>

## Appendix A: use the registry by hand
`discovery-server/demo-registry.sh register | query | heartbeat | deregister` imitates an instance
called `DEMO-SERVICE`. See [`../notes/phase2-01-eureka-server.md`](../notes/phase2-01-eureka-server.md).

## Appendix B: Docker (Phase 1 only)
`compose.yaml` runs catalog and order with Postgres but **has no Eureka**, so in this lesson creating an
order there returns `503`. Use the steps above instead.

The short heartbeats, fast caches and disabled self-preservation are **learning settings**. Do not copy
them to production.
