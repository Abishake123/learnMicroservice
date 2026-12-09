# ShopLite — Lesson 03: how Spring Cloud LoadBalancer chooses an instance

Roadmap: [`../ROADMAP.md`](../ROADMAP.md)

**Contents:** [About](#1-what-this-lesson-is-about) · [How it works](#2-how-it-works) · [Code](#3-code-to-read) ·
[Setup](#4-setup-once) · [Run](#5-run-it) · [Two copies + POST](#6-walkthrough-two-copies-one-post) ·
[Strategies](#7-experiments-strategies) · [Failure scenarios](#8-failure-scenarios) · [Stop](#9-stop-everything) ·
[Troubleshooting](#10-troubleshooting) · [Quiz](#11-check-your-understanding)

---

## 1. What this lesson is about

You run **two or three copies of `catalog`**. Each time `order` calls `http://catalog/...`, something has to
pick one. That is **Spring Cloud LoadBalancer**, running *inside* `order` (client-side load balancing).
It replaces Netflix Ribbon, which is retired.

**After this lesson you can:**
- see which copy served each request
- switch between **round robin**, **random** and **weighted** choice
- explain what happens when a copy is added, stopped or crashes

| Lesson | Topic | Where |
|--------|-------|-------|
| 01 | Eureka server and clients | git tag `lesson-01-eureka` |
| 02 | Calling a service by name | git tag `lesson-02-loadbalanced` |
| 03 | How the instance is chosen | this guide |

| Service | Port | Job |
|---------|------|-----|
| discovery-server | 8761 | registry + dashboard |
| catalog (2 or 3 copies) | 8091, 8191, 8291 | products; all share MySQL `shoplite_catalog` |
| order | 8092 | calls catalog; MySQL `shoplite_order` |

## 2. How it works

```mermaid
flowchart LR
    You -->|request| O[order]
    O --> L{Spring Cloud<br/>LoadBalancer}
    E[(Eureka)] -.->|list of instances| L
    L -->|choice| A[catalog 8091]
    L -.-> B[catalog 8191]
    L -.-> C[catalog 8291]
```

For every call to `http://catalog/...`:
1. **List:** get the instances of `catalog` (from the Eureka client's copy, cached 5s here, 35s by default).
2. **Adjust:** optionally change that list, for example repeat heavier instances (weighted).
3. **Choose:** pick one (round robin by default, or random).
4. **Rewrite and send:** `http://catalog/...` becomes `http://localhost:8191/...`.

| Strategy | Rule | Turn it on |
|----------|------|-----------|
| Round robin | take turns | default, nothing to do |
| Random | any copy each time | `--lb.strategy=random` (our own switch, see the code) |
| Weighted round robin | heavier copies get more | `--spring.cloud.loadbalancer.configurations=weighted` (built in) plus a `weight` on the instance |

## 3. Code to read

Java files are under `<service>/src/main/java/com/shoplite/<service>/`.

| Service | File | What to notice |
|---------|------|----------------|
| order | `client/HttpClientConfig.java` | `@LoadBalanced` is what plugs the load balancer into `RestClient` |
| order | `client/LoadBalancerConfig.java` | `@LoadBalancerClient(name = "catalog", ...)`: settings for one target service |
| order | `client/CatalogLoadBalancerStrategy.java` | swaps round robin for `RandomLoadBalancer`; deliberately no `@Configuration` |
| order | `demo/LoadBalancerDemoController.java` | teaching endpoint that counts who answered |
| catalog | `common/ServedByFilter.java` | logs `>>> catalog:<port> handling ...` and adds `X-Served-By` |
| order | `client/CatalogClient.java` | logs who answered, or why the call failed, and picks the HTTP status |

## 4. Setup (once)

> Every command with a path starts from the `eureka-service-registry-discovery` folder of your clone,
> so open each new terminal tab there. If `mysql` is on your PATH, use it instead of the full path.

You need Java 17, MySQL on port 3306, and ports 8761, 8091, 8191, 8291, 8092 free.

Create the databases and users. It asks for your MySQL **root** password; no output means success.
```bash
/usr/local/mysql/bin/mysql -u root -p < shoplite/db/init-mysql.sql
```
The script and the services both use the placeholder password `changeme`, so no extra setup is needed.
If you pick other passwords, or the users already exist with different ones, set `DB_PASSWORD` in each
service's tab. `DB_URL` and `DB_USER` override the other defaults. Hibernate creates the tables.

## 5. Run it

Open these tabs in this order. **Skip tab 4 for the two-copy walkthrough (step 6) and the failure scenarios (step 8).** Ready means the log shows `Started ...Application`.

**Tab 1: Eureka**
```bash
cd shoplite/discovery-server && ./mvnw clean spring-boot:run
```
**Tab 2: catalog copy A (8091)**
```bash
cd shoplite/catalog && ./mvnw clean spring-boot:run
```
Wait until copy A has started before starting B and C (they share one build folder, so no `clean`).

**Tab 3: catalog copy B (8191)**
```bash
cd shoplite/catalog && ./mvnw spring-boot:run -Dspring-boot.run.arguments=--server.port=8191
```
**Tab 4: catalog copy C (8291), only for the strategy experiments (step 7)**
```bash
cd shoplite/catalog && ./mvnw spring-boot:run -Dspring-boot.run.arguments=--server.port=8291
```
**Tab 5: order**
```bash
cd shoplite/order && ./mvnw clean spring-boot:run
```
Wait about 10 seconds. Use a spare tab for the checks.

## 6. Walkthrough: two copies, one POST

Running: Eureka, catalog A (8091), catalog B (8191) and `order`. Both copies show on http://localhost:8761.

Each order with **one item** makes `order` call `catalog` **once**. Send this:
```bash
curl -i -X POST localhost:8092/api/v1/orders -H 'Content-Type: application/json' -d '{"customerEmail":"a@b.com","items":[{"productId":1,"quantity":1}]}'
```
✅ `HTTP/1.1 201`, and **one** of the catalog tabs prints a line:
```
c.s.catalog.common.ServedByFilter : >>> catalog:8091 handling GET /api/v1/products/1
```
Send it again. ✅ This time the **other** catalog tab prints it. The `order` tab shows who answered:
```
Product 1 served by catalog:8091
Product 1 served by catalog:8191
```
✅ Six POSTs give A, B, A, B, A, B: 3 lines in each catalog tab. Either copy may go first.

**What happened on each POST**
1. You called `order`.
2. `order` asked for `http://catalog/api/v1/products/1`.
3. The load balancer inside `order` took the next copy in its list.
4. That copy logged the request and answered, and `order` saved the order.

## 7. Experiments: strategies

Start copy C too (tab 4).

The demo endpoint calls catalog 12 times (change with `?calls=`, up to 100):
```bash
curl "localhost:8092/api/v1/lb-demo?calls=12"
```
Example answer (shortened):
```json
{"strategy":"round robin (default)",
 "instancesInRegistry":["catalog:8091 (weight 1)","catalog:8191 (weight 1)","catalog:8291 (weight 1)"],
 "totals":{"catalog:8091":4,"catalog:8191":4,"catalog:8291":4},
 "sequence":["catalog:8191","catalog:8291","catalog:8091","catalog:8191", "..."]}
```

### E1. Round robin (default)
✅ Three instances listed, `totals` 4 / 4 / 4, and `sequence` repeats the same cycle.
The cycle can start at any copy.

### E2. Random
Stop `order` (Ctrl+C) and start it with:
```bash
cd shoplite/order && ./mvnw spring-boot:run -Dspring-boot.run.arguments=--lb.strategy=random
```
✅ 12 calls are usually **uneven** (one of our runs: 3 / 7 / 2) with repeats in a row.
✅ With `?calls=60` it evens out (our run: 21 / 19 / 20).

### E3. Weighted
Restart copy C with a weight of 3:
```bash
cd shoplite/catalog && ./mvnw spring-boot:run -Dspring-boot.run.arguments="--server.port=8291 --eureka.instance.metadata-map.weight=3"
```
Restart `order` with:
```bash
cd shoplite/order && ./mvnw spring-boot:run -Dspring-boot.run.arguments=--spring.cloud.loadbalancer.configurations=weighted
```
✅ `?calls=50` gives 10 / 10 / **30**: shares follow the weights 1 : 1 : 3.

Now restart `order` **without** the argument. ✅ The split is equal again, although copy C still says
weight 3. A weight is only a label until the weighted setting reads it.

## 8. Failure scenarios

Run with **two copies** (A and B) and default `order`. After each scenario, start whatever you stopped
and wait 15 seconds. This loop sends an order every 2 seconds so you can watch the behaviour change:
```bash
for i in $(seq 20); do curl -s -o /dev/null -w "%{http_code} %{time_total}s\n" -X POST localhost:8092/api/v1/orders -H 'Content-Type: application/json' -d '{"customerEmail":"a@b.com","items":[{"productId":1,"quantity":1}]}'; sleep 2; done
```
`201` = order saved, `503` = "catalog is unavailable". The times below are from our runs with this
project's short timers; yours will differ by a few seconds.

| # | Scenario | What you see |
|---|----------|--------------|
| F1 | One copy stopped cleanly | maybe a `503` or so right away, then all `201` |
| F2 | One copy crashes | every other order `503` for about 20s, then all `201` |
| F3 | One copy freezes | every other order slow (3s) and `503`, for about 20s |
| F4 | Eureka down | orders keep working |
| F5 | Eureka down **and** a copy crashes | every other order `503` until Eureka is back |
| F6 | Order with two items, one copy just crashed | whole order `503`, nothing saved |
| F7 | All copies down | all `503` |
| F8 | Product does not exist | `422` |

### F1. One copy stopped cleanly
Press **Ctrl+C** in copy B, then start the loop.
✅ All orders go to A. ❌ One may fail in the first seconds (our run: 1 of 19).

**Why:** B tells Eureka goodbye, but `order` holds a cached list that is a few seconds old.
Start B again: ✅ it gets traffic again with no change to `order`.

### F2. One copy crashes
```bash
lsof -ti tcp:8191 -sTCP:LISTEN | xargs kill -9
```
❌ `503` each time the cycle reaches B. ✅ After about 20 to 40 seconds B leaves the list and all are `201`.
The `order` tab shows `Call to catalog failed: I/O error ...`.

**Why:** a killed process sends no goodbye. Eureka removes it only when its heartbeats stop for long
enough. With default timers this takes minutes, not seconds.

### F3. One copy freezes (alive, but not answering)
```bash
kill -STOP $(lsof -ti tcp:8191 -sTCP:LISTEN)
```
❌ `503 3.0s`: `order` waits for its 3 second read timeout. ✅ After about 20 seconds B is removed
because its heartbeats stopped. Wake it up:
```bash
kill -CONT $(lsof -ti tcp:8191 -sTCP:LISTEN)
```
✅ Within 20 seconds it registers again and takes turns.

**Why:** without a timeout, every second request would hang and use up `order`'s threads.

### F4. Eureka down
Press **Ctrl+C** in the Eureka tab.
✅ Orders stay `201` and still alternate between A and B.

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
Crash A and B, then start the loop.
❌ All `503`. The log first says `I/O error ...` and, once Eureka has removed both,
`No instances available for catalog`.

### F8. Product does not exist
```bash
curl -i -X POST localhost:8092/api/v1/orders -H 'Content-Type: application/json' -d '{"customerEmail":"a@b.com","items":[{"productId":9999,"quantity":1}]}'
```
❌ `422` "Product 9999 does not exist in catalog". This is **not** an outage: catalog answered correctly,
and retrying another copy would not help.

**The lesson:** load balancing spreads requests; it does **not** retry a failed one on another copy as
set up here. Retries and circuit breakers come in Phase 3.

## 9. Stop everything
Press **Ctrl+C** in each tab: order, then the catalogs, then Eureka.
To stop a service whose tab was closed, use its port:
```bash
lsof -ti tcp:8291 -sTCP:LISTEN | xargs kill
```
No output from this means everything is stopped:
```bash
lsof -nP -iTCP:8761 -iTCP:8091 -iTCP:8191 -iTCP:8291 -iTCP:8092 -sTCP:LISTEN
```

## 10. Troubleshooting

| Symptom | Likely cause / fix |
|---------|--------------------|
| Fewer copies listed than you started | a copy is still starting, or wait 10 seconds and retry |
| No `>>>` line in a catalog tab | restart that copy so it runs the current code |
| All calls go to one copy | only one copy is registered; check http://localhost:8761 |
| Strategy still says round robin | restart `order` with the argument; it is read at startup |
| `Port ... was already in use` | an old copy is running; stop it by port (step 9) |
| `Access denied for user '..._app'` | run the setup in step 4, or set `DB_PASSWORD` |

## 11. Check your understanding
1. Where does the load balancer run, and who gives it the list?
2. Why is random uneven for 12 calls but even for 60?
3. When would you use weights?
4. Why does a crash cause failures for longer than Ctrl+C?
5. What replaced Ribbon?

<details><summary>Answers</summary>

1. Inside `order`. The list comes from the Eureka client.
2. Chance evens out only over many tries.
3. Copies of different size, or sending a small share to a new version.
4. Ctrl+C deregisters, so only cached lists are stale. A killed process stays listed until its lease expires.
5. Spring Cloud LoadBalancer.
</details>

Short heartbeats, fast caches and disabled self-preservation are **learning settings**; do not copy them
to production. The Docker Compose file belongs to Phase 1 and has no Eureka, so it does not run this lesson.
