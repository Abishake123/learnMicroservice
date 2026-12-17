# ShopLite with RabbitMQ: asynchronous messaging

The same two services as the REST project (`catalog` and `order`), but they never call each other.
They talk through a **message broker** (RabbitMQ). This project also shows the three classic exchange types:
**topic**, **direct** and **fanout**.

- No Eureka, no Feign, no REST calls between the services.
- The broker runs in **Docker** (one container). The services run natively with `java -jar`.
- Java 17, Spring Boot 4.0.10, Spring AMQP, MySQL (one database per service).

| | catalog-service | order-service |
|---|---|---|
| Port | 9101 | 9102 |
| Database | `mq_catalog` | `mq_order` |
| Owns | products and **stock** | orders |

---

## Contents

1. Why messaging
2. The order flow
3. The three exchange types
4. Code to read
5. Setup
6. Run it step by step
7. Walkthrough: the order flow (topic)
8. Walkthrough: stock alerts (direct)
9. Walkthrough: announcements (fanout)
10. Failure scenarios F1 to F7
11. Publishing a message by hand
12. Stop and reset
13. Troubleshooting
14. Known gaps
15. Quiz

---

## 1. Why messaging

In the REST project, `order` called `catalog` and **waited** for the answer. If catalog was down, the order failed with a 503.

With a broker in the middle:

| | REST (waits) | Messaging (does not wait) |
|---|---|---|
| Catalog is down | The order fails (503) | The order is accepted and **waits**; it completes when catalog returns |
| Coupling | `order` must know catalog's address | `order` only knows the broker and an exchange name |
| Speed for the caller | Slow if catalog is slow | `POST` returns at once (202 Accepted) |
| Result | Known in the same response | Known **later** (the order is `PENDING`, then `CONFIRMED` or `REJECTED`) |
| Complexity | Low | Higher: eventual consistency, duplicates, dead letters |

The price you pay: the caller does not get the final answer immediately. You trade simplicity for resilience.

---

## 2. The order flow

```
 client            order-service            RabbitMQ                catalog-service
   | POST /orders        |                      |                          |
   |-------------------->| save order PENDING   |                          |
   |                     |--- order.placed ---->| [shoplite.events]        |
   |<-- 202 Accepted ----|                      |--> catalog.order-placed->|
   |                     |                      |        check + take stock|
   |                     |                      |<-------- order.result ---|
   |                     |<-- order.order-result|                          |
   |                     | CONFIRMED / REJECTED |                          |
   | GET /orders/{id}    |                      |                          |
   |-------------------->| status = CONFIRMED   |                          |
```

Order states: `PENDING` (waiting for catalog) then `CONFIRMED` (stock reserved, prices copied in) or `REJECTED` (with a reason).

---

## 3. The three exchange types in this project

An **exchange** receives messages and decides which **queues** get them, based on its type and the **routing key**.

| Type | Exchange | Rule | Used here for |
|---|---|---|---|
| **Topic** | `shoplite.events` | Key matches a **pattern** (`*` = one word, `#` = many) | The order flow (`order.placed`, `order.result`) and an audit queue bound with `order.*` |
| **Direct** | `shoplite.alerts` | Key must match **exactly** | Stock alerts: `low-stock` and `out-of-stock` go to different queues |
| **Fanout** | `shoplite.announcements` | Key is **ignored**; every bound queue gets a copy | A broadcast that both services receive |

Queues and bindings:

```
TOPIC   shoplite.events
          order.placed  --> catalog.order-placed   (catalog consumes)
          order.result  --> order.order-result     (order consumes)
          order.*       --> order.audit            (order logs everything)

DIRECT  shoplite.alerts
          low-stock     --> order.alerts.low-stock
          out-of-stock  --> order.alerts.out-of-stock

FANOUT  shoplite.announcements
                        --> order.announcements    (order)
                        --> catalog.announcements  (catalog)
```

Failed messages: `catalog.order-placed` and `order.order-result` each have a **dead-letter queue** (`*.dlq`).

---

## 4. Code to read

| File | What it shows |
|---|---|
| `order-service/.../order/OrderService.java` | Saves `PENDING`, publishes `order.placed`, applies the result (ignores duplicates) |
| `order-service/.../messaging/MessagingConfig.java` | Topic exchange, result queue, dead-letter setup, JSON converter |
| `order-service/.../messaging/ExchangeTypesConfig.java` | **Direct** and **fanout** exchanges, their queues and bindings, the `order.*` audit binding |
| `order-service/.../messaging/ExchangeTypesListeners.java` | One `@RabbitListener` per queue; each log line names the exchange type |
| `order-service/.../messaging/AnnouncementController.java` | Publishes to the fanout exchange (no routing key) |
| `catalog-service/.../messaging/OrderPlacedListener.java` | Consumes `order.placed`, answers `order.result`, sends direct alerts |
| `catalog-service/.../stock/StockService.java` | Reserves stock; idempotent through the `processed_orders` table |
| `catalog-service/.../messaging/ExchangeTypesConfig.java` | Catalog's own fanout queue |

Things to notice:
- Messages are **JSON text**. The two services each have their own copy of the message classes; there is no shared library.
- The stock change and the `processed_orders` row are saved in **one transaction**. That is what makes a repeated message harmless.
- Listener retry (`application.properties`): 3 attempts, 1 second then 2 seconds apart. After the last failure the message goes to the `.dlq` queue.

---

## 5. Setup

You need: Java 17, MySQL running locally, and Docker Desktop.

**5.1 Start Docker Desktop**, then start the broker (from this folder):

```bash
docker compose up -d
```

Check it is healthy (wait until it says `healthy`):

```bash
docker ps --filter name=shoplite-rabbitmq
```

The management UI is at <http://localhost:15672> (user `guest`, password `guest`).

**5.2 Create the databases** (asks for your MySQL root password):

```bash
mysql -u root -p < db/init-mysql.sql
```

This creates `mq_catalog` and `mq_order` with users `mq_catalog_app` and `mq_order_app`. The password is `changeme`: placeholder for local learning only.

**5.3 Build both services:**

```bash
(cd catalog-service && ./mvnw -q clean package -DskipTests)
```
```bash
(cd order-service && ./mvnw -q clean package -DskipTests)
```

---

## 6. Run it step by step

Open **two terminals**, both in this folder.

**Terminal 1: catalog**
```bash
java -jar catalog-service/target/catalog-service-0.0.1-SNAPSHOT.jar
```
**Terminal 2: order**
```bash
java -jar order-service/target/order-service-0.0.1-SNAPSHOT.jar
```

Success looks like this in each log:

```
CachingConnectionFactory : Attempting to connect to: [localhost:5672]
CachingConnectionFactory : Created new connection: rabbitConnectionFactory#...
```

Check health, and the seed data (catalog creates 3 products with stock 10, 5 and 2):

```bash
curl -s localhost:9101/actuator/health ; curl -s localhost:9102/actuator/health
curl -s localhost:9101/api/v1/products
```

| id | SKU | Name | Price | Stock |
|---|---|---|---|---|
| 1 | KB-001 | Mechanical Keyboard | 79.99 | 10 |
| 2 | MS-001 | Wireless Mouse | 29.50 | 5 |
| 3 | MN-001 | 27in Monitor | 289.00 | 2 |

Open the management UI, **Queues** tab. You should see 9 queues, each ordinary one with 1 consumer:
`catalog.announcements`, `catalog.order-placed`, `catalog.order-placed.dlq`, `order.alerts.low-stock`, `order.alerts.out-of-stock`, `order.announcements`, `order.audit`, `order.order-result`, `order.order-result.dlq`. (The two `.dlq` queues have 0 consumers: that is normal.)

---

## 7. Walkthrough: the order flow (topic)

### Step 1: place an order for 2 keyboards

```bash
curl -i -X POST localhost:9102/api/v1/orders \
  -H 'Content-Type: application/json' \
  -d '{"customerEmail":"asha@example.com","items":[{"productId":1,"quantity":2}]}'
```

The response is **202 Accepted**, with a `Location` header, and the order is still `PENDING`:

```json
{"id":1,"status":"PENDING","rejectionReason":null,"total":0,
 "items":[{"productId":1,"sku":null,"productName":null,"unitPrice":null,"quantity":2,"lineTotal":null}]}
```

Notice: no name and no price yet. Only catalog knows them.

### Step 2: read the order again (a second later)

```bash
curl -s localhost:9102/api/v1/orders/1
```

```json
{"id":1,"status":"CONFIRMED","rejectionReason":null,"total":159.98,
 "items":[{"productId":1,"sku":"KB-001","productName":"Mechanical Keyboard","unitPrice":79.99,"quantity":2,"lineTotal":159.98}]}
```

The name and unit price were copied from catalog into the order (a price **snapshot**).

### What each log shows

**catalog:**
```
OrderPlacedListener : >>> received order 1 with 1 line(s)
StockService        : Order 1: stock reserved
OrderPlacedListener : <<< answered order 1: accepted
```
**order:**
```
OrderService        : Order 1 accepted as PENDING and published
OrderResultListener : <<< answer for order 1: accepted
OrderService        : Order 1 is now CONFIRMED
[TOPIC   audit order.*] key=order.placed orderId=1
[TOPIC   audit order.*] key=order.result orderId=1
```

The last two lines are the **topic wildcard**: the `order.audit` queue is bound with `order.*`, so it received both messages, while `catalog.order-placed` (bound to exactly `order.placed`) only received one.

### Step 3: order something that does not exist

```bash
curl -s -X POST localhost:9102/api/v1/orders -H 'Content-Type: application/json' \
  -d '{"customerEmail":"asha@example.com","items":[{"productId":99,"quantity":1}]}'
```
A moment later `GET /api/v1/orders/<id>` shows:
```json
{"status":"REJECTED","rejectionReason":"Product 99 does not exist"}
```
Note the `POST` itself still returned 202. The rejection arrives **later**. Compare with the REST project, which answered 422 immediately.

---

## 8. Walkthrough: stock alerts (direct)

After a successful order, catalog looks at what is left. At 2 or fewer it sends an alert to the **direct** exchange with the key `low-stock`; at 0 it uses `out-of-stock`. The exact key picks the queue.

The monitor has stock 2. Order one monitor, **twice**:

```bash
curl -s -X POST localhost:9102/api/v1/orders -H 'Content-Type: application/json' \
  -d '{"customerEmail":"asha@example.com","items":[{"productId":3,"quantity":1}]}'
```

Run it a first time (1 left), wait a second, then a second time (0 left). In the **order** log:

```
WARN   [DIRECT  low-stock]    27in Monitor (MN-001) has only 1 left
ERROR  [DIRECT  out-of-stock] 27in Monitor (MN-001) is SOLD OUT
```

Each alert went to a **different queue** because the routing key matched exactly one binding.

Now a third time: the order is rejected, and no alert is sent (nothing was reserved):

```json
{"status":"REJECTED","rejectionReason":"Not enough stock for MN-001 (wanted 1, have 0)"}
```

---

## 9. Walkthrough: announcements (fanout)

```bash
curl -i -X POST localhost:9102/api/v1/announcements \
  -H 'Content-Type: application/json' \
  -d '{"message":"Sale starts at 9am"}'
```

Response: `202`, body `{"message":"Sale starts at 9am","sentBy":"order-service"}`.

One message, **two logs**: one per service, because each service has its own queue bound to the fanout exchange:

```
order   : [FANOUT  order-service] "Sale starts at 9am" (from order-service)
catalog : [FANOUT  catalog-service] "Sale starts at 9am" (from order-service)
```

The publisher passed no routing key. Fanout ignores it.

---

## 10. Failure scenarios

Each scenario: what you do, what you should see, and why.

### F1: catalog is down when an order is placed

1. Stop catalog (Ctrl+C in terminal 1).
2. Place an order. **Expected:** `202`, status `PENDING`.
3. Wait 10 seconds and `GET` the order. **Expected:** still `PENDING`. In the management UI, `catalog.order-placed` shows **1 message ready, 0 consumers**.
4. Start catalog again. **Expected:** it logs `>>> received order ...`, and the order becomes `CONFIRMED`.

**Why:** the queue is **durable**, so the broker keeps the message until a consumer returns. Nobody lost anything. This is the main benefit of messaging over REST (where this was a 503).

### F2: RabbitMQ is down

1. `docker stop shoplite-rabbitmq`
2. Place an order. **Expected:** **503**, body `"message broker is unavailable"`. The order is saved as `REJECTED` with the reason `message broker was unavailable`.
3. `POST /announcements`. **Expected:** the same 503.
4. `GET /actuator/health` on order-service. **Expected:** **503** (the health check includes the broker).
5. `docker start shoplite-rabbitmq` and wait about 20 seconds. **Expected:** the services reconnect on their own, and a new order is accepted and becomes `CONFIRMED`. No restart needed.

**Why:** if the message cannot even be handed to the broker, the order cannot be processed, and the caller must know. Once the broker is back, the listeners reconnect automatically.

### F3: order-service is down while catalog answers

1. Stop order-service.
2. Something produces a result in the meantime (here we publish an `order.placed` by hand; see section 11 for how). **Expected:** `order.order-result` shows **1 message, 0 consumers**.
3. Start order-service. **Expected:** it reads the waiting result. If the order does not exist it logs `Answer for unknown order 900 ignored`.

**Why:** results wait in a queue just like requests. Unknown order ids are ignored on purpose, so a stray message cannot crash the consumer.

### F4: the same message arrives twice (idempotency)

Brokers deliver **at least once**, so duplicates happen (for example, a consumer crashes after working but before it acknowledges).

Publish `order.placed` for an order that was **already** processed (use a real id such as 1), from the management UI (**Exchanges**, `shoplite.events`, **Publish message**, routing key `order.placed`):

```json
{"orderId":1,"items":[{"productId":1,"quantity":1}]}
```

**Expected** (catalog log):
```
>>> received order 1 with 1 line(s)
StockService : Order 1 was already processed; sending the same answer again
<<< answered order 1: accepted
```
The keyboard stock does **not** go down again.

**Why:** catalog records every processed order in `processed_orders`, saved in the same transaction as the stock change. A repeat finds its own record and replies with the stored answer. Order-service also ignores a result for an order that is no longer `PENDING`.

### F5: a broken message that fails every time (poison message)

Publish this to `shoplite.events` with routing key `order.placed`:

```json
{"orderId":null,"items":null}
```

**Expected:**
- Catalog throws a `NullPointerException` and **retries** (3 attempts, 1 s then 2 s apart).
- Then it logs `Retries exhausted for message ...` and the message moves to **`catalog.order-placed.dlq`** (management UI: 1 message).
- Other messages keep flowing; one bad message does not block the queue.

**Why:** without retries and a dead-letter queue, a bad message would be redelivered forever and block everything behind it. The `.dlq` is where a person inspects it later.

### F6: a message that is not valid JSON

Publish the text `this is not json` with routing key `order.placed`.

**Expected:** it ends up in `catalog.order-placed.dlq`, and the catalog log shows a conversion error.

**Why:** a message that cannot even be read can never succeed. Spring treats a conversion failure as fatal and dead-letters it instead of redelivering it forever.

### F7: a product runs out of stock

Covered in section 8: the order is `REJECTED` with `Not enough stock for MN-001 (wanted 1, have 0)`. With several lines, the order is **all or nothing**: if one line fails, no stock is taken for any line.

### Summary

| # | Situation | Caller sees | What happens |
|---|---|---|---|
| F1 | Catalog down | 202, then `PENDING` | Message waits, order completes when catalog returns |
| F2 | RabbitMQ down | **503** | Order saved as `REJECTED`; services reconnect by themselves |
| F3 | Order service down | n/a | Result waits in `order.order-result` |
| F4 | Duplicate message | nothing | Same answer again, stock taken once |
| F5 | Poison message | nothing | 3 attempts, then `.dlq` |
| F6 | Invalid JSON | nothing | Dead-lettered to `.dlq` |
| F7 | Not enough stock | 202, then `REJECTED` | Reason stored on the order |

---

## 11. Publishing a message by hand

Useful for F3 to F6. The management UI: **Exchanges**, click `shoplite.events`, **Publish message**, set the routing key and payload.

Or with curl:

```bash
curl -s -u guest:guest -X POST localhost:15672/api/exchanges/%2F/shoplite.events/publish \
  -H 'Content-Type: application/json' \
  -d '{"properties":{"content_type":"application/json"},"routing_key":"order.placed","payload":"{\"orderId\":900,\"items\":[{\"productId\":2,\"quantity\":1}]}","payload_encoding":"string"}'
```
Expected: `{"routed":true}`.

To look inside a dead-letter queue: management UI, **Queues**, `catalog.order-placed.dlq`, **Get messages**.

---

## 12. Stop and reset

Stop the services with Ctrl+C. Stop the broker (keeps its data):

```bash
docker compose stop
```

Remove the broker **and its stored messages**:

```bash
docker compose down -v
```

Stock changes persist in MySQL. To start from fresh seed data, drop the databases and run `db/init-mysql.sql` again:

```bash
mysql -u root -p -e "DROP DATABASE mq_catalog; DROP DATABASE mq_order;"
```
```bash
mysql -u root -p < db/init-mysql.sql
```

---

## 13. Troubleshooting

| Symptom | Cause and fix |
|---|---|
| `Cannot connect to the Docker daemon` | Docker Desktop is not running. Start it. |
| `Connection refused` to `localhost:5672` | The broker is not up. `docker compose up -d`, then wait for `healthy`. |
| `Access denied for user 'mq_catalog_app'` | The databases are not created. Run `db/init-mysql.sql` (step 5.2). |
| The order stays `PENDING` | Catalog is down or its queue has no consumer. Check the management UI, Queues tab. |
| Health check returns 503 | The broker is down; the health check includes it. |
| `not in the trusted packages` in a listener | A listener asked for the raw `Message`. Use a typed parameter such as a `Map`, as `order.audit` does. |
| Port 5672 or 15672 already in use | A local RabbitMQ is running. Stop it, or change the ports in `docker-compose.yml`. |
| Logs seem mixed or stale | If you restart a service with `> file.log`, the old process may still be writing. Use a new file name. |

---

## 14. Known gaps (on purpose, for later lessons)

- **Outbox pattern.** The order is saved to MySQL and *then* published. If the app dies between the two, the order stays `PENDING` forever. The outbox pattern fixes this by saving the message in the same transaction.
- **Compensation / saga.** If a later step fails after stock was taken, nothing gives the stock back. That needs a saga with compensating actions.
- **Security.** The broker uses the default `guest` account and the passwords are placeholders. Local learning only.

---

## 15. Quiz

1. Why does `POST /orders` return **202** and not 201?
2. Catalog is down for an hour. What happens to orders placed meanwhile? Why does the REST version behave differently?
3. What is the difference between a topic and a direct exchange? Which queues receive `order.result`, and why does `order.audit` get it too?
4. Why does a fanout exchange need no routing key? Name two queues in this project that are bound to one.
5. What is the table `processed_orders` for, and why must it be saved in the same transaction as the stock change?
6. A message throws an exception every time. What happens to it, and why is that better than retrying forever?
7. Why is an invalid JSON message dead-lettered instead of redelivered?
8. Name one thing that can still go wrong between saving an order and publishing its message (hint: section 14).
