# 0004 - CentOS Stream 9 aarch64 GenericCloud, hardened and minimal

**Status:** Accepted. Its Redis parts are superseded by [0014](0014-valkey-instead-of-redis.md) (Valkey).

## Context
The request was stripped-down CentOS with access protected by sshd. CentOS Linux reached end of life
in 2024, so the current CentOS options are Stream 9 and Stream 10.

## Decision
- Use **CentOS Stream 9**, image `CentOS-Stream-GenericCloud-9-latest.aarch64.qcow2` from
  `cloud.centos.org`, verified against the published SHA-256.
- Keep it minimal. The GenericCloud image has no GUI and only a small package set, and we add only what
  each role needs, plus a few diagnostic tools for humans and agents: `bind-utils`, `lsof`, `jq` and
  `sysstat`.
- Harden it: SELinux stays **enforcing**, firewalld is on and each role opens only its own ports, sshd is
  key-only (ADR 0008), and journald is persistent but capped.
- Services from upstream tarballs (Kafka, Tomcat, Prometheus and the exporters) are made compatible with
  SELinux instead of turning SELinux off. Binaries are installed in `/usr/local/bin` (label `bin_t`).
  Java services start through `/usr/bin/bash <script>`. HAProxy gets the `haproxy_connect_any` boolean.

## Why Stream 9 and not Stream 10
Everything we need is a first-party package on EL9 aarch64, which we checked against the mirror:
MySQL 8.4 and Redis 7.2 (as AppStream modules), HAProxy 2.8, BIND 9.16 and OpenJDK 25. On EL10, Redis is
replaced by Valkey, which would change a requested component. Elastic and Grafana also publish EL9
packages for aarch64.

## Consequences
- **CentOS Stream 9 reaches end of builds around mid-2027.** Moving to Stream 10 means changing the image
  URL in the `Makefile`, switching the `redis` role to Valkey (or Redis built from source), and dropping
  the `dnf module enable` steps. All other roles are distribution-neutral.
- cloud-init would reset the hostname on every boot, so `common` sets `preserve_hostname: true`.
