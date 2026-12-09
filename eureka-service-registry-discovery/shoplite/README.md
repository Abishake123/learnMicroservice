# ShopLite — Lesson 04: calling a service with OpenFeign

Roadmap: [`../ROADMAP.md`](../ROADMAP.md)

**Contents:** [About](#1-what-this-lesson-is-about) · [Why OpenFeign](#2-why-openfeign-the-issues-it-solves) ·
[How it works](#3-how-it-works) · [Code](#4-code-to-read) · [Setup](#5-setup-once) ·
[Run step by step](#6-run-it-step-by-step) · [Two copies + POST](#7-walkthrough-two-copies-one-post) ·
[Experiments](#8-experiments) · [Failure scenarios](#9-failure-scenarios) · [Stop](#10-stop-everything) ·
[Troubleshooting](#11-troubleshooting) · [Quiz](#12-check-your-understanding)

---

## 1. What this lesson is about

In lesson 02 `order` called `catalog` with hand-written `RestClient` code: build the URL, send, read the
answer, convert the JSON. That is the same plumbing for every endpoint of every service.

**OpenFeign** removes it. You write an **interface** that describes the remote API, and Feign generates
the HTTP client at startup, the same way Spring Data generates a repository from an interface.

**After this lesson you can:**
- declare a remote service as a Java interface with `@FeignClient`
- explain what Feign does for you and what it does not
- set timeouts per client and watch the exact request Feign sends
- predict what happens when a copy of the called service is stopped, crashed, frozen or missing

| Lesson | Topic | Where |
|--------|-------|-------|
| 01 | Eureka server and clients | git tag `lesson-01-eureka` |
| 02 | Calling a service by name | git tag `lesson-02-loadbalanced` |
| 03 | How the instance is chosen | git tag `lesson-03-lb-strategies-v2` |
| 04 | OpenFeign | this guide |

| Service | Port | Job |
|---------|------|-----|
| discovery-server | 8761 | registry + dashboard |
| catalog (2 or 3 copies) | 8091, 8191, 8291 | products; all share MySQL `shoplite_catalog` |
| order | 8092 | calls catalog through Feign; MySQL `shoplite_order` |

## 2. Why OpenFeign: the issues it solves

Take the call from lesson 03. For **one** endpoint it looks fine:
```java
restClient.get()
    .uri("/api/v1/products/{id}", id)
    .retrieve()
    .toEntity(ProductDto.class);
```
Now imagine `order` needs five endpoints of `catalog`, and `payment` and `shipping` need their own.

| # | Issue with hand-written HTTP code | What OpenFeign does |
|---|-----------------------------------|---------------------|
| 1 | **Repetition.** Every endpoint repeats URL building, sending, status checks and JSON conversion. | You declare the endpoint once, as one method. |
| 2 | **HTTP details leak into your code.** `RestClient`, URIs and headers appear next to business logic. | The caller sees `api.getProduct(1)`, a normal method call. |
| 3 | **Path strings and types are loose.** URL pieces are glued together in many places, and the JSON type is given at every call. | The path sits once in an annotation, next to typed arguments and a typed return value. (A wrong path still fails at runtime with a `404`, but there is one place to fix.) |
| 4 | **No single place shows what `catalog` offers.** The remote API is spread across the code. | The interface *is* the list of remote calls, and reads like documentation. |
| 5 | **Settings are scattered.** Timeouts and logging are set in Java, client by client. | Per-client properties: `spring.cloud.openfeign.client.config.catalog.*`. |
| 6 | **Hard to replace in tests.** A `RestClient` is awkward to fake. | An interface is trivial to mock. |

The same idea you already know from Spring Data: you declare an interface and the framework writes
the implementation.

**Three methods, side by side**

| Hand-written | OpenFeign |
|---|---|
| 3 methods of about 6 lines each, plus error handling | 3 lines in an interface |

```java
@FeignClient(name = "catalog", path = "/api/v1/products")
public interface CatalogApi {
    @GetMapping("/{id}")        ResponseEntity<ProductDto> getProduct(@PathVariable("id") Long id);
    @GetMapping                 List<ProductDto> list();
    @PostMapping                ProductDto create(@RequestBody ProductRequest request);
}
```
(Only `getProduct` exists in our project; the other two show how little each extra endpoint costs.)

**When to use it, and when not**
- ✅ Many calls to the same service, or several services: the saving grows with every endpoint.
- ✅ A team that wants the remote API visible as a Java interface.
- ➖ A single one-off call: `RestClient` is just as short.
- ❌ It does **not** give you retries, circuit breakers or fallbacks by itself. A crashed copy fails
  exactly as in lesson 03 (Phase 3 adds those).
- ➖ It is one more dependency. Spring also has a built-in way to declare HTTP interfaces
  (`@HttpExchange`); the idea is the same.

## 3. How it works

**Before (lesson 03) and after (this lesson), the call to catalog:**

| Lesson 03: `RestClient` | Lesson 04: OpenFeign |
|---|---|
| `restClient.get().uri("/api/v1/products/{id}", id).retrieve().toEntity(ProductDto.class)` | `api.getProduct(id)` |
| URL, headers and JSON conversion written by you | declared once in an interface |
| `@LoadBalanced` builder, base URL `http://catalog` | `@FeignClient(name = "catalog")` |
| timeouts set in Java code | timeouts set in `application.properties` |

```mermaid
sequenceDiagram
    participant S as OrderService
    participant F as CatalogApi (Feign proxy)
    participant L as LoadBalancer
    participant E as Eureka list (cached)
    participant C as catalog copy
    S->>F: getProduct(1)
    F->>L: GET http://catalog/api/v1/products/1
    L->>E: instances of "catalog"
    E-->>L: 8091, 8191
    L-->>F: pick 8191 (round robin)
    F->>C: GET http://localhost:8191/api/v1/products/1
    C-->>F: 200 + JSON + X-Served-By
    F-->>S: ResponseEntity of ProductDto
```

Choosing the copy is still lesson 03's load balancer. Feign only replaces the code that builds and
sends the request. Your `random` and `weighted` settings keep working.

**What Feign does not do:** retry a failed call or stop calling a broken service (circuit breaker).
That is Phase 3. A crashed copy gives the same failures as in lesson 03.

**Feign annotations at a glance**

| Annotation | Meaning |
|------------|---------|
| `@EnableFeignClients` | on the application class; tells Spring to find and implement Feign interfaces |
| `@FeignClient(name = "catalog")` | the service name in Eureka; the load balancer turns it into a host and port |
| `@FeignClient(path = "/api/v1/products")` | a prefix added to every method's path |
| `@GetMapping`, `@PostMapping`, ... | the same Spring MVC annotations you already use, now describing a call you *make* |
| `@PathVariable("id")`, `@RequestBody` | where each argument goes; write the name inside `@PathVariable` |
| return type `ResponseEntity<T>` | gives you status and headers too; plain `T` gives only the body |

## 4. Code to read

Java files are under `order/src/main/java/com/shoplite/order/`.

| File | What to notice |
|------|----------------|
| `client/CatalogApi.java` | **the whole HTTP client**: an interface with `@FeignClient` and `@GetMapping` |
| `OrderApplication.java` | `@EnableFeignClients` makes Spring find and implement such interfaces |
| `client/CatalogClient.java` | wraps the interface and turns Feign exceptions into our own (404 to 422, timeout to 503) |
| `resources/application.properties` | the two `spring.cloud.openfeign.client.config.catalog.*` timeouts |
| `pom.xml` | the new `spring-cloud-starter-openfeign` dependency |

Removed from lesson 03: `HttpClientConfig.java` (the `RestClient` builders). Catalog is unchanged.

## 5. Setup (once)

> Every command with a path starts from the `eureka-service-registry-discovery` folder of your clone,
> so open each new terminal tab there. If `mysql` is on your PATH, use it instead of the full path.

You need Java 17, MySQL on port 3306, and ports 8761, 8091, 8191, 8291, 8092 free.

Create the databases and users. It asks for your MySQL **root** password; no output means success.
```bash
/usr/local/mysql/bin/mysql -u root -p < shoplite/db/init-mysql.sql
```
The script and the services both use the placeholder password `changeme`, so no extra setup is needed.
If the users already exist with other passwords, set `DB_PASSWORD` in each service's tab.
Hibernate creates the tables.

## 6. Run it step by step

Do each step and check the result before moving on.

**Step 1: check the basics**
```bash
java -version
```
✅ Version 17 or higher. Then make sure MySQL is running and the ports are free:
```bash
lsof -nP -iTCP:8761 -iTCP:8091 -iTCP:8191 -iTCP:8291 -iTCP:8092 -sTCP:LISTEN
```
✅ No output means they are free.

**Step 2: get this lesson's code**
```bash
git clone https://github.com/Abishake123/learnMicroservice.git
```
```bash
cd learnMicroservice
```
```bash
git switch --detach lesson-04-openfeign
```
Then open every terminal tab below in the `eureka-service-registry-discovery` folder of this clone.

**Step 3: create the databases** (once): run the command in section 5. ✅ No output.

**Step 4: Tab 1, the registry (Eureka)**
```bash
cd shoplite/discovery-server && ./mvnw clean spring-boot:run
```
✅ The log ends with `Started DiscoveryServerApplication`. Open http://localhost:8761: the list of
instances is empty.

**Step 5: Tab 2, catalog copy A (8091)**
```bash
cd shoplite/catalog && ./mvnw clean spring-boot:run
```
✅ The log shows `registration status: 204`, then `Started CatalogApplication`.
Refresh the dashboard: `CATALOG` appears with one instance.

**Step 6: Tab 3, catalog copy B (8191).** Wait until A has started; the copies share a build folder,
so no `clean` here.
```bash
cd shoplite/catalog && ./mvnw spring-boot:run -Dspring-boot.run.arguments=--server.port=8191
```
✅ `registration status: 204`. The dashboard now shows `CATALOG` with two instances.

**Step 7: Tab 4, order**
```bash
cd shoplite/order && ./mvnw clean spring-boot:run
```
✅ The log ends with `Started OrderApplication`, and the dashboard shows `ORDER`. Wait about
10 seconds so `order` has fetched the list of catalog copies.

**Step 8: send your first request** from a spare tab, as shown in section 7.

Copy C (8291) is needed only for the weighted experiment.

## 7. Walkthrough: two copies, one POST

An order with **one item** makes `order` call `catalog` **once**:
```bash
curl -i -X POST localhost:8092/api/v1/orders -H 'Content-Type: application/json' -d '{"customerEmail":"a@b.com","items":[{"productId":1,"quantity":1}]}'
```
✅ `HTTP/1.1 201`, and **one** catalog tab prints:
```
c.s.catalog.common.ServedByFilter : >>> catalog:8091 handling GET /api/v1/products/1
```
Send it again. ✅ The **other** catalog tab prints the line. The `order` tab shows who answered:
```
Product 1 served by catalog:8091
Product 1 served by catalog:8191
```
✅ Six POSTs give A, B, A, B, A, B. Either copy may go first.

**What happened on each POST:** `OrderService` called `CatalogClient`, which called the Feign interface
`CatalogApi.getProduct(1)`. Feign asked the load balancer for the next copy of `catalog`, sent the GET
there, and returned the answer as a `ProductDto`. Then `order` saved the order.

## 8. Experiments

### E1. See exactly what Feign sends
Stop `order` (Ctrl+C) and start it with request logging on:
```bash
cd shoplite/order && ./mvnw spring-boot:run -Dspring-boot.run.arguments="--spring.cloud.openfeign.client.config.catalog.logger-level=full --logging.level.com.shoplite.order.client.CatalogApi=DEBUG"
```
Send the POST from section 7. ✅ The `order` tab now shows the request Feign built from the interface:
```
[CatalogApi#getProduct] ---> GET http://catalog/api/v1/products/1 HTTP/1.1
[CatalogApi#getProduct] <--- HTTP/1.1 200 (42ms)
[CatalogApi#getProduct] x-served-by: catalog:8191
[CatalogApi#getProduct] {"id":1,"sku":"KB-001","name":"Mechanical Keyboard", ...}
```
You never wrote that URL, header handling or JSON parsing.

### E2. The lesson 03 strategies still work
Start `order` with `--lb.strategy=random`, as in lesson 03, and call:
```bash
curl "localhost:8092/api/v1/lb-demo?calls=60"
```
✅ `"strategy":"random"` and an uneven split (our run, with three copies: 19 / 16 / 25).

For weighted, start copy C with a weight, then `order` with the weighted setting:
```bash
cd shoplite/catalog && ./mvnw spring-boot:run -Dspring-boot.run.arguments="--server.port=8291 --eureka.instance.metadata-map.weight=3"
```
```bash
cd shoplite/order && ./mvnw spring-boot:run -Dspring-boot.run.arguments=--spring.cloud.loadbalancer.configurations=weighted
```
✅ `?calls=50` gives 10 / 10 / **30**.

## 9. Failure scenarios

Run with **two copies** (A and B) and default `order`. After each scenario, start whatever you stopped
and wait 15 seconds. This loop sends an order every 2 seconds:
```bash
for i in $(seq 20); do curl -s -o /dev/null -w "%{http_code} %{time_total}s\n" -X POST localhost:8092/api/v1/orders -H 'Content-Type: application/json' -d '{"customerEmail":"a@b.com","items":[{"productId":1,"quantity":1}]}'; sleep 2; done
```
`201` = order saved, `503` = "catalog is unavailable". Times are from our runs with this project's
short timers; yours will differ by a few seconds.

| # | Scenario | What you see |
|---|----------|--------------|
| F1 | One copy stopped cleanly | maybe one `503` right away, then all `201` |
| F2 | One copy crashes | every other order `503` for about 20 to 30s, then all `201` |
| F3 | One copy freezes | every other order slow (3s) and `503`, until it is removed |
| F4 | Eureka down | orders keep working |
| F5 | Eureka down **and** a copy crashes | every other order `503` until Eureka is back |
| F6 | Order with two items, one copy just crashed | whole order `503`, nothing saved |
| F7 | All copies down | all `503` |
| F8 | Product does not exist | `422` |

### F1. One copy stopped cleanly
Press **Ctrl+C** in copy B, then start the loop.
✅ All orders go to A. ❌ One may fail in the first seconds (our run: 1 of 15).
**Why:** B says goodbye to Eureka, but `order` holds a cached list that is a few seconds old.
Start B again: ✅ it gets traffic again with no change to `order`.

### F2. One copy crashes
```bash
lsof -ti tcp:8191 -sTCP:LISTEN | xargs kill -9
```
❌ `503` each time the cycle reaches B. ✅ After about 30 seconds B leaves the list and all are `201`.
The `order` tab shows `Call to catalog failed: Connection refused executing GET http://catalog/...`.
**Why:** a killed process sends no goodbye. Eureka removes it only when its heartbeats have stopped for
long enough. With default timers this takes minutes, not seconds.

### F3. One copy freezes (alive, but not answering)
```bash
kill -STOP $(lsof -ti tcp:8191 -sTCP:LISTEN)
```
❌ `503 3.0s`, and the log says `Read timed out executing GET ...`: Feign gave up after the 3 second
`read-timeout` from `application.properties`. ✅ After about 30 seconds B is removed because its
heartbeats stopped. Wake it up:
```bash
kill -CONT $(lsof -ti tcp:8191 -sTCP:LISTEN)
```
✅ Within 20 seconds it registers again and takes turns.
**Why:** without these two properties Feign waits 10 seconds to connect and 60 to read, so a frozen
copy would tie up `order`'s threads.

### F4. Eureka down
Press **Ctrl+C** in the Eureka tab. ✅ Orders stay `201` and still alternate between A and B.
**Why:** `order` keeps its own copy of the list. Eureka is not in the request path.

### F5. Eureka down and then a copy crashes
With Eureka still stopped, crash B (the F2 command) and wait 40 seconds.
❌ Every other order is **still** `503`. Nobody can tell `order` that B is gone.
Start Eureka again: ✅ within about 45 seconds B is dropped and all orders are `201`.

### F6. Order with two items
Check how many orders exist, crash B (F2 command), then send a two-item order right away:
```bash
curl -s localhost:8092/api/v1/orders | grep -o '"totalElements":[0-9]*'
```
```bash
curl -i -X POST localhost:8092/api/v1/orders -H 'Content-Type: application/json' -d '{"customerEmail":"a@b.com","items":[{"productId":1,"quantity":1},{"productId":2,"quantity":1}]}'
```
❌ `503`, and the count is unchanged.
**Why:** two items mean two calls, so one goes to A and one to dead B. One failed call fails the whole
order, and `order` saves only after every call succeeds.

### F7. All copies down
Crash A and B, then start the loop. ❌ All `503`. The log first says `Connection refused ...` and, once
Eureka has removed both, `[503] ... Load balancer does not contain an instance for the service catalog`.

### F8. Product does not exist
```bash
curl -i -X POST localhost:8092/api/v1/orders -H 'Content-Type: application/json' -d '{"customerEmail":"a@b.com","items":[{"productId":9999,"quantity":1}]}'
```
❌ `422` "Product 9999 does not exist in catalog". This is **not** an outage: catalog answered correctly,
Feign raised a `404`, and `CatalogClient` translated it. Retrying another copy would not help.

**The lesson:** Feign makes the call easier to write, not safer. It does not retry or break the circuit
(Phase 3). It gives you clear error types to map, which `CatalogClient` does.

## 10. Stop everything
Press **Ctrl+C** in each tab: order, then the catalogs, then Eureka.
To stop a service whose tab was closed, use its port:
```bash
lsof -ti tcp:8191 -sTCP:LISTEN | xargs kill
```
No output from this means everything is stopped:
```bash
lsof -nP -iTCP:8761 -iTCP:8091 -iTCP:8191 -iTCP:8291 -iTCP:8092 -sTCP:LISTEN
```

## 11. Troubleshooting

| Symptom | Likely cause / fix |
|---------|--------------------|
| `order` fails at startup, `CatalogApi` bean not found | `@EnableFeignClients` missing on `OrderApplication` |
| Every order returns `502` | the Feign path does not match catalog's; compare `@GetMapping` with catalog's controller |
| `503` right after start | wait 10 seconds so `order` has fetched the list; check http://localhost:8761 |
| Fewer copies listed than you started | a copy is still starting; wait 10 seconds |
| No `>>>` line in a catalog tab | restart that copy so it runs the current code |
| `Port ... was already in use` | an old copy is running; stop it by port (section 10) |
| `Access denied for user '..._app'` | run the setup in section 5, or set `DB_PASSWORD` |

## 12. Check your understanding
1. What problem does `@FeignClient` solve, and what do you write instead of HTTP code?
2. Who chooses which copy of `catalog` gets the call: Feign or the load balancer?
3. Why set `connect-timeout` and `read-timeout` for the client?
4. A copy crashes. Does Feign retry the call on the other copy?
5. Why does `CatalogClient` still exist when `CatalogApi` already makes the call?

<details><summary>Answers</summary>

1. Repeated request-building and JSON code. You write an interface; Feign generates the client.
2. The load balancer (lesson 03). Feign asks it for a copy.
3. The defaults are 10s and 60s, so a frozen copy would block `order` for a long time.
4. No. Retries and circuit breakers come in Phase 3.
5. It translates Feign exceptions into our own, so the rest of `order` does not know Feign exists.
</details>

Short heartbeats, fast caches and disabled self-preservation are **learning settings**; do not copy them
to production. The Docker Compose file belongs to Phase 1 and has no Eureka, so it does not run this lesson.
