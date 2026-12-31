# 0005 - Ansible: one role per component, controller-side download cache

**Status:** Accepted

## Decision
- [`site.yml`](../../ansible/site.yml) runs the plays in dependency order:
  `common` → `bind` → `resolver` + `node_exporter` → MySQL, Redis, Kafka → Elasticsearch → Kibana →
  Filebeat (all) → Tomcat → HAProxy → **app deploy** → Prometheus → Grafana.
  DNS comes first because every later config uses `*.zoo.lab` names. HAProxy comes before the deploy
  because the rolling deploy drains servers through HAProxy's admin socket.
- [`deploy-app.yml`](../../ansible/deploy-app.yml) is also run on its own (`make deploy`). It uses
  `serial: 1` and `max_fail_percentage: 0`, so a bad build stops after the first Tomcat.
- One role per component. Single-binary Prometheus-ecosystem services (node, mysqld and redis exporters,
  and Prometheus itself) share the generic **`binary_service`** role: download, unpack, install to
  `/usr/local/bin`, write a systemd unit with hardening options, open the firewall port, and restart only
  when something changed.
- Each tarball and jar is **downloaded once to the Mac** (`ansible/.cache/downloads`) and pushed to the
  VMs. Re-runs are fast, and the VMs only need the internet for RPM repositories.
- Lab-wide settings (versions, ports, sizing, credentials) live in `group_vars/all/main.yml`. Roles read
  them directly instead of defining role-prefixed copies. `.ansible-lint` skips the matching style rules;
  everything else passes ansible-lint's `production` profile.
- Collections: `ansible.posix`, `community.general` and `ansible.mysql`, installed into
  `ansible/.collections` by `make configure`.

## Alternatives considered
- **Galaxy roles** (for example `geerlingguy.*`, `prometheus.prometheus`). They are mature, but they hide
  the very details the agents need to explain: where configs live, how a unit is started, why something
  is labeled for SELinux. Small local roles are easier to read and to break on purpose.
- **Packages for everything.** Kafka, Tomcat and Prometheus aren't packaged in EL9 at the versions we want.

## Consequences
- Running `make configure` again is safe, and changes nothing if nothing changed (except
  readiness/status probes).
- Templates and roles are the single source of truth for every config file. Changes made by hand on a VM
  are overwritten on the next run, which is useful for "configuration drift" scenarios.
