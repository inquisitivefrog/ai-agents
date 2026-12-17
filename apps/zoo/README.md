# Zoo lab

A small but realistic deployed web app that the SRE/SE agent examples in this repository observe,
troubleshoot and operate. It runs entirely on an Apple Silicon Mac: 11 CentOS Stream 9 VMs (Lima +
Apple Virtualization.framework), created by **Terraform**, configured by **Ansible**, serving a **Java**
monolith on **Tomcat**, loaded by **JMeter**.

![Zoo map](docs/images/zoo-map-big-cats.svg)

**The app** tracks visitation for a local zoo: **70 exhibits in 8 animal-type areas** (Big Cats, Primates,
Herds, Ungulates, Raptors, Polar, Open Sea, Rodents). Visitors buy tickets and pick a favorite animal type,
and get the generated map with that area highlighted. They then walk the trail: entering an area shows its
group image, and at each exhibit a station senses their ticket and shows the animal's picture.
Zookeepers feed animals, vaccinate them, collect waste samples, and buy and sell animals. Every one of these
operations increments a **create / read / update / delete / search** counter for its exhibit. Counts roll up
per animal type, together with favorite picks, so the zoo can see which types to add more of
(`/api/stats/types`).

## Quick start

```bash
cd apps/zoo
make prereqs   # brew install lima ansible (if missing)
make check     # RAM / disk / tools preflight
make up        # VMs → WAR → configure everything → print URLs
make load      # one zoo day (400-600 tickets) compressed into 10 minutes, through HAProxy
```

| | |
|---|---|
| App | `http://<lb>/zoo/` (a small UI) and `/zoo/api/...` ([API](docs/api.md)) |
| Grafana | `http://<grafana>:3000`, dashboard **Zoo / Zoo overview** (anonymous viewer) |
| Prometheus | `http://<prometheus>:9090` (alerts at `/alerts`) |
| Kibana | `http://<kibana>:5601`, data view **Zoo lab logs** |
| HAProxy stats | `http://<lb>:8404/stats` |

`make urls` prints the IPs. After `make host-dns`, the `*.zoo.lab` names work on the Mac as well.

There's no VM? Run just the app: `cd app && mvn spring-boot:run -Dspring-boot.run.profiles=local`, then open
<http://localhost:8080/zoo/>.

## Layout

| Path | Contents |
|---|---|
| [`app/`](app) | Spring Boot 4.2 WAR: REST API, JPA/Flyway, Kafka event pipeline, Valkey cache/leaderboard, SVG map renderer, tests |
| [`catalog/`](catalog) | `exhibits.csv`: the 70 exhibits (type, species, image, starting animal, kid appeal). It feeds the DB seed and JMeter |
| [`images/`](images) | Generated artwork: `group/zoo_<type>.jpeg` and `individual/<type>/zoo_<species>.jpeg` |
| [`json/`](json) | The image-generation prompts for the artwork (group and individual) |
| [`scripts/`](scripts) | `gen-seed.py` (`make seed`), `preflight.sh` |
| [`infra/terraform/`](infra/terraform) | VM definitions; drives `limactl`; generates the Ansible inventory |
| [`ansible/`](ansible) | `site.yml` (everything), `deploy-app.yml` (rolling deploy), one role per component |
| [`loadtest/`](loadtest) | JMeter plan |
| [`docs/`](docs) | [Architecture](docs/architecture.md), [API](docs/api.md), [Operations](docs/operations.md), [Decision records](docs/decisions/README.md) |

## Requirements
macOS on Apple Silicon, 24 GB RAM (16 GB with `TF_VARS=compact.tfvars`), and **at least ~30 GB free disk
(40+ recommended)**. Tools: Homebrew, Terraform, Lima, Ansible, JDK 25, Maven, JMeter.
