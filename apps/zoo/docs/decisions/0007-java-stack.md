# 0007 - Java 25, Spring Boot 4.2 WAR on an external Tomcat 11

**Status:** Accepted

## Context
The web app is a Java monolith deployed to a Tomcat tier. It needs REST (CRUDS), JPA against MySQL,
schema migrations, a Kafka producer and consumer, a Redis client, Prometheus metrics and JSON logs.

## Decision
- **Spring Boot 4.2.0**, packaged as a **WAR** (`ZooApplication extends SpringBootServletInitializer`)
  and deployed as `/opt/tomcat/webapps/zoo.war`, so the context path is `/zoo`. Tomcat is a `provided`
  dependency because the VMs supply it.
- **Tomcat 11.0** on the VMs, which matches Spring Boot 4's Jakarta EE 11 / Servlet 6.1 baseline.
- **Java 25 LTS** on the VMs (EL9 package) and on the Mac (the build JDK).
- Starters: `webmvc`, `data-jpa`, `flyway` (with `flyway-mysql`), `kafka`, `data-redis`, `cache`,
  `actuator`, `validation`, plus `micrometer-registry-prometheus`.
- Flyway owns the schema (`V1__schema.sql`, `V2__seed_sites_and_animals.sql`), and Hibernate only
  validates it. The SQL is written to run unchanged on MySQL 8.4 and on H2 in MySQL mode.
- **Local profile** (`-Dspring-boot.run.profiles=local`): H2 in memory, events applied synchronously
  (`zoo.events.mode=direct`), no Redis. Tests run with this profile, so `mvn verify` needs no VMs.
- Logs use Spring Boot's built-in ECS structured format, written to `/opt/tomcat/logs/zoo.json` for Filebeat.
- Environment-specific settings (hosts, passwords) are not built into the WAR. Ansible renders
  `/opt/zoo/config/application.properties`, and `setenv.sh` loads it with
  `-Dspring.config.additional-location`.

## Alternatives considered
- **Plain Jakarta EE (JAX-RS + JPA) on Tomcat.** Tomcat isn't a full Jakarta EE server, so we would
  assemble Jersey, a CDI implementation, Hibernate, a Kafka client and metrics by hand. That is more code
  and less like what most Java shops run.
- **An executable JAR with embedded Tomcat.** That doesn't match a separate Tomcat tier, and the
  Tomcat-tier operations (server.xml, setenv.sh, access logs, drain/redeploy) are part of what the agents
  should see.
- **Spring Boot 3.5.** Familiar, but its open-source support has ended. 4.x is current.

## Consequences
- The WAR is about 95 MB, mostly Hibernate, the Kafka client (with zstd native libraries) and Lettuce.
  Deploys copy it once per server.
- The app requires `spring.data.redis.repositories.enabled=false` (no Redis repositories) and
  `spring.jpa.open-in-view=false`.
