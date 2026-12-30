#!/usr/bin/env bash
# Create (if missing) and start a Lima instance. Usage: lima-up.sh <instance> <config.yaml>
# A copy of the config used at creation is kept as ~/.lima/<instance>/zoo-config.yaml. A stopped
# instance whose config has since changed (or that has no copy, e.g. a failed earlier create) is
# deleted and recreated. Terraform only re-runs this script when the config changed anyway.
set -euo pipefail
name="$1"; config="$2"
lima_home="${LIMA_HOME:-$HOME/.lima}"
stamp="$lima_home/$name/zoo-config.yaml"

create() {
  limactl create --tty=false --name="$name" "$config"
  cp "$config" "$stamp"
  limactl start --tty=false "$name"
}

status="$(limactl list --format '{{.Status}}' "$name" 2>/dev/null || true)"
case "$status" in
  Running) echo "$name already running" ;;
  Stopped)
    if cmp -s "$config" "$stamp"; then
      limactl start --tty=false "$name"
    else
      echo "$name: config changed or incomplete create; recreating"
      limactl delete --force "$name"
      create
    fi ;;
  "") create ;;
  *)  echo "$name in unexpected state '$status'" >&2; exit 1 ;;
esac
