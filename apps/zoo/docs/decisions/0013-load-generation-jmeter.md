# 0013 - JMeter on the Mac with a visitor / zookeeper workload model

**Status:** Accepted. Its visitor model is superseded by [0015](0015-exhibits-and-animal-types.md): the catalog comes from `catalog/exhibits.csv`, favorites are weighted by kid appeal, and visitors fetch each area's sign.

## Decision
JMeter 5.6.3 (Homebrew) runs **on the Mac**, without a GUI, against HAProxy's vzNAT IP. The plan is
[`loadtest/zoo-load.jmx`](../../loadtest/zoo-load.jmx). It is configured entirely through `-J`
properties, so `make load` and the agents can vary it.

| Thread group | Default threads | Journey |
|---|---|---|
| Visitors | `visitors=20` | Buy a ticket (random type) → view the map with a random favorite type (**search**) → walk the trail in order, scanning at each station they stop at (**read**). They stop at favorite-type sites with 95 % probability and elsewhere with a per-site base probability, which creates realistic popularity differences. 20 % then look up their ticket history. |
| Zookeepers | `keepers=3` | Pick a site → look it up → record feeding, vaccination or a waste sample for one of its animals (**update**) |
| Zoo management | `managers=1` | Buy an animal of the site's type (**create**) → rename it (**update**) → sell it (**delete**), so the animal population stays stable |
| Invalid tickets | `fraudsters=1` | A station scan with a forged ticket, which must return `403` (shows up as `zoo_visits_rejected_total`) |

Other properties: `host`, `port`, `duration` (seconds, default 600), `rampup`, `think_ms`,
`mgmt_pause_ms`. `make load` writes `results.jtl`, `jmeter.log` and an HTML dashboard to
`loadtest/results/<timestamp>/`.

## Why on the Mac and not in a VM
A load-generator VM would compete with the lab for the same 24 GB of RAM and add another sshd to manage.
On the Mac, JMeter also stands in for real visitors outside the zoo network.

## Validation
On 2026-12-16 the plan ran against the app locally (H2, direct events) for 45 s with 10 visitors: 524
samples, 0 errors. Every request type returned the expected status, and the counters showed the
intended popularity skew.
