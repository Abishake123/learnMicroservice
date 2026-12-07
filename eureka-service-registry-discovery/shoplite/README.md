# ShopLite — Lesson 03: how Spring Cloud LoadBalancer chooses an instance

Roadmap: [`../ROADMAP.md`](../ROADMAP.md)

**Contents:** [About](#1-what-this-lesson-is-about) · [How it works](#2-how-it-works) · [Code](#3-code-to-read) ·
[Setup](#4-setup-once) · [Run](#5-run-it) · [Experiments](#6-experiments-success-checks) ·
[Failure checks](#7-failure-checks) · [Stop](#8-stop-everything) · [Troubleshooting](#9-troubleshooting) ·
[Quiz](#10-check-your-understanding)

---

## 1. What this lesson is about

You run **three copies of `catalog`**. Each time `order` calls `http://catalog/...`, something has to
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
| catalog (3 copies) | 8091, 8191, 8291 | products; all share MySQL `shoplite_catalog` |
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
| catalog | `common/ServedByFilter.java` | adds `X-Served-By` to every response |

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

Five terminal tabs, in this order. Ready means the log shows `Started ...Application`.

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
**Tab 4: catalog copy C (8291)**
```bash
cd shoplite/catalog && ./mvnw spring-boot:run -Dspring-boot.run.arguments=--server.port=8291
```
**Tab 5: order**
```bash
cd shoplite/order && ./mvnw clean spring-boot:run
```
Wait about 10 seconds. Use a spare tab for the checks.

## 6. Experiments (success checks)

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

### E4. Remove a copy, then add it back
Press Ctrl+C in copy B, wait 10 seconds, run the demo.
✅ Two instances listed, calls shared between them, no failures.
Start copy B again, wait 10 seconds. ✅ It receives traffic again, with no change to `order`.

### E5. Real orders are balanced too
```bash
curl -i -X POST localhost:8092/api/v1/orders -H 'Content-Type: application/json' -d '{"customerEmail":"a@b.com","items":[{"productId":1,"quantity":2}]}'
```
✅ `201`. Repeat it and watch `served by` change in the order log.

## 7. Failure checks

### F1. A copy crashes
With three copies running and default `order`:
```bash
lsof -ti tcp:8191 -sTCP:LISTEN | xargs kill -9
```
Run the demo **immediately**: ❌ `FAILED` appears every time the cycle reaches the dead copy
(our run: 4 of 12).
Run it again after 40 seconds: ✅ the dead copy has left the list and nothing fails.

**Why:** a killed process sends no goodbye. Until its lease expires and the caches refresh, the load
balancer still thinks it exists. **Load balancing is not failure handling**; that needs retries and
circuit breakers (Phase 3).

### F2. No copies left
Stop all three catalogs, wait 15 seconds.
❌ The demo shows an empty instance list and only `FAILED`.
❌ Creating an order returns `503` "catalog is unavailable".

## 8. Stop everything
Press **Ctrl+C** in each tab: order, then the catalogs, then Eureka.
To stop a service whose tab was closed, use its port:
```bash
lsof -ti tcp:8291 -sTCP:LISTEN | xargs kill
```
No output from this means everything is stopped:
```bash
lsof -nP -iTCP:8761 -iTCP:8091 -iTCP:8191 -iTCP:8291 -iTCP:8092 -sTCP:LISTEN
```

## 9. Troubleshooting

| Symptom | Likely cause / fix |
|---------|--------------------|
| Fewer than 3 instances listed | a copy is still starting, or wait 10 seconds and retry |
| All calls go to one copy | only one copy is registered; check http://localhost:8761 |
| Strategy still says round robin | restart `order` with the argument; it is read at startup |
| `Port ... was already in use` | an old copy is running; stop it by port (step 8) |
| `Access denied for user '..._app'` | run the setup in step 4, or set `DB_PASSWORD` |

## 10. Check your understanding
1. Where does the load balancer run, and who gives it the list?
2. Why is random uneven for 12 calls but even for 60?
3. When would you use weights?
4. Why did a crash cause failures but Ctrl+C did not?
5. What replaced Ribbon?

<details><summary>Answers</summary>

1. Inside `order`. The list comes from the Eureka client.
2. Chance evens out only over many tries.
3. Copies of different size, or sending a small share to a new version.
4. Ctrl+C deregisters first. A killed process stays listed until its lease expires.
5. Spring Cloud LoadBalancer.
</details>

Short heartbeats, fast caches and disabled self-preservation are **learning settings**; do not copy them
to production. The Docker Compose file belongs to Phase 1 and has no Eureka, so it does not run this lesson.
