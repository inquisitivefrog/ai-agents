#!/usr/bin/env bash
# Reads the tool table in TOOLS.md (between <!-- tools:begin --> and <!-- tools:end -->).
#   tool-versions.sh installed   compare installed tools with the list (make check; warns, fails only if missing)
#   tool-versions.sh pins        compare the versions pinned in CI and config files with the list (make lint)
#   tool-versions.sh get <tool>  print one tool's listed version (the Makefile uses it for TFLINT_VERSION)
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
REPO="$(cd "$ROOT/../.." && pwd)"
TOOLS_MD="$ROOT/TOOLS.md"
fail=0
ok()   { printf '  \033[32mok\033[0m    %s\n' "$*"; }
warn() { printf '  \033[33mwarn\033[0m  %s\n' "$*"; }
bad()  { printf '  \033[31mfail\033[0m  %s\n' "$*"; fail=1; }

# "tool version" per line, from table rows like: | `tflint` | `0.66.0` | ...
tools() {
  awk '/<!-- tools:begin -->/{on=1; next} /<!-- tools:end -->/{on=0} on && /^\| `/' "$TOOLS_MD" \
    | awk -F'|' '{gsub(/[` ]/, "", $2); gsub(/[` ]/, "", $3); print $2, $3}'
}

listed() { tools | awk -v t="$1" '$1 == t {print $2; found=1} END {exit !found}'; }

# 1.17.3 matches only 1.17.3; 2.x matches 2 and 2.*; 0.12.x matches 0.12 and 0.12.*; any matches anything.
matches() {
  local have=$1 want=$2
  case $want in
    any) return 0 ;;
    *.x) [[ $have == "${want%.x}" || $have == "${want%.x}".* ]] ;;
    *)   [[ $have == "$want" ]] ;;
  esac
}

# First version-looking token (1.2 or 1.2.3) of a command's output, with colour codes stripped.
first_version() { sed $'s/\x1b\\[[0-9;]*m//g' | grep -oE '[0-9]+\.[0-9]+(\.[0-9]+)?' | head -1; }

# Installed version of one tool, or nothing if it isn't installed.
installed_version() {
  local tool=$1 coll="$ROOT/ansible/.collections/ansible_collections"
  case $tool in
    # tfenv picks the version from .terraform-version in the current directory, so ask from there.
    terraform)    command -v terraform >/dev/null && (cd "$ROOT/infra/terraform" && terraform version) | first_version ;;
    ansible-core) command -v ansible >/dev/null && ansible --version 2>/dev/null | first_version ;;
    ansible.*|community.*)
      local dir="$coll/${tool%%.*}/${tool#*.}"
      [[ -f $dir/MANIFEST.json ]] && python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["collection_info"]["version"])' "$dir/MANIFEST.json" ;;
    go)           command -v go >/dev/null && go version | first_version ;;
    # Keg-only in Homebrew (root runs it, so it stays off PATH): ask the binary the service runs.
    socket_vmnet) local b=/opt/homebrew/opt/socket_vmnet/bin/socket_vmnet; [[ -x $b ]] && "$b" --version 2>&1 | first_version ;;
    *)            command -v "$tool" >/dev/null && "$tool" --version 2>&1 | first_version ;;
  esac
}

# Version pinned for a tool in a CI or config file ("-" if the tool has no pin outside TOOLS.md).
pinned_version() {
  local wf="$REPO/.github/workflows"
  case $1 in
    terraform)    cat "$ROOT/infra/terraform/.terraform-version" ;;
    tflint)       grep -oE 'tflint_version: v[0-9.]+' "$wf/checks.yml" | grep -oE '[0-9][0-9.]*' ;;
    ansible-core) grep -oE 'ansible-core==[0-9.]+' "$wf/checks.yml" | cut -d= -f3 ;;
    ansible-lint) grep -oE 'ansible-lint==[0-9.]+' "$wf/checks.yml" | cut -d= -f3 ;;
    actionlint)   grep -oE 'cmd/actionlint@v[0-9.]+' "$wf/checks.yml" | grep -oE '[0-9][0-9.]*$' ;;
    trivy)        grep -A6 'aquasecurity/trivy-action' "$wf/ci-main.yml" | grep -oE 'version: v[0-9.]+' | grep -oE '[0-9][0-9.]*' ;;
    ansible.*|community.*)
      grep -A1 -E "name: $1\$" "$ROOT/ansible/requirements.yml" | grep -oE 'version: "[^"]+"' | cut -d'"' -f2 ;;
    *)            echo - ;;
  esac
}

case ${1:-} in
  installed)
    echo "tool versions (TOOLS.md)"
    while read -r tool want; do
      have=$(installed_version "$tool")
      if [[ -z $have ]]; then bad "$tool missing (want $want; make prereqs installs it)"
      elif matches "$have" "$want"; then ok "$tool $have"
      else warn "$tool $have installed, TOOLS.md lists $want (CI uses the listed one)"; fi
    done < <(tools)
    ;;
  pins)
    echo "pinned versions match TOOLS.md"
    while read -r tool want; do
      pin=$(pinned_version "$tool")
      if [[ $pin == - ]]; then continue
      elif [[ -z $pin ]]; then bad "$tool: no pin found where TOOLS.md says it is"
      elif [[ $pin == "$want" ]]; then ok "$tool $pin"
      else bad "$tool pinned to $pin, TOOLS.md lists $want"; fi
    done < <(tools)
    ;;
  get)
    listed "${2:?usage: $0 get <tool>}" || { echo "$2 is not in $TOOLS_MD" >&2; exit 1; }
    ;;
  *)
    echo "usage: $0 installed | pins | get <tool>" >&2; exit 2 ;;
esac
exit $fail
