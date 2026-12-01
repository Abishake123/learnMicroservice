# ShopLite

Spine project for the microservices roadmap. See [`../ROADMAP.md`](../ROADMAP.md).

| Service | Port | Database | What it does |
|---------|------|----------|--------------|
| discovery-server | 8761 | none (in memory) | Eureka service registry + dashboard |
| catalog | 8091 | MySQL `shoplite_catalog` | product CRUD |
| order | 8092 | MySQL `shoplite_order` | create, list, cancel orders |

> **Current state:** `catalog` and `order` are Eureka **clients** and appear on the dashboard.
> They do **not call each other yet**.

## How Eureka is used here

### Today: registration and discovery only (no service-to-service calls)
```mermaid
sequenceDiagram
    participant U as You (curl / browser)
    participant C as catalog :8091
    participant E as Eureka :8761
    participant O as order :8092

    C->>E: register as CATALOG, then heartbeat every 5s
    O->>E: register as ORDER, then heartbeat every 5s
    C->>E: fetch registry every 5s
    O->>E: fetch registry every 5s
    Note over O: order holds a local copy:<br/>CATALOG = localhost:8091
    U->>C: GET /api/v1/products
    U->>O: POST /api/v1/orders (price supplied by you)
    Note over O,C: no call between order and catalog
```

| Question | Answer |
|----------|--------|
| Can `order` **find** `catalog`? | Yes, it downloads the registry |
| Does `order` **call** `catalog`? | No, there is no code for it yet |
| Do your curl requests go through Eureka? | No, you call each service's port directly |

### Next step (planned, NOT implemented yet)
```mermaid
sequenceDiagram
    participant U as You
    participant O as order
    participant L as LoadBalancer (inside order)
    participant C as catalog
    participant E as Eureka

    O->>E: fetch registry (background)
    U->>O: POST /api/v1/orders (productId + quantity)
    O->>L: GET http://catalog/api/v1/products/{id}
    L->>L: pick an instance from the cached registry
    L->>C: GET http://localhost:8091/api/v1/products/{id}
    C-->>O: product with the real price
    O-->>U: 201 order created
```
It needs a `@LoadBalanced` `RestClient.Builder` (or OpenFeign) in `order`.

> Paths in this guide are relative to the `eureka-service-registry-discovery` folder; each `cd` starts from there.
> The database script in step 2 runs from inside `shoplite/`.

## 1. Prerequisites
- Java 17, Maven wrapper (`./mvnw`, included)
- MySQL running locally on port 3306
- Ports 8761, 8091, 8092 free (8081 is taken on this machine, hence 809x)

## 2. One-time database setup
Asks for your MySQL **root** password. No output means success.
```bash
/usr/local/mysql/bin/mysql -u root -p < db/init-mysql.sql
```
Creates one schema and one user per service. The passwords are the placeholder `changeme`: change them in
that file, and set `DB_PASSWORD` in each service's tab. `DB_URL` and `DB_USER` can be overridden too. Tables are created by Hibernate on first start.

## 3. Start the application
Use **one terminal tab per service**. Start Eureka first.

**Tab 1: Eureka server**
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
A service is ready when its log shows `Started ...Application`.

## 4. Check health and open the dashboard
```bash
curl localhost:8761/actuator/health
```
```bash
curl localhost:8091/actuator/health
```
```bash
curl localhost:8092/actuator/health
```
Each should report `"status":"UP"`.

Open the **Eureka dashboard**:
```bash
open http://localhost:8761
```
Look at **Instances currently registered with Eureka**. With catalog and order running you should see
`CATALOG` (`catalog:8091`) and `ORDER` (`order:8092`), both UP, within a few seconds.
A warning that self-preservation is turned off is expected (learning setting).

## 5. Test service discovery

### 5a. With the real services
| Do | Observe (refresh the dashboard) |
|----|---------------------------------|
| Ctrl+C `catalog` | it deregisters and disappears within seconds |
| Start `catalog` again | it comes back |
| Second copy, new tab: `cd shoplite/catalog && ./mvnw spring-boot:run -Dspring-boot.run.arguments=--server.port=8191` | `CATALOG` shows 2 instances (stop it with Ctrl+C) |
| Crash test: `lsof -ti tcp:8091 -sTCP:LISTEN \| xargs kill -9` | no deregister; removed only after the lease expires |

### 5b. Registry API by hand
Run these in a spare tab. The script imitates a service instance called `DEMO-SERVICE`.
```bash
cd shoplite/discovery-server
```

| # | Command | Expected | What to observe |
|---|---------|----------|-----------------|
| 1 | `./demo-registry.sh register` | 204 | Refresh dashboard: `DEMO-SERVICE` listed |
| 2 | `./demo-registry.sh query` | 200 + JSON | This is what a caller reads: host, port, status |
| 3 | `./demo-registry.sh heartbeat` | 200 | Lease renewed |
| 4 | `./demo-registry.sh deregister` | 200 | Clean shutdown |
| 5 | wait ~5s, `./demo-registry.sh query` | 404 | Gone from registry |
| 6 | `./demo-registry.sh heartbeat` | 404 | Unknown instance: a real client would register again |

**Crash test:** run `register`, send no heartbeats, and run `query` every few seconds.
It turns into 404 after roughly 15–30s (10s lease + eviction timer + cache).

See the whole registry at any time:
```bash
curl -H 'Accept: application/json' localhost:8761/eureka/apps
```

## 6. Test the business APIs
```bash
curl localhost:8091/api/v1/products
```
```bash
curl -i -X POST localhost:8091/api/v1/products -H 'Content-Type: application/json' -d '{"sku":"HD-001","name":"Headset","price":59.9}'
```
(201 the first time, 409 if that sku already exists.)
```bash
curl -i -X POST localhost:8092/api/v1/orders -H 'Content-Type: application/json' -d '{"customerEmail":"a@b.com","items":[{"productId":1,"sku":"KB-001","productName":"Mechanical Keyboard","unitPrice":79.99,"quantity":2}]}'
```
```bash
curl localhost:8092/api/v1/orders
```
Cancel order 1 (409 if already cancelled):
```bash
curl -i -X POST localhost:8092/api/v1/orders/1/cancel
```

## 7. Stop the application
- Press **Ctrl+C** in each service's tab. Stop order and catalog first, then Eureka.
- If a tab is closed but the service still runs, stop it by port:
```bash
lsof -ti tcp:8092 -sTCP:LISTEN | xargs kill
```
```bash
lsof -ti tcp:8091 -sTCP:LISTEN | xargs kill
```
```bash
lsof -ti tcp:8761 -sTCP:LISTEN | xargs kill
```
- Confirm nothing is left (no output = all stopped):
```bash
lsof -nP -iTCP:8761 -iTCP:8091 -iTCP:8092 -sTCP:LISTEN
```
MySQL keeps running and your data is kept.

## Troubleshooting
| Symptom | Fix |
|---------|-----|
| `Port ... was already in use` | stop it with the port command in step 7 |
| `Access denied for user '..._app'` | run step 2 |
| `Communications link failure` | MySQL is not running |
| Instance not on dashboard | restart the service so it runs the latest code; wait a few seconds and refresh |
| Client logs `Connection refused` to 8761 | Eureka is not running; the service still starts and keeps retrying |

## Optional: Docker (Phase 1 setup)
Not needed for the steps above. Runs catalog and order with Postgres (Eureka is not included).
Stop the local services first, since the ports are the same.
```bash
cd shoplite && docker compose up --build -d
```
```bash
docker compose down
```
(`down` keeps data; `down -v` wipes it.)
