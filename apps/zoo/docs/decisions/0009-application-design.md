# 0009 - Zoo domain model, CRUDS counting, event pipeline

**Status:** Accepted. Its Redis parts are superseded by [0014](0014-valkey-instead-of-redis.md) (Valkey). Its catalog (12 sites, 7 types) is superseded by [0015](0015-exhibits-and-animal-types.md) (70 exhibits, 8 types).

## Context
The app has CRUDS REST services for a local zoo. It measures visitation by purchased ticket and
attraction popularity through ticket-sensing stations along the trails. Each operation increases a
counter for the attraction site it affects:

| Counter | Trigger |
|---|---|
| read | A visitor's ticket is sensed at an attraction; the app returns an image of the animal |
| update | Zookeepers feed an animal, give shots or collect waste samples |
| delete | Zookeepers sell an animal |
| create | Zookeepers buy a new animal |
| search | A visitor picks a favorite animal type; the map comes back with the related sites highlighted |

## Decisions

### Domain model
- **AttractionSite**: a fixed place on the map with a station (`code`, `name`, `animalType`, map x/y,
  `trailOrder`). There are 12 seeded sites. Sites themselves are never created or deleted.
- **Animal**: lives at a site and has an `imageName` that matches a file in `assets/animals/`. *Selling*
  marks it inactive with `soldAt`, a soft delete, so care history and reporting keep their references.
- **Ticket**: UUID, type (ADULT 29.95, CHILD 19.95, SENIOR 24.95), `validOn` set to the purchase day in
  `zoo.timezone`, and an optional `favoriteType`.
- **Visit**: one row per (ticket, site, time) scan. This is the visitation-by-ticket data.
- **CareEvent**: FEEDING, VACCINATION or WASTE_SAMPLE, with keeper and notes.
- **SiteCounter**: one row per site with `create/read/update/delete/search_count`. The `_count` suffix
  avoids MySQL reserved words like `READS`.

### Counting semantics
- Counts are **per site**. An animal-level operation counts against the animal's site.
- A **search** counts once for *each* highlighted site. "Big cats" highlights Lion Ridge and Tiger Trail,
  so each gets `search+1`. The same applies to `GET /api/search`.
- A **read** counts only for station scans (`/visit`), not for plain lookups. A scan needs a ticket that
  is valid today; otherwise the response is `403` and nothing is counted. The scan returns the image of a
  random resident animal. An empty habitat returns a placeholder image and still counts.
- Buying an animal whose type doesn't match the site's type returns `409`.

### Event pipeline (Kafka)
- Each counted operation first commits its own MySQL change, then emits a `SiteEvent` to the topic
  `zoo.site-events` (3 partitions, keyed by site code, so events stay ordered per site). A change that
  rolls back is never counted.
- Every Tomcat runs a batch `@KafkaListener` in consumer group `zoo-counters`. For each batch it does one
  `UPDATE site_counter SET x = x + n` per site, in site-id order to avoid deadlocks, and inserts the
  `visit` rows.
- Delivery is **at-least-once**: a redelivered batch can count twice. That's acceptable for popularity
  analytics. Exactly-once would need an idempotency table keyed by `eventId`, which events already carry.
- The producer uses `max.block.ms=2000`, so a Kafka outage adds about 2 s to counted requests instead of
  blocking threads for the default 60 s. Failures are logged and counted, and the request still succeeds.
- Request-time Prometheus counters (`zoo_site_operations_total{site,op}`) are updated synchronously. The
  gap between them and MySQL's durable totals shows pipeline lag or loss, which is a useful diagnosis for
  the agents.

### Redis
- **Cache** (`spring.cache.type=redis`, TTL 10 min, prefix `zoo:cache:`) for the site list and the
  rendered map SVGs. It is evicted on any animal change.
- **Live leaderboard**: `ZINCRBY zoo:popularity:visits <site>` on every scan.
  `/api/stats/popularity` reads it, and falls back to MySQL totals if Redis fails.
- Every Redis error is caught (`CacheErrorHandler`, try/catch in the leaderboard). Redis is never
  required for a request to succeed.

### Health
`/actuator/health/readiness` includes only `readinessState` and `db`. HAProxy checks it. A Redis or
Kafka outage makes the app degrade instead of removing the whole Tomcat tier from rotation.

## Alternatives considered
- **Incrementing counters synchronously in MySQL in the request.** Simpler, but it creates hot-row
  contention on popular sites under load, and it would leave Kafka in the lab without a real job.
- **Redis as the counter store of record.** Fast, but Redis is configured as a disposable cache (LRU
  eviction, rare snapshots).

## Consequences
- `/api/stats/sites` lags requests by roughly one consumer poll, well under a second under normal load.
- Each Tomcat consumes some partitions. With one Tomcat stopped, the other takes over all 3 partitions
  after a rebalance.
