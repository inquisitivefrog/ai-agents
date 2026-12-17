# 0015 - 70 species exhibits in 8 animal-type areas; popularity per exhibit and per type

**Status:** Accepted (2026-12-16). Supersedes the domain catalog in [0009](0009-application-design.md),
the map layout in [0010](0010-zoo-map-generation.md), and the visitor model in
[0013](0013-load-generation-jmeter.md). The rest of those records still applies.

## Context
The first version used 12 placeholder attraction sites with 13 animals. The project owner then
provided generated artwork (Gemini image models) for a real catalog: **70 species in 8 groups**. Each
group has a group image and each species has its own image:

```
images/group/zoo_<group>.jpeg                    8 group images
images/individual/<group>/zoo_<species>.jpeg     one per species (52 of 70 present on 2026-12-16)
json/group/zoo_<group>.json, *_separated.json    the image prompts, which list each group's species
json/individual/<group>/zoo_<species>.json
```

The business question: children are drawn to specific animals (penguins, giraffes, sharks). The zoo
needs to know **which exhibits** are popular and **which animal types** are popular, so it knows which
types to add more of.

## Decision
- **Animal type = image group = map area.** `AnimalType` has 8 values: `BIG_CATS`, `PRIMATES`, `HERDS`,
  `UNGULATES`, `RAPTORS`, `POLAR`, `OPEN_SEA`, `RODENTS`. Their declaration order is the order the trail
  passes the areas, clockwise from the entrance. `folder()` is the lower-case name, which matches the
  image folders.
- **One exhibit per species.** An exhibit (table `attraction_site`, *site* in the API) houses one species
  and has its own ticket-sensing station. Its code is the species name in kebab case (`great-white-shark`)
  and it starts with one named animal. All five CRUDS counters are kept **per exhibit**, as before.
  Buying an animal for an exhibit defaults the species and image to the exhibit's. A different type or
  species returns `409`.
- **Type popularity is derived, not separately counted.** Visits and other operations per type are
  sums of the exhibit counters. Two additions make types comparable:
  - **Favorite selections** are recorded once per pick on the map, in an append-only table
    `favorite_selection` (like `visit`, so there are no hot counter rows) and as
    `zoo_favorite_selections_total{type}`. The search counter can't give this, because it counts once
    per highlighted exhibit, and areas have 6 to 13 exhibits.
  - **Visits per exhibit** normalizes for area size.

  `GET /api/stats/types` returns both. Prometheus gets a `type` label on
  `zoo_site_operations_total{site,type,op}`, Valkey keeps a live `zoo:popularity:types` sorted set next to
  the exhibit leaderboard, and Grafana has an *Animal types* row.
- **The catalog is a CSV.** [`catalog/exhibits.csv`](../../catalog/exhibits.csv) lists, per row: type,
  code, species, image name, the starting animal's name, and `kid_appeal` (0 to 1). The species were
  taken from the group JSON files. `make seed` (`scripts/gen-seed.py`) generates the Flyway seed
  `V2__seed_exhibits_and_animals.sql` from it, and JMeter reads the same file.
- **Images are found by convention, at request time.** `ImageService` looks for
  `individual/<type>/zoo_<image>.{jpeg,jpg,png,webp,gif,svg}` and `group/zoo_<type>.*` under
  `zoo.images-dir`. Missing species images return the SVG placeholder. New images work after
  `make configure` (or `make deploy`) copies `images/` to `/opt/zoo/images/`, without a code change or a
  restart.
- **The map is drawn from type and trail order.** The `map_x`/`map_y` columns are gone. The renderer
  places 8 area panels around the lake, lists each area's exhibits with their trail numbers, and runs
  the trail past each area's gate. A favorite highlights a whole area.
- **Walking the trail shows both images.** The web page steps through the trail: entering an area shows
  its group image (`GET /api/animal-types/{type}/image`, not counted), and entering an exhibit scans the
  ticket and shows the animal's image (**read++**). The JMeter visitor does the same: it fetches the area
  sign each time it enters a new area.
- **The load model follows kid appeal.** Favorite types are weighted toward what children ask for (Polar,
  Open Sea, Big Cats ×4; Herds, Primates ×3; Raptors, Rodents, Ungulates ×1). A visitor stops at about
  90% of their favorite type's exhibits, and at any other exhibit with probability
  `kid_appeal × appeal_scale` (default 0.6). Penguins, giraffes, sharks and lions therefore lead, and
  mussels and clams trail.
- **One zoo day per load-test run.** Daily volume is 400 to 600 tickets. Visitors arrive through JMeter's
  open-model thread group: one arrival is one visitor, one ticket and one trail walk. The opening hours are
  compressed into the run's duration, along a daily curve (quiet opening, late-morning peak, quiet last
  hour). Each run draws its total from 400 to 600 unless `tickets_per_day` fixes it. The earlier closed loop
  of 20 visitor threads produced about 30 tickets a minute regardless of any daily figure.
- **Editing V1/V2 in place was acceptable this one time.** No database had applied them yet: the lab had
  never been configured, and local runs use in-memory H2. From the first deploy on, catalog changes need
  a new migration (V3+).

## Alternatives considered
- **One exhibit per area (8 sites, species as animals inside).** This gives simpler dashboards, but it
  can't tell whether children came for the penguins or the walrus, which is the stated question.
- **A per-type counter table updated by the event consumer.** It would add 8 hot rows, and a search
  event (one per exhibit) can't be de-duplicated back to a single pick across partitions. Deriving
  totals from exhibit counters plus an append-only pick log needs neither.
- **Coordinates in the database, as before.** With 70 exhibits that would be fiddly to maintain. Laying
  out from type and trail order keeps the seed and the map consistent automatically.
- **Embedding the images in the SVG map.** About 40 MB of JPEGs per map render. The map links nothing,
  and the page shows the images as the visitor walks instead.

## Consequences
- `/api/stats/sites` now has 70 rows, and the Prometheus series for exhibit operations grow from 60 to
  350 (70 × 5). That's still small.
- Adding a species means a CSV row plus `make seed` before the first deploy, or a V3+ migration after.
  It also needs an image under `images/individual/<type>/`.
- The images are 400 to 700 KB JPEGs, so each scan returns about 0.5 MB. That makes network and Tomcat
  I/O visible under load, which is useful for the agent scenarios. Resize the images if it gets in the way.
- Some names stayed on the old wording: table `attraction_site`, the `/api/sites` paths, `SiteView`,
  `SiteEvent`. They mean "exhibit". Renaming them would only churn the API.
