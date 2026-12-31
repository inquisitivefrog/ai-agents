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
| `socket_vmnet` | `1.2.2` | | Homebrew, run as root by `sudo brew services` (ADR 0016) | not used: CI starts no VMs |
| `go` | `any` | | Homebrew | the runner's own copy |
<!-- tools:end -->

**Version** is exact (`1.17.3`), a series (`2.x` = any 2.*, `0.12.x` = any 0.12.*), or `any` (only
checked to be installed).

## Lifecycle: is anything losing support?

`make eol` checks every component below for **loss of support**: an end-of-support date that has passed or
is within 180 days (`EOL_WARN_DAYS`), an archived repository, or a Homebrew formula that was deprecated,
disabled or removed. It never reports "a newer version exists": upgrades stay a decision, made on
purpose. A scheduled workflow (`.github/workflows/lifecycle.yml`) runs it monthly and keeps **one** GitHub
issue, labeled `lifecycle`, up to date: opened when something needs attention, closed when all is ok.

Sources: `eol:<product>/<cycle>` (endoflife.date), `github:<owner>/<repo>` (archived?), `brew:<formula>`
(deprecated, disabled or gone), `date:<YYYY-MM-DD>` (written by hand, for products nothing tracks).

<!-- lifecycle:begin -->
| Component | Sources | Note |
|---|---|---|
| CentOS Stream 9 (every VM's OS) | `eol:centos-stream/9` | Successor: Stream 10 (see ADR 0004, Consequences) |
| Terraform | `eol:terraform/1.17` | |
| Terraform providers | `github:hashicorp/terraform-provider-local` `github:hashicorp/terraform-provider-external` | |
| ansible-core | `eol:ansible-core/2.22` | |
| Ansible (Homebrew package on the Mac) | `brew:ansible` | |
| ansible-lint | `github:ansible/ansible-lint` `brew:ansible-lint` | |
| Ansible collections | `github:ansible-collections/ansible.posix` `github:ansible-collections/community.general` | |
| TFLint | `github:terraform-linters/tflint` | Homebrew already dropped it; installed with `go install` |
| Go | `eol:go/1.27` | Only builds TFLint |
| Trivy | `github:aquasecurity/trivy` `brew:trivy` | |
| actionlint | `github:rhysd/actionlint` `brew:actionlint` | |
| ShellCheck | `github:koalaman/shellcheck` `brew:shellcheck` | |
| Lima | `github:lima-vm/lima` `brew:lima` | |
| socket_vmnet (lab network) | `github:lima-vm/socket_vmnet` `brew:socket_vmnet` | Runs as root; see ADR 0016 |
<!-- lifecycle:end -->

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
- **A project can be dead without being archived.** `make eol` catches archived repositories and
  end-of-support dates, but not a project that only announces its retirement in a README (tfsec, folded
  into Trivy, is still "active" on GitHub). Read the release notes of anything you depend on heavily.
- **The monthly lifecycle run starts once `lifecycle.yml` is on `main`:** GitHub runs scheduled workflows
  only from the default branch. Until then, run `make eol` yourself.
- **GitHub Actions** (`actions/checkout`, `setup-terraform`, ...) are pinned to commit SHAs in the
  workflow files themselves, with the release tag in a comment. They are not repeated here.
