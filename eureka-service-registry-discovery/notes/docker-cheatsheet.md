# Docker cheat sheet (Phase 1)

## Concepts
- **Image** = read-only template (app + runtime + libs), built in layers. **Container** = running instance of an image.
- **Dockerfile** = recipe for an image. **Registry** (Docker Hub) = where images are stored.
- **Volume** = storage that outlives a container. **Network** = private virtual LAN; containers reach each other by service name.
- **Compose** = one YAML (`compose.yaml`) describing several containers together.

## Everyday commands
| Goal | Command |
|------|---------|
| Build image | `docker build -t name .` |
| Run container | `docker run -d -p 8091:8091 --name x image` |
| List running / all | `docker ps` / `docker ps -a` |
| Logs (follow) | `docker logs -f x` |
| Shell inside | `docker exec -it x bash` |
| Stop / start / remove | `docker stop x` / `docker start x` / `docker rm x` |
| Images | `docker images` · `docker rmi image` |
| Pull image | `docker pull postgres:17` |
| Volumes / networks | `docker volume ls` · `docker network ls` |
| Resource usage | `docker stats` |
| Clean unused | `docker system prune` (careful) |

## Compose (run from `shoplite/`)
| Goal | Command |
|------|---------|
| Build + start all, background | `docker compose up --build -d` |
| Status | `docker compose ps` |
| Logs of one service | `docker compose logs -f order` |
| Restart one service | `docker compose restart catalog` |
| Rebuild one service | `docker compose up -d --build order` |
| Run command in service | `docker compose exec order-db psql -U order -d orders` |
| Stop + remove containers (keep data) | `docker compose down` |
| …and wipe data volumes | `docker compose down -v` |
| Validate file | `docker compose config -q` |

## ShopLite map
catalog :8091 → catalog-db (host 5433) · order :8092 → order-db (host 5434) · all on network `shoplite_default`.
Today catalog and order do NOT call each other. Phase 2 adds order → catalog HTTP calls.
