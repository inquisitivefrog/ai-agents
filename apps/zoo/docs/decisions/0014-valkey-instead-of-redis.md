# 0014 - Valkey instead of Redis

**Status:** Accepted (2026-12-16). Supersedes the Redis parts of [0001](0001-topology-one-vm-per-component.md),
[0004](0004-guest-os-centos-stream-9.md), [0006](0006-component-versions.md) and
[0009](0009-application-design.md).

## Context
The first version used Redis 7.2 from the EL9 AppStream `redis:7` module. Since Redis changed its license,
the Linux distributions have moved to **Valkey**, the BSD-licensed fork run by the Linux Foundation.
EL10 ships only Valkey, and CentOS Stream 9 AppStream now ships `valkey` 8.1 as an ordinary package (not a
module). We checked the mirror on 2026-12-16 and found `valkey-8.1.10-1.el9.aarch64`. The project owner
asked for the swap.

## Decision
- The cache and leaderboard tier runs **Valkey 8.1** from Stream 9 AppStream. There is no module stream
  to enable, and EPEL isn't needed.
- Names follow the component: VM `valkey1`, Ansible group and role `valkey`, DNS `valkey.zoo.lab`,
  Prometheus job `valkey`, variables `port_valkey`, `valkey_password`, `valkey_maxmemory`. Config is
  `/etc/valkey/valkey.conf`, the unit is `valkey.service`, data goes in `/var/lib/valkey`.
- **The app keeps Spring Data Redis with Lettuce** (`spring-boot-starter-data-redis`). Valkey speaks the
  same RESP protocol and supports every command the app uses (`GET`/`SET` for the cache, `ZINCRBY` and
  `ZREVRANGE ... WITHSCORES` for the leaderboard). The Spring connection properties therefore stay
  `spring.data.redis.*`, and the actuator health component is still called `redis`. The app's own switch is
  renamed `zoo.valkey.enabled`, and `/api/stats/popularity` reports `source: valkey`.
- **The exporter stays `oliver006/redis_exporter`**, which supports Valkey. Its metrics keep the
  `redis_*` prefix (for example `redis_memory_used_bytes`), so dashboards and alerts query `redis_*`
  under job `valkey`.

## Alternatives considered
- **Keep Redis 7.2 from the `redis:7` module.** It works on Stream 9, but has no path forward on EL10. It
  also teaches the agents a component the distributions are moving away from.
- **The Valkey-specific Java client (Valkey GLIDE) or a Spring Data Valkey module.** It would add a
  second, less mature client stack for no functional gain. Lettuce over RESP is the well-trodden path.
- **A Valkey-branded exporter.** None is as widely used or as stable as redis_exporter, which already
  handles Valkey.

## Consequences
- Moving to Stream 10 (ADR 0004) no longer changes this tier.
- The `redis_*` names that remain (Spring properties, the health component, exporter metrics) are
  intentional. Agents and docs should say "Valkey" for the server and treat `redis` in those names as
  the protocol and client name.
- Redis-specific SELinux types may not apply to the Valkey binary. If it isn't labeled, it runs as
  `unconfined_service_t`. Either way SELinux stays enforcing, and port 6379 is already `redis_port_t`.
