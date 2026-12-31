# 0001 - One small VM per component

**Status:** Accepted. Its Redis parts are superseded by [0014](0014-valkey-instead-of-redis.md) (Valkey).

## Context
The lab exists so that AI agents for SREs and SEs have a real system to observe, diagnose and change.
The requested components are DNS, HAProxy, Tomcat, MySQL, Redis, Kafka, Prometheus, Grafana and Kibana,
each on its own VM, plus JMeter for load. Kibana is a UI over Elasticsearch, so Elasticsearch has to be
part of the lab too. Everything must fit on one MacBook Air M4 with 24 GB RAM. When this was decided it
had about 30 GB of free disk.

## Decision
- One VM per component, 11 VMs: `dns1`, `lb1`, `redis1`, `web1`, `web2`, `kafka1`, `mysql1`,
  `prometheus1`, `grafana1`, `elasticsearch1`, `kibana1`.
- **Two Tomcat VMs.** A load balancer with one backend can't show draining, rolling deploys or
  "one instance is sick" scenarios. Add or remove `webN` entries in `var.vms` to scale the tier.
- Hosts are numbered and services are reached by DNS CNAMEs (`mysql.zoo.lab` → `mysql1`). See ADR 0008.
- Sizing: about 13 GiB of guest RAM in total. Disks are sparse: 8-14 GiB each, about 20-25 GB actually used.
- `infra/terraform/compact.tfvars` co-locates groups on 8 VMs: `data1` = MySQL + Kafka,
  `monitoring1` = Prometheus + Grafana, `logging1` = Elasticsearch + Kibana. It is for Macs with
  16 GB RAM or little free disk. All Ansible roles work in either layout, because a VM may carry several
  groups.

## Alternatives considered
- **Containers (Docker Compose / k3s).** Lighter, but the request is for VMs. VMs also give agents
  realistic surfaces: sshd, systemd units, firewalld, SELinux, per-host disks and kernels, and failure
  domains that are whole machines.
- **One VM per tier (web / data / ops).** Uses less memory, but one failure takes out unrelated services,
  and that blurs the diagnoses the agents are supposed to practise.

## Consequences
- The default layout needs about 13 GiB of RAM. JMeter and macOS share the other ~11 GB, so keep JMeter
  thread counts moderate.
- **Disk is the tightest resource on this machine.** `make check` warns below 40 GB free. Retention is
  capped on every VM: Elasticsearch keeps 3 days, Prometheus 7 days or 2 GB, journald 150 MB.
- Eleven VMs take a few minutes to create. Terraform runs 4 at a time.
