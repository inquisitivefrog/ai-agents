#!/usr/bin/env bash
# Terraform "external" data source: {"instance": "..."} on stdin -> {"ip": "...", "lima_user": "..."}.
# The IP is the guest's address on lima0, the NIC on the socket_vmnet lab network (ADR 0016). eth0 is
# Lima's user-mode network (192.168.5.x, the same address in every VM), which is never the answer.
set -euo pipefail
instance="$(python3 -c 'import json,sys; print(json.load(sys.stdin)["instance"])')"

# Terraform only starts a VM when it creates it, so a VM stopped since then can't answer. Fail fast.
status="$(limactl list --format '{{.Status}}' "$instance" 2>/dev/null || true)"
case "$status" in
  Running) ;;
  "") echo "$instance does not exist (deleted outside Terraform?); see infra/README.md" >&2; exit 1 ;;
  *)  echo "$instance is $status; run 'make start' (make infra does this first)" >&2; exit 1 ;;
esac

for _ in $(seq 1 60); do
  ip="$(limactl shell --workdir / "$instance" -- ip -4 -o addr show dev lima0 scope global 2>/dev/null \
        | awk '{split($4,a,"/"); print a[1]}' | head -n1 || true)"
  if [[ -n "$ip" ]]; then
    user="$(limactl shell --workdir / "$instance" -- id -un 2>/dev/null)"
    printf '{"ip":"%s","lima_user":"%s"}\n' "$ip" "$user"
    exit 0
  fi
  sleep 2
done
echo "no lab-network (lima0) address found for $instance; is socket_vmnet running? (make check)" >&2
exit 1
