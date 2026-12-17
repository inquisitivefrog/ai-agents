# 0011 - Observability: Prometheus + Grafana for metrics, Filebeat → Elasticsearch → Kibana for logs

**Status:** Accepted

## Metrics
- **Prometheus 3** scrapes every 15 s. Targets are generated from the inventory (jobs `node`, `zoo-app`,
  `haproxy`, `mysql`, `redis`, `kafka`, `grafana`). Every target carries a `host` label. Retention is
  7 days or 2 GB.
- The exporters run on the VM they observe: node_exporter (all VMs, including systemd unit states),
  HAProxy's built-in exporter on `:8404/metrics` (the template checks the binary was built with it),
  mysqld_exporter, redis_exporter, and the Prometheus JMX exporter as a Java agent inside Kafka.
- App metrics come from Micrometer: HTTP server histograms with SLO buckets, JVM, Hikari, Kafka client
  (including consumer lag), and the business counters `zoo_site_operations_total{site,op}`,
  `zoo_tickets_sold_total{type}`, `zoo_visits_rejected_total{reason}` and
  `zoo_events_publish_failures_total`.
- **Alert rules** ([`zoo-alerts.yml.j2`](../../ansible/roles/prometheus/templates/zoo-alerts.yml.j2)):
  availability (target down, backend servers missing, 5xx > 5 %, p95 > 500 ms), the event pipeline
  (publish failures, consumer lag, ticket-rejection spike), and hosts (disk, memory, failed systemd units).
- **Grafana** is provisioned from files: Prometheus and Elasticsearch datasources, plus the
  **Zoo overview** dashboard (business KPIs, popularity, web tier, pipeline and data tier, hosts, error
  logs). Anonymous users get Viewer access so agents and humans can read without logging in. The admin
  password comes from group_vars.
- **Alertmanager is not included yet.** Alerts are visible in Prometheus (`/alerts`, the `ALERTS` series)
  and in Grafana. The agent examples poll them. Notification routing can come later.

## Logs
- **Filebeat 9** runs on every VM and ships:
  - the systemd journal, which covers sshd, HAProxy, BIND, Redis, the exporters and kernel messages;
  - the app's ECS JSON (`zoo.json`), Tomcat access and catalina logs, the MySQL error and slow-query
    logs, Kafka server logs, and Elasticsearch's own logs.
  Every event is tagged with `zoo_host`, `zoo_groups` and `log_source`.
- **Elasticsearch 9** runs as a single node with security turned off:
  `xpack.security.enabled: false`. The TLS keystore entries that the RPM auto-configured are removed.
  This is acceptable only because the network is private to the Mac. In anything shared, turn security
  back on and give Filebeat and Kibana credentials. The disk watermark is disabled because the disks are
  small and logs are disposable. The ILM policy `filebeat` rolls indices daily and deletes them after
  3 days.
- **Kibana 9** gets the data view **Zoo lab logs** (`filebeat-*`) and makes it the default through its API.

## Alternatives considered
- **Loki or OpenSearch instead of Elasticsearch.** Kibana was requested, and Kibana requires
  Elasticsearch.
- **Logstash.** Not needed. Filebeat parses ndjson and multiline logs itself, and Logstash would need
  another 1 GB of JVM heap.

## Consequences
- About 3.5-4 GiB of the lab's RAM goes to Elasticsearch and Kibana.
- In Filebeat 9, the data stream lifecycle can take precedence over ILM. Check
  `GET _data_stream/filebeat-*` on the first real bring-up, and switch to a data stream lifecycle with
  `data_retention: 3d` if the ILM policy turns out not to be attached.
