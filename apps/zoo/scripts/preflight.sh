#!/usr/bin/env bash
# Preflight for the zoo lab on an Apple Silicon Mac. Exits non-zero if something required is missing.
set -uo pipefail
fail=0
ok()   { printf '  \033[32mok\033[0m    %s\n' "$*"; }
warn() { printf '  \033[33mwarn\033[0m  %s\n' "$*"; }
bad()  { printf '  \033[31mfail\033[0m  %s\n' "$*"; fail=1; }

echo "host"
if [[ "$(uname -s)/$(uname -m)" == "Darwin/arm64" ]]; then ok "macOS on Apple Silicon"
else bad "needs macOS on Apple Silicon (vz + aarch64 guests)"; fi

echo "tools"
if command -v curl >/dev/null; then ok "curl"; else bad "curl missing"; fi
# Every tool in TOOLS.md: missing fails, a version different from the list warns.
"$(dirname "$0")/tool-versions.sh" installed || fail=1

echo "lab network (ADR 0016)"
sock=/opt/homebrew/var/run/socket_vmnet
if [[ -S $sock && -w $sock ]]; then ok "socket_vmnet running ($sock)"
elif [[ -S $sock ]]; then bad "$sock exists but you can't write to it (expected root:staff, mode 770)"
else bad "socket_vmnet not running: brew install socket_vmnet && sudo brew services start socket_vmnet"; fi

echo "capacity"
mem_gb=$(( $(sysctl -n hw.memsize) / 1024 / 1024 / 1024 ))
if (( mem_gb >= 24 )); then ok "${mem_gb} GB RAM (default layout reserves ~13 GiB for VMs)"
elif (( mem_gb >= 16 )); then warn "${mem_gb} GB RAM - use TF_VARS=compact.tfvars"
else bad "${mem_gb} GB RAM is too little for this lab"; fi

free_gb=$(df -g "$HOME" | awk 'NR==2{print $4}')
if (( free_gb >= 40 )); then ok "${free_gb} GB free disk"
elif (( free_gb >= 28 )); then warn "${free_gb} GB free disk - tight: VMs use ~20-25 GB (compact layout ~17 GB); free more if you can"
else bad "${free_gb} GB free disk - need at least ~28 GB"; fi

exit $fail
