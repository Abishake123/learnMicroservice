# ADR-001: ShopLite service boundaries

**Status:** Accepted · **Date:** 2026-11-22

## Context
ShopLite sells products. A monolith would be simpler to start, but this project exists to learn microservices, and the domain has natural seams.

## Decision
Split by business capability, one database per service:
- **catalog** — what we sell (products, prices). Owns `catalog` DB.
- **order** — what customers bought. Owns `orders` DB.
- (later) inventory, payment, notification.

Services never read each other's tables; they talk through APIs (Phase 2) and events (Phase 5).

## Consequences
- `order_items` stores a **snapshot** (productId, sku, name, unitPrice) instead of a foreign key to products. Past orders stay correct if catalog prices change.
- No cross-service joins or transactions. Consistency across services becomes our problem (Phase 4: sagas/outbox).
- More moving parts: 2 apps + 2 databases to run, monitor and deploy.
- Phase 1 trusts caller-supplied prices — a known gap; Phase 2 makes order fetch prices from catalog.

## Alternatives considered
- **Modular monolith:** the sane default for most real teams; revisited in Phase 11.
- **Shared database:** rejected — couples schemas and deploys, defeats independence.
