# microservice

Hands-on microservices learning with Spring Boot and Spring Cloud.

| Folder | Topic |
|--------|-------|
| [eureka-service-registry-discovery](eureka-service-registry-discovery/shoplite/README.md) | Eureka service registry and discovery (ShopLite: discovery-server, catalog, order) |
| [rest-communication](rest-communication/README.md) | REST calls between services with a hand-configured address (no Eureka) |
| [rabbitmq-messaging](rabbitmq-messaging/README.md) | The same services talking through RabbitMQ (in Docker): topic, direct and fanout exchanges, retries, dead letters |

## Lessons
Each lesson is a git tag: `git switch -c practice <tag>`

| Tag | Topic |
|-----|-------|
| `lesson-01-eureka` | Eureka server and clients |
| `lesson-02-loadbalanced` | Calling a service by name with load balancing |
| `lesson-03-lb-strategies` | How the load balancer chooses: round robin, random, weighted |
| `lesson-03-lb-strategies-v2` | Same as lesson 03, plus a two-copy POST walkthrough and failure scenarios (use this one) |
| `lesson-04-openfeign` | Calling catalog through an OpenFeign interface |

Roadmap: [ROADMAP.md](eureka-service-registry-discovery/ROADMAP.md)
