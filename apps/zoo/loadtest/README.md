# Load test

[`zoo-load.jmx`](zoo-load.jmx) simulates visitors, zookeepers, zoo management and a forged-ticket
scanner. The workload model is described in [ADR 0013](../docs/decisions/0013-load-generation-jmeter.md)
and [ADR 0015](../docs/decisions/0015-exhibits-and-animal-types.md).

The exhibits come from [`../catalog/exhibits.csv`](../catalog/exhibits.csv). Each visitor:
1. buys a ticket;
2. picks a favorite type, weighted toward what children ask for;
3. walks the trail in order. Entering a new area fetches the area's group image (*Area sign*). At each exhibit
   where the visitor stops, the station scan returns the animal's image. Visitors stop at about 90% of their
   favorite type's exhibits, and elsewhere with probability `kid_appeal × appeal_scale`.

```bash
make load                         # one zoo day in 10 min: 400-600 tickets, chosen at random
make load TICKETS=500             # exactly 500 tickets (on average: arrivals are random)
make load DURATION=28800          # a real-time 8-hour day at real ticket rates
```

Run it by hand, or against a local app (`mvn spring-boot:run -Dspring-boot.run.profiles=local`):

```bash
jmeter -n -t zoo-load.jmx -Jhost=localhost -Jport=8080 -Jduration=120 -Jtickets_per_day=120 -Jthink_ms=100 \
       -l results.jtl -e -o report
```

| Property | Default | Meaning |
|---|---|---|
| `host` / `port` | `zoo.zoo.lab` / `80` | Target (HAProxy) |
| `duration` | `600` | Seconds each thread group runs |
| `keepers`, `managers`, `fraudsters` | `3`, `1`, `1` | Threads per group (visitors arrive per the day model below) |
| `think_ms` | `800` | Base think time between visitor steps (plus up to 1.5-2 s random) |
| `mgmt_pause_ms` | `15000` | Base pause between buy, rename and sell |
| `appeal_scale` | `0.6` | Multiplies each exhibit's `kid_appeal` for non-favorite stops. Lower means shorter visits |
| `catalog` | `../catalog/exhibits.csv` | Exhibit catalog, relative to the plan or absolute |

**Ticket volume: one zoo day per run.** Visitors *arrive* (JMeter's open-model thread group) instead of
looping. Each arrival is one new visitor who buys one ticket, walks the trail once and leaves. A run
compresses the zoo's opening hours (9:00 to 17:00) into `day_seconds`, which defaults to `duration`. The
arrival rate follows `day_shape`: a quiet opening, a late-morning peak, a lunch dip, and a quiet last hour.

| Property | Default | Meaning |
|---|---|---|
| `tickets_per_day` | (unset) | Expected tickets for the day. Unset: random in `tickets_min`..`tickets_max` per run |
| `tickets_min` / `tickets_max` | `400` / `600` | Range for the daily ticket count |
| `day_seconds` | `duration` | Seconds that represent the 8 opening hours |
| `day_shape` | `0.3:1.0:1.3:1.1:1.0:0.9:0.7:0.4:0` | Relative arrival rate at 9:00, 10:00 … 17:00 (linear in between), scaled so the day totals the ticket count |

`jmeter.log` records the day's plan, e.g. `zoo day: about 512 tickets over 600 s: rate(…/min) random_arrivals(75 s) …`.
At 500 tickets in 10 minutes the peak is about 1.3 arrivals/s. With a visit lasting about 40 s, that means
about 50 visitors on the trail at once. A 2-minute local check with `tickets_per_day=120` sold 116 tickets
with 0 errors: per simulated hour 15, 18, 23, 17, 17, 15, 8, 3.

Zookeepers, management and the forged-ticket scanner still loop for the whole `duration` (`keepers`,
`managers`, `fraudsters` threads).
