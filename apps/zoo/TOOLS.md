# Tool versions

The one list of the tools this lab is built and checked with, and the versions it is known to work with.

- `make check` compares what is installed on your Mac with this list and warns about any difference.
- `make lint` (so CI too) fails if a version pinned in a CI or config file differs from this list, so
  the list can't silently go stale.

Both read the table below (between the `tools:` markers), so it is the only place a version is written by
hand. Change a version here first, then in the file named in the last column; `make lint` tells you if you
missed one.

<!-- tools:begin -->
| Tool | Version | Group | On the Mac | In CI (pinned in) |
|---|---|---|---|---|
| `terraform` | `1.17.3` | terraform | tfenv, from `infra/terraform/.terraform-version` | `setup-terraform`, from `.terraform-version` |
| `tflint` | `0.66.0` | terraform | `go install` (`make prereqs`) | `setup-tflint` (`checks.yml`) |
| `ansible-core` | `2.22.1` | ansible | Homebrew `ansible` | pipx (`checks.yml`) |
| `ansible-lint` | `26.11.1` | ansible | Homebrew | pipx (`checks.yml`) |
| `ansible.posix` | `2.2.2` | ansible | `make collections` (`ansible/requirements.yml`) | same |
| `community.general` | `14.1.0` | ansible | `make collections` (`ansible/requirements.yml`) | same |
| `trivy` | `0.77.0` | trivy | Homebrew | `trivy-action` (`ci-main.yml`) |
| `actionlint` | `1.7.12` | | Homebrew | `go install` (`checks.yml`) |
| `shellcheck` | `0.12.x` | | Homebrew | the runner's own copy: **not pinned** |
| `limactl` | `2.x` | | Homebrew `lima` | not used: CI starts no VMs |
| `go` | `any` | | Homebrew | the runner's own copy |
<!-- tools:end -->

**Version** is exact (`1.17.3`), a series (`2.x` = any 2.*, `0.12.x` = any 0.12.*), or `any` (only
checked to be installed).

## Upgrade a group together, never one tool alone

Tools in the same **Group** depend on each other. Upgrade them in one PR and run `make lint test` (and,
for anything that touches the VMs, `make up`) before merging.

| Group | Why they move together |
|---|---|
| terraform | TFLint's bundled ruleset follows Terraform language changes; the providers (`hashicorp/local`, `hashicorp/external`, pinned in `infra/terraform/.terraform.lock.hcl`) declare which Terraform versions they support. |
| ansible | ansible-lint imports ansible-core as a library and supports a range of its versions; each collection declares the minimum ansible-core it needs. |
| trivy | `trivy-action` and the Trivy binary it downloads are released together; the action's SHA and the `version:` in `ci-main.yml` change in the same commit. |

Before upgrading, prefer a release that has been out for a few weeks: early releases are where regressions
show up, and a quick follow-up patch usually means the first one had problems.

## Known gaps

- **shellcheck in CI** is whatever version GitHub's Ubuntu runner image ships, so a runner image update
  can add new warnings without a change here.
- **Homebrew can't install an older version.** If `make check` reports a newer Homebrew tool than this list
  (after a `brew upgrade`), either upgrade the list (and CI) to match, or install the listed version some
  other way. For `tflint`, `make prereqs` already installs the exact listed version with `go install`.
- **GitHub Actions** (`actions/checkout`, `setup-terraform`, ...) are pinned to commit SHAs in the
  workflow files themselves, with the release tag in a comment. They are not repeated here.
