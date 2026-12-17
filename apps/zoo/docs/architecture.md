# Architecture

## Topology

Eleven small CentOS Stream 9 VMs run on the Mac (Apple Virtualization.framework through Lima). Each one
does one job. They share one private network (Apple vmnet NAT, `192.168.64.0/24` by default), which the Mac
can also reach. The `dns1` VM serves the zone `zoo.lab`.

```mermaid
flowchart LR
  subgraph mac["MacBook (host)"]
    jm["JMeter<br/>loadtest/zoo-load.jmx"]
    browser["Browser / agents"]
  end
  subgraph lab["vzNAT network - zoo.lab"]
    dns["dns1<br/>BIND :53"]
    lb["lb1<br/>HAProxy :80, :8404"]
    w1["web1<br/>Tomcat :8080<br/>zoo.war"]
    w2["web2<br/>Tomcat :8080<br/>zoo.war"]
    my["mysql1<br/>MySQL 8.4 :3306"]
    rd["valkey1<br/>Valkey 8.1 :6379"]
    kf["kafka1<br/>Kafka 4.4 KRaft :9092"]
    pr["prometheus1<br/>:9090"]
    gf["grafana1<br/>:3000"]
    es["elasticsearch1<br/>:9200"]
    kb["kibana1<br/>:5601"]
  end
  jm -->|HTTP| lb
  browser --> lb & gf & kb & pr
  lb --> w1 & w2
  w1 & w2 -->|JPA| my
  w1 & w2 -->|cache, leaderboard| rd
  w1 & w2 -->|produce + consume<br/>zoo.site-events| kf
  pr -->|scrape| lb & w1 & w2 & my & rd & kf
  gf --> pr & es
  kb --> es
  w1 & w2 & my & kf & lb -.->|Filebeat| es
```

Every VM also runs `node_exporter` (:9100), so Prometheus scrapes it, and Filebeat, which ships the
systemd journal and the service log files to Elasticsearch. Those links aren't drawn.

## VMs (default layout)

| VM | Ansible group / service name | vCPU | RAM | Disk | Listens on |
|---|---|---|---|---|---|
| dns1 | `dns` | 1 | 512 MiB | 10 GiB | 53/udp+tcp (BIND) |
| lb1 | `lb` (also `www`, `zoo`) | 1 | 512 MiB | 10 GiB | 80 (HAProxy), 8404 (stats + `/metrics`) |
| valkey1 | `valkey` | 1 | 768 MiB | 10 GiB | 6379, 9121 (exporter) |
| web1, web2 | `tomcat` | 2 | 1536 MiB | 10 GiB | 8080 (`/zoo`) |
| kafka1 | `kafka` | 2 | 1536 MiB | 10 GiB | 9092 (broker), 9093 (controller), 7071 (JMX exporter) |
| mysql1 | `mysql` | 2 | 1536 MiB | 10 GiB | 3306, 9104 (exporter) |
| prometheus1 | `prometheus` | 1 | 1 GiB | 10 GiB | 9090 |
| grafana1 | `grafana` | 1 | 768 MiB | 10 GiB | 3000 |
| elasticsearch1 | `elasticsearch` (also `es`) | 2 | 2560 MiB | 14 GiB | 9200 |
| kibana1 | `kibana` | 1 | 1536 MiB | 10 GiB | 5601 |
| **all** | | | **~13 GiB** | | 22 (sshd), 9100 (node_exporter) |

Hosts are numbered (`mysql1`). Services are addressed by CNAME (`mysql.zoo.lab` → `mysql1`), so configs
don't change when a service moves to another VM. [`compact.tfvars`](../infra/terraform/compact.tfvars)
fits the lab on 8 VMs by co-locating groups ([ADR 0001](decisions/0001-topology-one-vm-per-component.md)).

## How the pieces are built

| Layer | Tool | Where |
|---|---|---|
| VMs | Terraform → `limactl` (Lima, `vmType: vz`) | [`infra/terraform`](../infra/terraform) |
| OS + services | Ansible roles | [`ansible/`](../ansible) |
| Application | Maven, Spring Boot 4.2 WAR | [`app/`](../app) |
| Load | JMeter 5.6 on the Mac | [`loadtest/`](../loadtest) |

Terraform renders one Lima config per VM, creates and starts the VMs, reads back each VM's vzNAT IP, and
writes `ansible/inventory/hosts.yml`. Ansible does everything else.

## Application flows

The app is a monolith with Spring MVC, JPA, Kafka and a Valkey client (Spring Data Redis) inside one WAR. Each counted operation has a
per-site counter ([ADR 0009](decisions/0009-application-design.md)).

```mermaid
sequenceDiagram
  autonumber
  participant V as Visitor / station
  participant H as HAProxy
  participant T as Tomcat (zoo.war)
  participant M as MySQL
  participant R as Valkey
  participant K as Kafka
  V->>H: GET /zoo/api/sites/penguin/visit?ticket=...
  H->>T: round robin
  T->>M: ticket valid today?
  T->>R: ZINCRBY zoo:popularity:visits penguin (+ zoo:popularity:types POLAR)
  T-)K: SiteEvent{site, READ, ticket} (key = site)
  T-->>V: 200 image/jpeg (animal photo)
  K-)T: batch of SiteEvents (consumer group zoo-counters)
  T->>M: UPDATE site_counter ... read_count + n; INSERT visit rows
```

- **Request path.** Each request validates against MySQL and writes its own entity change there
  (ticket, animal, care event). Then it publishes a `SiteEvent` and increments a Prometheus counter.
- **Event path.** Both Tomcats consume `zoo.site-events` (3 partitions, keyed by site) as one consumer
  group. They fold each batch into `site_counter` with one `UPDATE` per site, and insert `visit` rows.
- **Degradation.** If Valkey is down, there is no cache, and popularity is computed from MySQL. If Kafka is
  down, publishing is skipped with a logged error and counted in `zoo_events_publish_failures_total`, so
  the durable counters lag. If MySQL is down, readiness fails, HAProxy takes the server out, and requests
  return 503.

## Observability

| Signal | Source | Destination |
|---|---|---|
| App metrics: `http_server_requests_*`, `zoo_site_operations_total{site,op}`, `zoo_tickets_sold_total`, `zoo_events_publish_failures_total`, JVM, Hikari, Kafka client | Micrometer `/zoo/actuator/prometheus` | Prometheus job `zoo-app` |
| Host metrics | node_exporter (with systemd unit states) | job `node` |
| HAProxy, MySQL, Valkey, Kafka broker | built-in promex, mysqld_exporter, redis_exporter (Valkey-compatible, `redis_*` metrics), JMX exporter | jobs `haproxy`, `mysql`, `valkey`, `kafka` |
| Alerts | [`zoo-alerts.yml`](../ansible/roles/prometheus/templates/zoo-alerts.yml.j2) | Prometheus `/alerts`, Grafana |
| App logs (ECS JSON), Tomcat access/catalina, MySQL error + slow log, Kafka, journald | Filebeat on every VM | Elasticsearch `filebeat-*`, Kibana data view **Zoo lab logs** |
| Dashboard | [`zoo-overview.json`](../ansible/roles/grafana/files/dashboards/zoo-overview.json) | Grafana folder **Zoo** |

## Zoo map

The map is SVG. The app renders it from the `attraction_site` table (one row per exhibit): 8 area panels
around the lake, one per animal type, each listing its exhibits by trail number. A smooth closed trail
starts and ends at the Main Entrance and passes each area's gate. `GET /zoo/api/map?favorite=BIG_CATS`
highlights that area ([ADR 0015](decisions/0015-exhibits-and-animal-types.md)) ([ADR 0010](decisions/0010-zoo-map-generation.md)).

![Map with big cats highlighted](images/zoo-map-big-cats.svg)
