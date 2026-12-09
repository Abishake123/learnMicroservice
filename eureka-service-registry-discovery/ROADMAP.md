# Microservices Mastery Roadmap

**Learner:** 4-year Spring Boot developer · **Stack:** Java 17 (installed; 21 optional), Spring Boot 3.x, Spring Cloud, Docker, Kafka, Kubernetes
**Started:** Day 1 · **Today:** Day 5 (2026-11-22) · **Pace assumed:** ~1 hour/day, ~1–2 weeks per phase (adjust freely)

**Legend:** `[ ]` todo · `[~]` in progress · `[x]` done
**Rule:** a topic is only `[x]` when you have *built it or explained it without notes*. Reading alone doesn't count.

---

## Progress Dashboard

| # | Phase | Level | Status | Started | Finished |
|---|-------|-------|--------|---------|----------|
| 0 | Theory foundations | Beginner | ✅ Done (Days 1–4) | Day 1 | Day 4 |
| 1 | First services + Docker | Beginner | 🟡 Almost done (needs exit test) | Day 5 | |
| 2 | Service communication & edge | Beginner | 🟡 In progress | 2026-11-30 | |
| 3 | Resilience | Intermediate | ⬜ | | |
| 4 | Data consistency (Saga, Outbox) | Intermediate | ⬜ | | |
| 5 | Async messaging & event-driven | Intermediate | ⬜ | | |
| 6 | Security (OAuth2/OIDC) | Intermediate | ⬜ | | |
| 7 | Observability | Advanced | ⬜ | | |
| 8 | Testing microservices | Advanced | ⬜ | | |
| 9 | Kubernetes | Advanced | ⬜ | | |
| 10 | CI/CD & GitOps | Advanced | ⬜ | | |
| 11 | Advanced architecture (DDD, mesh, migration) | Expert | ⬜ | | |
| 12 | Capstone & mastery review | Master | ⬜ | | |

**Overall:** 1 / 13 phases complete.

---

## The Spine Project: "ShopLite"

One project grows through every phase so each concept lands on real code.

Services: **catalog**, **order**, **inventory**, **payment**, **notification**, plus **api-gateway**, **config-server**, **discovery**, **auth (Keycloak)**.
Core scenario: *place order → reserve stock → charge payment → notify user*, with failure at every step.

---

## Phase 0 — Theory Foundations ✅
- [x] Monolith vs microservices (trade-offs, when NOT to use microservices)
- [x] Architecture patterns overview (gateway, discovery, saga, CQRS, etc. at concept level)
- [x] ADR written in Phase 1 (`adr/ADR-001-service-boundaries.md`)

---

## Phase 1 — First Services + Docker (Beginner)
**Setup checklist:**
- [x] Java 17 installed
- [x] Maven 3.9.9 installed
- [x] Docker Desktop installed (Docker 29.9.3, Compose v5.7.0, hello-world OK)
- [ ] IDE ready (IntelliJ / VS Code)

**Goal:** two independently runnable Spring Boot services, each with its own DB, in containers.
- [x] Service boundaries: split ShopLite by business capability (bounded context intro)
- [x] Build `catalog` and `order` services (REST, Spring Data JPA, validation, DTOs)
  - [x] `catalog` — CRUD API, validation, ProblemDetail errors, H2 + `postgres` profile (`shoplite/catalog`, port 8091)
  - [x] `order` — orders + items, price snapshot, cancel action, 400/404/409 (`shoplite/order`, port 8092)
- [x] Database-per-service (Postgres per service); why no shared DB — catalog-db + order-db, verified isolated
- [x] Dockerfile (multi-stage, layered jars, non-root), `.dockerignore` — `shoplite/catalog/Dockerfile`
- [x] Docker Compose: services + DBs on one network — `shoplite/compose.yaml` (4 containers)
- [~] Externalized config, profiles, env vars (12-factor basics) — profiles done in catalog, env vars wired for DB
- [x] Health endpoints with Actuator (`/actuator/health`, liveness/readiness)
- [x] Write ADR-001: why these boundaries — `adr/ADR-001-service-boundaries.md`

**Exit test:** `docker compose up` brings up both services ✅ (verified); you can explain why they must not share a table (⬜ your turn).
**Decision:** automated tests skipped for now — learning project; real testing is Phase 8 (Testcontainers + contract tests).

## Phase 2 — Communication & Edge (Beginner)
**Goal:** services find and call each other through one entry point.
- [~] Sync calls: `RestClient` / `WebClient` / OpenFeign; timeouts always set — `RestClient` + timeouts done in `rest-communication/`
- [~] Service discovery (Eureka, then compare with K8s DNS)
  - [x] Eureka **server** — `shoplite/discovery-server` (:8761), guide `notes/phase2-01-eureka-server.md`
  - [x] Eureka **clients** — `catalog` and `order` register
  - [x] `order` discovers and calls `catalog` by name (lesson 02, `@LoadBalanced RestClient`, 2 instances)
  - [x] OpenFeign: `order` calls `catalog` through a `@FeignClient` interface (lesson 04)
  - [ ] Compare with K8s DNS
- [ ] Spring Cloud Gateway: routing, filters, rate limiting basics
- [ ] Centralized config (Spring Cloud Config or Compose/K8s configmaps)
- [ ] API design: versioning, error format (RFC 7807 ProblemDetail), pagination
- [x] Order → Catalog price lookup over HTTP — `rest-communication/` (manual URL; Eureka-based call still pending)

**Exit test:** client hits only the gateway; killing and restarting a service instance doesn't need config edits.

## Phase 3 — Resilience (Intermediate)
**Goal:** one failing service does not take down the system.
- [ ] Failure modes: latency, partial failure, cascading failure, retry storms
- [ ] Resilience4j: timeout, retry (with backoff + jitter), circuit breaker, bulkhead, rate limiter
- [ ] Fallbacks and graceful degradation
- [ ] Idempotency keys (retries must be safe)
- [ ] Inject failures (Toxiproxy / manual kill) and watch breakers open

**Exit test:** stop `catalog`; `order` degrades gracefully, recovers automatically when it returns.

## Phase 4 — Data Consistency (Intermediate)
**Goal:** correct business outcomes without distributed transactions.
- [ ] Why 2PC/XA is avoided; eventual consistency
- [ ] Saga: orchestration vs choreography (build both for order flow)
- [ ] Compensating transactions
- [ ] Transactional Outbox pattern (+ polling publisher or Debezium CDC)
- [ ] Idempotent consumers / inbox pattern
- [ ] Data duplication & read-model denormalization

**Exit test:** payment fails mid-order → stock is released, order ends `CANCELLED`, no orphaned state.

## Phase 5 — Async Messaging & Event-Driven (Intermediate)
**Goal:** decouple services with events.
- [ ] Kafka fundamentals: topics, partitions, consumer groups, offsets, ordering guarantees
- [ ] Spring for Apache Kafka (producer/consumer, error handling, DLT, retries)
- [ ] RabbitMQ contrast (queues vs logs; when to pick which)
- [ ] Event design: schema, versioning, Avro/JSON Schema + registry
- [ ] Delivery semantics: at-least-once, exactly-once myths
- [ ] CQRS (build one read model); Event Sourcing (understand, when to avoid)
- [ ] Notification service driven purely by events

**Exit test:** consumer crashes mid-stream; on restart no event is lost or double-applied.

## Phase 6 — Security (Intermediate)
**Goal:** authenticated, authorized, least-privilege services.
- [ ] OAuth2 / OIDC concepts: flows, JWT, scopes vs roles
- [ ] Keycloak as identity provider
- [ ] Gateway as OAuth2 client; services as resource servers
- [ ] Service-to-service auth (client credentials, token propagation)
- [ ] Secrets management (Vault / K8s secrets), no secrets in images
- [ ] mTLS concept, OWASP API top 10 checklist

**Exit test:** unauthenticated call → 401; wrong role → 403; internal-only endpoint unreachable from outside.

## Phase 7 — Observability (Advanced)
**Goal:** debug a request across 5 services in minutes.
- [ ] Three pillars: logs, metrics, traces
- [ ] Structured logging + correlation/trace IDs
- [ ] Micrometer → Prometheus → Grafana dashboards (RED/USE metrics)
- [ ] Distributed tracing: OpenTelemetry + Tempo/Jaeger
- [ ] Central logs: Loki or ELK
- [ ] SLI/SLO/alerts basics

**Exit test:** given an artificially slow order, find the guilty service from one trace.

## Phase 8 — Testing Microservices (Advanced)
**Goal:** confidence without a giant end-to-end suite.
- [ ] Test pyramid for services; what to avoid
- [ ] Testcontainers (Postgres, Kafka) for integration tests
- [ ] Consumer-driven contract tests (Pact or Spring Cloud Contract)
- [ ] Component tests with WireMock
- [ ] Minimal E2E smoke suite; chaos basics

**Exit test:** a breaking API change in `catalog` fails CI *before* deployment.

## Phase 9 — Kubernetes (Advanced)
**Goal:** run ShopLite on a real orchestrator.
- [ ] Core objects: Pod, Deployment, Service, Ingress, ConfigMap, Secret
- [ ] Liveness / readiness / startup probes wired to Actuator
- [ ] Resource requests/limits, HPA autoscaling
- [ ] Rolling updates and rollbacks
- [ ] Helm (or Kustomize) packaging
- [ ] Local cluster: kind / minikube / Docker Desktop

**Exit test:** zero-downtime rolling deploy while a load test runs.

## Phase 10 — CI/CD & GitOps (Advanced)
- [ ] Pipeline per service (GitHub Actions): build, test, image, scan, push
- [ ] Monorepo vs polyrepo trade-offs
- [ ] GitOps with ArgoCD
- [ ] Deployment strategies: blue/green, canary, feature flags
- [ ] Image scanning, SBOM, supply-chain basics

**Exit test:** merge to main → automatically deployed to cluster, with rollback in one step.

## Phase 11 — Advanced Architecture (Expert)
- [ ] Domain-Driven Design: bounded contexts, aggregates, context maps, anti-corruption layer
- [ ] Service mesh (Istio/Linkerd): when it earns its complexity
- [ ] API composition, BFF, GraphQL federation
- [ ] Strangler Fig: migrating a monolith incrementally (apply to a real legacy app)
- [ ] Multi-tenancy, caching strategies, performance tuning, load testing (k6/Gatling)
- [ ] Cost, team topology & Conway's law; "modular monolith" as the sane default
- [ ] Cloud-native on AWS (ECS/EKS, SQS/SNS, RDS) — map ShopLite to managed services

## Phase 12 — Capstone & Mastery Review (Master)
- [ ] Full ShopLite deployed on K8s with CI/CD, auth, tracing, resilience, saga
- [ ] Run a game day: kill services, break the DB, replay events, document findings
- [ ] Write 5 ADRs defending your key decisions
- [ ] Teach-back: present the architecture and answer "why not a monolith?"
- [ ] Mock system-design interview: design a system (e.g. ride-hailing) in 45 min

---

## Weekly Cadence (suggested)
- **Day A–B:** concept + read official docs
- **Day C–E:** build it into ShopLite
- **Day F:** break it on purpose, fix it
- **Day G:** write notes, update this tracker, 5-question self-quiz

## Session Log
| Day | Date | Topic | Outcome / notes |
|-----|------|-------|-----------------|
| 1–4 | – | Monolith vs microservices, architecture patterns (theory) | Phase 0 complete |
| 5 | 2026-11-22 | Roadmap created; folder `` set as home for all notes + code | Phase 1 kickoff; Docker missing |
| 5 | 2026-11-22 | Built `catalog` service (Spring Boot 4.0.10, Java 17) | Verified with curl: 201/204/400/404/409. Docker install needs sudo password — run manually |
| 5 | 2026-11-22 | Dockerfile + Compose for catalog + Postgres | Verified: data survives catalog restart; image 564MB, runs as non-root |
| 5 | 2026-11-22 | Built `order` service + order-db; ADR-001 | Verified create/cancel/400/404/409; each DB holds only its own tables |
| – | 2026-11-30 | Phase 2 started: Eureka server (run with Java, no Docker) | Verified register/heartbeat/query/deregister/expiry via REST. Phase 1 self-check questions still open |
| – | 2026-12-01 | Switched catalog + order default DB to local MySQL (schema + user per service) | Verified on MySQL 9.2: create product/order, data survives restart, order_app denied on catalog schema |
| – | 2026-12-01 | catalog + order added as Eureka clients | Verified register (UP) and deregister on clean stop |
| – | 2026-12-04 | New project `rest-communication/`: order calls catalog by configured URL | Verified with in-memory DB: 201, 422, 503 (down and timeout). MySQL run pending |
| – | 2026-12-07 | Lesson 02: order calls catalog through Eureka | Verified on MySQL: calls split across 2 instances; crash gives temporary 503s; none registered gives 503 |
| – | 2026-12-08 | Lesson 03: load balancer strategies with 3 catalog copies | Verified round robin, random, weighted, remove/add, crash. Verified by user; tagged lesson-03-lb-strategies |
| – | 2026-12-10 | Lesson 04: OpenFeign replaces the hand-written RestClient in order | Verified on MySQL: round robin across 2 copies, random, weighted, 8 failure scenarios, request logging |

## Open Questions / Weak Spots
- (add things that confused you here; we revisit them)
