# Operating the zoo lab

All commands run from `apps/zoo/`. `make help` lists every target.

## Bring-up

```bash
make prereqs        # brew install lima ansible (only if missing)
make check          # tools, RAM, free disk
make up             # keys → image → VMs (terraform) → build WAR → configure everything (ansible) → print URLs
```

`make up` is the same as `make infra build configure urls`. You can run the steps separately:

| Step | What happens | Time (M4, warm cache) |
|---|---|---|
| `make image` | Downloads the CentOS Stream 9 aarch64 GenericCloud image once (~1.2 GB) to `~/.cache/zoo-lab/` and verifies its SHA-256 | ~1-3 min |
| `make infra` | Terraform renders `infra/terraform/.generated/zoo-*.yaml`, runs `limactl create/start` (4 at a time), discovers IPs, and writes `ansible/inventory/hosts.yml` | ~3-6 min |
| `make configure` | Runs `ansible/site.yml`. Tarballs are downloaded once to `ansible/.cache/downloads` and pushed to the VMs | ~10-20 min first run |
| `make deploy` | `mvn verify`, then a rolling deploy: drain in HAProxy → swap WAR → wait for readiness → enable | ~2 min |

Optional: run `make host-dns` (needs sudo) so the Mac resolves `*.zoo.lab`. After that, `http://zoo.zoo.lab/zoo/`
and `http://grafana.zoo.lab:3000` work in a browser. Without it, use the IPs that `make urls` prints.

## Daily use

| Task | Command |
|---|---|
| What's running | `make status` · `limactl list` |
| Shell on a VM | `make ssh-web1` (zooadmin, key-only) · or `limactl shell zoo-web1` |
| Re-apply config to one VM or role | `make configure ARGS="--limit mysql1"` |
| Ship a code change | `make deploy` |
| Generate load | `make load` (one day, 400-600 tickets) · `make load TICKETS=600 DURATION=900 KEEPERS=4` → HTML report under `loadtest/results/` |
| Stop VMs (keep disks) | `limactl stop $(limactl list -q \| grep ^zoo-)` · start again with `make infra` |
| Destroy | `make down` |

After a Mac reboot or a `limactl stop`/`start` cycle, a VM's vzNAT IP usually stays the same, but it
can change because the address comes from macOS DHCP. If it changes, run
`make infra configure`: Terraform re-reads the IPs, rewrites the inventory, and Ansible updates the DNS
zone, `resolv.conf` and HAProxy.

## Where things are on the VMs

| What | Where |
|---|---|
| App WAR / config / images | `/opt/tomcat/webapps/zoo.war`, `/opt/zoo/config/application.properties`, `/opt/zoo/images/{group,individual/<type>}/` (copied from `images/`) |
| App logs | `/opt/tomcat/logs/zoo.json` (ECS JSON), `localhost_access_log.*.txt`, `gc.log`; stdout in `journalctl -u tomcat` |
| Kafka | `/opt/kafka` → version dir, `/etc/kafka-server.properties`, data `/var/lib/kafka/data`, logs `/var/log/kafka` |
| MySQL | `/etc/my.cnf.d/zoo.cnf`, logs `/var/log/mysql/`; `sudo mysql` uses `/root/.my.cnf` |
| Valkey | `/etc/valkey/valkey.conf`; `valkey-cli -a "$PASS"` |
| HAProxy | `/etc/haproxy/haproxy.cfg`; `echo "show stat" \| sudo socat stdio /var/lib/haproxy/stats` |
| Prometheus | `/etc/prometheus/{prometheus.yml,zoo-alerts.yml}`, data `/var/lib/prometheus` |
| Exporters | `/usr/local/bin/*_exporter`, units `/etc/systemd/system/*_exporter.service`, secrets `/etc/default/*` |

## Troubleshooting

| Symptom | Likely cause | Check |
|---|---|---|
| `make infra` hangs on a VM | First boot is slow, or the image conversion is still running | `limactl list`; `tail ~/.lima/zoo-<vm>/ha.stderr.log` |
| `vm-facts.sh: no vzNAT address` | The vmnet NIC didn't get a DHCP lease | `limactl shell zoo-<vm> ip -4 addr`; restart with `limactl stop/start zoo-<vm>` |
| Ansible `UNREACHABLE` | VM IP changed, or a stale host key | `make infra` to refresh the inventory; delete the line from `infra/.ssh/known_hosts` |
| HAProxy shows web1 `DOWN` | App not ready (often MySQL unreachable) | `curl web1.zoo.lab:8080/zoo/actuator/health`; `journalctl -u tomcat` |
| `/api/stats/sites` not increasing | Kafka down, or consumer lag | Grafana *Event pipeline* row; alert `ZooEventPublishFailures`; `kafka-consumer-groups.sh --describe --group zoo-counters` |
| No logs in Kibana | Elasticsearch down or Filebeat can't resolve `elasticsearch.zoo.lab` | `systemctl status filebeat`; `filebeat test output` |
| Disk filling up | Small VM disks | Alert `HostLowDiskSpace`; ES keeps 3 days, Prometheus 7 days or 2 GB, journald 150 MB |

## Failure injection (for the agent examples)

These scenarios each produce a distinct signature in metrics, logs and alerts. Undo each one with the
reverse command, or with `make configure`.

| Scenario | Inject | What the agents should find |
|---|---|---|
| Tomcat instance dies | `make ssh-web2` → `sudo systemctl stop tomcat` | `ZooBackendServerDown`, `TargetDown{job="zoo-app"}`, HAProxy stats, traffic shifted to web1 |
| Cache outage | `sudo systemctl stop valkey` on valkey1 | Popularity `source: mysql`; WARN logs `valkey leaderboard update failed`; latency slightly higher; no 5xx |
| Event pipeline outage | `sudo systemctl stop kafka` on kafka1 | `ZooEventPublishFailures`; ~2 s added latency on counted operations (`max.block.ms`); `/api/stats/sites` frozen |
| Database outage | `sudo systemctl stop mysqld` on mysql1 | Readiness DOWN on both Tomcats → HAProxy 503s, `ZooHighErrorRate` |
| Slow database | on mysql1: `sudo mysql -e "SET GLOBAL innodb_buffer_pool_size=8388608"` plus heavy load | p95 latency alert, slow-query log entries in Kibana (`log_source:mysql`) |
| DNS outage | `sudo systemctl stop named` on dns1 | Lookups fall back to the upstream resolver (which can't resolve `*.zoo.lab`); new connections fail after cached entries expire |
| Disk pressure | `sudo fallocate -l 5G /var/tmp/fill` on any VM | `HostLowDiskSpace` |
| Bad deploy | Deploy a WAR whose readiness never comes up | The rolling deploy stops at the first server (`max_fail_percentage: 0`); the other server keeps serving |
