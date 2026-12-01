# Phase 2.1 — Service Discovery with Eureka (Server)

Project: `../shoplite/discovery-server` · Spring Boot 4.0.10 · Spring Cloud 2025.1.5 · Java 17 · no Docker

## 1. The problem
`order` must call `catalog`. A hard-coded `http://localhost:8091` breaks when catalog moves, changes port, or runs as 3 instances.
**Service discovery:** instances announce where they are; callers ask a **registry** by *name*. Eureka Server is that registry.

## 2. Flow diagram

```mermaid
sequenceDiagram
    participant C as catalog instance
    participant E as Eureka Server :8761
    participant O as order (caller)

    C->>E: 1. Register (POST /eureka/apps/CATALOG)
    E-->>C: 204
    loop every 30s by default
        C->>E: 2. Heartbeat (PUT .../CATALOG/{id})
        E-->>C: 200 (404 = unknown, register again)
    end
    O->>E: 3. Fetch registry (GET /eureka/apps)
    E-->>O: instances of CATALOG
    O->>C: 4. Call directly (Eureka is NOT in the request path)
    C->>E: 5. Deregister on clean shutdown (DELETE)
    Note over E: 6. Crashed instance: no heartbeats,<br/>lease expires, evicted
```

```mermaid
stateDiagram-v2
    [*] --> Registered: register
    Registered --> Registered: heartbeat
    Registered --> Removed: deregister (clean stop)
    Registered --> Expired: heartbeats stop (crash)
    Expired --> Removed: eviction timer
    Removed --> [*]
```

**Client-side vs server-side discovery.** Eureka is *client-side* discovery: the caller gets the list and picks an instance. In *server-side* discovery the caller hits a load balancer or router which does the lookup (AWS ALB, Kubernetes Service). "Eureka Server" is the registry itself, not server-side discovery.

## 3. Build it step by step

### Step 1 — Generate the project
start.spring.io: Maven, Java 17, group `com.shoplite`, artifact `discovery-server`; dependencies **Eureka Server** and **Actuator**.

### Step 2 — Check `pom.xml`
Two things matter:
- `spring-cloud-starter-netflix-eureka-server`
- the `spring-cloud-dependencies` BOM in `dependencyManagement` (version `2025.1.5`), so starters need no version.

### Step 3 — Enable the server
```java
@SpringBootApplication
@EnableEurekaServer
public class DiscoveryServerApplication { ... }
```

### Step 4 — Configure (`application.properties`)
| Property | Why |
|---|---|
| `server.port=8761` | conventional Eureka port |
| `eureka.client.register-with-eureka=false` | the server doesn't register itself |
| `eureka.client.fetch-registry=false` | it already holds the registry |
| `eureka.client.service-url.defaultZone` | where the registry lives (itself, when standalone) |

Learning-only tuning (never copy to production):

| Property | Default | Ours |
|---|---|---|
| `eureka.server.enable-self-preservation` | true | false |
| `eureka.server.eviction-interval-timer-in-ms` | 60000 | 5000 |
| `eureka.server.response-cache-update-interval-ms` | 30000 | 3000 |

### Step 5 — Run
```bash
cd ~/Desktop/learn/microservice/shoplite/discovery-server
./mvnw spring-boot:run
```
Dashboard: http://localhost:8761 · Health: http://localhost:8761/actuator/health

### Step 6 — Watch the server work (second terminal)
No client app yet, so `demo-registry.sh` imitates an instance over Eureka's REST API.
```bash
./demo-registry.sh register      # 204  -> refresh dashboard: DEMO-SERVICE appears
./demo-registry.sh query         # 200  -> instance JSON
./demo-registry.sh heartbeat     # 200  -> lease renewed
./demo-registry.sh deregister    # 200  -> wait ~3s, query gives 404
./demo-registry.sh heartbeat     # 404  -> server doesn't know it
```
**Crash test:** `register`, then send no heartbeats. The demo lease is 10s; in our run it was evicted after about 16s. Eureka's actual expiry can take up to about twice the lease duration, plus the eviction timer and cache delay.

## 4. Self-preservation (interview favourite)
If many heartbeats vanish at once, the cause is probably the **network**, not every service dying. With self-preservation on, Eureka stops evicting and keeps possibly stale entries (it favours availability over accuracy). Callers therefore still need timeouts and retries (Phase 3).

## 5. Production notes
- Run 2–3 Eureka servers that replicate to each other (peer awareness); one is a single point of failure.
- Secure the dashboard and REST API (Phase 6). Ours is open.
- Clients cache the registry, so they keep working briefly if Eureka goes down.
- On Kubernetes, built-in DNS and Services usually replace Eureka.

## 6. Self-check
1. Why is `register-with-eureka` false on the server?
2. What does a 404 on heartbeat tell a client to do?
3. Eureka goes down for one minute. Can `order` still call `catalog`? Why?
4. When would self-preservation hurt you?
