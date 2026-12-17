# 0006 - Pinned component versions

**Status:** Accepted. Its Redis parts are superseded by [0014](0014-valkey-instead-of-redis.md) (Valkey).

Every version is pinned, so rebuilding the lab gives the same system. These were the latest stable
releases available for aarch64 on 2026-12-16. All tarball URLs were checked to resolve. Change versions
in `ansible/group_vars/all/main.yml` and `app/pom.xml`.

| Component | Version | Source |
|---|---|---|
| Guest OS | CentOS Stream 9 (latest GenericCloud aarch64) | cloud.centos.org |
| Hypervisor | Lima 2.x, `vz` | Homebrew |
| Java (VMs) | OpenJDK 25 (`java-25-openjdk-headless`) | EL9 AppStream |
| Tomcat | 11.0.30 | archive.apache.org |
| Spring Boot | 4.2.0 (Spring Framework 7, Hibernate 7.4, Jakarta EE 11) | Maven Central |
| Kafka | 4.4.0, Scala 2.13, KRaft | archive.apache.org |
| MySQL | 8.4 LTS (`mysql:8.4` module) | EL9 AppStream |
| Redis | 7.2 (`redis:7` module) | EL9 AppStream |
| HAProxy | 2.8 | EL9 AppStream |
| BIND | 9.16 | EL9 AppStream |
| Prometheus | 3.17.0 | GitHub releases |
| node_exporter | 1.13.1 | GitHub releases |
| mysqld_exporter | 0.21.0 | GitHub releases |
| redis_exporter | 1.100.0 | GitHub releases |
| JMX exporter (Kafka) | 1.0.1 | Maven Central |
| Grafana | latest OSS from rpm.grafana.com (13.x when written) | Grafana RPM repo |
| Elasticsearch / Kibana / Filebeat | 9.x (9.6 when written) | Elastic RPM repo |
| JMeter | 5.6.3 | Homebrew (on the Mac) |

Grafana and Elastic come from their vendor repositories and track the repo's latest release. To freeze
them as well, pin the package version in their roles (for example `name: grafana-13.4.0`).
