# Zoo REST API

Base URL through HAProxy: `http://<lb-ip>/zoo` (or `http://zoo.zoo.lab/zoo` after `make host-dns`).
Bodies are JSON. Errors are RFC 9457 `application/problem+json`.

## Exhibits, areas and counters

The zoo has **70 exhibits** in **8 areas**, one area per animal type ([ADR 0015](decisions/0015-exhibits-and-animal-types.md)).
An exhibit houses one species and has a ticket-sensing station on the trail. In the API an exhibit is a
**site** (`/api/sites/{code}`), and its code is the species name, such as `penguin`, `giraffe` or
`great-white-shark`. The full list, in trail order, is [`catalog/exhibits.csv`](../catalog/exhibits.csv)
or `GET /api/sites`.

| Animal type (area) | Exhibits |
|---|---|
| `BIG_CATS` | 6 |
| `PRIMATES` | 6 |
| `HERDS` | 7 |
| `UNGULATES` | 8 |
| `RAPTORS` | 10 |
| `POLAR` | 9 |
| `OPEN_SEA` | 13 |
| `RODENTS` | 11 |

Each exhibit keeps five counters, and each counter increments once per operation:

| Counter | Real-world event | Endpoint |
|---|---|---|
| **create** | Zookeepers buy a new animal for the exhibit | `POST /api/sites/{code}/animals` |
| **read** | A visitor's ticket is sensed at the exhibit's station; the animal's image is returned | `GET /api/sites/{code}/visit?ticket={id}` |
| **update** | Zookeepers feed an animal, give shots or collect a waste sample | `POST /api/sites/{code}/care` |
| **update** | Zookeepers edit an animal's record | `PUT /api/sites/{code}/animals/{animalId}` |
| **delete** | Zookeepers sell an animal | `DELETE /api/sites/{code}/animals/{animalId}` |
| **search** | A visitor picks a favorite animal type, and the exhibits in that area are highlighted on the map | `GET /api/map?favorite={type}` or `GET /api/search?type={type}` |

Picking a favorite type on the map is also recorded once per pick, as a **favorite selection** for that
type. The exhibit counters, summed per type, and the favorite selections together give
**animal-type popularity**: `GET /api/stats/types`.

Plain lookups (`GET /api/sites`, `GET /api/sites/{code}`) and image fetches are not counted. Only station
scans count as reads.

## Endpoints

### Tickets (visitation)
| Method | Path | Notes |
|---|---|---|
| POST | `/api/tickets` | `{"type":"ADULT"\|"CHILD"\|"SENIOR"}` → `201` ticket, valid today (zoo time zone) |
| GET | `/api/tickets/{id}` | Ticket, favorite type, and the exhibits it was sensed at |

### Map, animal types and search
| Method | Path | Notes |
|---|---|---|
| GET | `/api/map` | SVG zoo map: 8 areas, 70 numbered exhibits, the trail. Not counted. |
| GET | `/api/map?favorite=OPEN_SEA&ticket={id}` | That area is highlighted; **search++** for each of its exhibits; one favorite selection is recorded; the favorite is stored on the ticket |
| GET | `/api/search?type=OPEN_SEA` | JSON list of the type's exhibits; **search++** for each |
| GET | `/api/animal-types` | Types in trail order, with label, map color and `imageUrl` |
| GET | `/api/animal-types/{type}/image` | The area's group image (`images/group/zoo_<type>.jpeg`), shown as the visitor enters the area. Not counted. |

### Exhibits and animals
| Method | Path | Notes |
|---|---|---|
| GET | `/api/sites` | All exhibits in trail order, with their current animals |
| GET | `/api/sites/{code}` | One exhibit |
| GET | `/api/sites/{code}/visit?ticket={id}` | **read++**. Returns the image of one resident animal (`images/individual/<type>/zoo_<image>.jpeg`, or a generated SVG placeholder until the image exists). Headers: `X-Zoo-Site`, `X-Zoo-Animal-Type`, `X-Zoo-Animal` (species), `X-Zoo-Animal-Name`, `X-Zoo-Animal-Id`, `X-Zoo-Image-Placeholder`. Returns `403` if the ticket is missing, unknown or not valid today. |
| POST | `/api/sites/{code}/animals` | **create++**. `{"name"}` is enough: species and image default to the exhibit's. Returns `409` if `animalType` or `species` doesn't match the exhibit. → `201` |
| PUT | `/api/sites/{code}/animals/{id}` | **update++**. Any of `name`, `species`, `imageName` |
| POST | `/api/sites/{code}/care` | **update++**. `{"type":"FEEDING"\|"VACCINATION"\|"WASTE_SAMPLE","keeper","notes","animalId"?}` → `201` |
| GET | `/api/sites/{code}/care?limit=20` | Recent care events |
| DELETE | `/api/sites/{code}/animals/{id}` | **delete++**. The animal is marked sold and kept for history → `204` |
| GET | `/api/animals/{id}/image` | The animal's image. Not counted. |

### Statistics
| Method | Path | Notes |
|---|---|---|
| GET | `/api/stats/types` | **Animal-type popularity**, sorted by `visitsPerExhibit`. Per type: `exhibits`, `animals`, `visits`, `visitsPerExhibit`, `visitShare`, `favoriteSelections`, `favoriteShare`, `create`/`update`/`delete`/`search` totals, `topExhibit`. |
| GET | `/api/stats/sites` | Durable CRUDS totals per exhibit (with its `animalType`), from MySQL. Updated by the Kafka consumer, so it lags requests slightly. |
| GET | `/api/stats/popularity?limit=10` | Exhibits ranked by visits: live from Valkey (`source: valkey`), or from MySQL if Valkey is down |
| GET | `/api/stats/visitation?day=2026-12-16` | Tickets sold by type, revenue, visits, average exhibits per visiting ticket |

How to read `/api/stats/types` when deciding which animals to add:
- **`favoriteShare`** is what visitors ask for, before they see anything.
- **`visitsPerExhibit`** is how well an area's exhibits draw visitors, without rewarding an area just for
  having many exhibits.
- If a type has a high `favoriteShare` but a low `visitsPerExhibit`, the demand is concentrated in a few
  of its exhibits (compare `topExhibit` and `/api/stats/sites`). Add more of those animals rather than
  more species of that type.

### Operations
| Path | Notes |
|---|---|
| `/actuator/health`, `/actuator/health/readiness`, `/actuator/health/liveness` | HAProxy checks readiness, which depends on MySQL only |
| `/actuator/prometheus` | Prometheus metrics, including `zoo_site_operations_total{site,type,op}` and `zoo_favorite_selections_total{type}` |

## Walkthrough

```bash
LB=$(terraform -chdir=infra/terraform output -raw lb_ip)
T=$(curl -s -XPOST http://$LB/zoo/api/tickets -H 'Content-Type: application/json' -d '{"type":"CHILD"}' | jq -r .id)

curl -s "http://$LB/zoo/api/map?favorite=POLAR&ticket=$T" -o map.svg      # search++ at the 9 Polar exhibits, 1 favorite pick
curl -s http://$LB/zoo/api/animal-types/POLAR/image -o polar.jpeg          # area sign (not counted)
curl -s -D- "http://$LB/zoo/api/sites/penguin/visit?ticket=$T" -o penguin.jpeg   # read++ (the penguin's image)

curl -s -XPOST http://$LB/zoo/api/sites/penguin/care -H 'Content-Type: application/json' \
     -d '{"type":"FEEDING","keeper":"ana","notes":"2 kg fish"}'             # update++
ID=$(curl -s -XPOST http://$LB/zoo/api/sites/penguin/animals -H 'Content-Type: application/json' \
     -d '{"name":"Pebble"}' | jq .id)                                       # create++
curl -s -XDELETE http://$LB/zoo/api/sites/penguin/animals/$ID              # delete++

curl -s http://$LB/zoo/api/stats/types | jq '.[] | {type, visitsPerExhibit, favoriteShare, topExhibit}'
```

You can also run the app without any VMs. It then uses H2 instead of MySQL and applies counters directly
instead of through Kafka:
`cd app && mvn spring-boot:run -Dspring-boot.run.profiles=local`, then open `http://localhost:8080/zoo/`.
The page walks the trail: each area shows its group image as you enter it, and each exhibit shows its
animal's image when your ticket is scanned.
