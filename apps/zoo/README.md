# Zoo lab

A small but realistic deployed web app that the SRE/SE agent examples in this repository observe,
troubleshoot and operate. It runs entirely on an Apple Silicon Mac as CentOS Stream 9 VMs (Lima +
Apple Virtualization.framework), created by **Terraform**.

The lab is built up in small pull requests. So far it provides the **VMs**: 11 hosts by default
(8 with `TF_VARS=compact.tfvars`), each reachable from the Mac and from each other, with a key-only
`zooadmin` user for automation. **Ansible** then gives every VM the same base (hostname, timezone,
SELinux enforcing, firewalld, hardened key-only sshd), runs **BIND** on `dns1` for the `zoo.lab` zone, and
points every VM at it, so `web1.zoo.lab` or the service name `mysql.zoo.lab` resolves everywhere.
Later stages install the services and deploy the app.

## Quick start

```bash
cd apps/zoo
make prereqs   # installs what's missing: lima, ansible, ansible-lint, shellcheck, actionlint, trivy (brew), tflint (go install)
make check     # RAM / disk / tools preflight, and tool versions against TOOLS.md
make up        # = make infra + make configure
  make infra     # download + verify the image, create/start the VMs, write the Ansible inventory
                 # (or step by step: make start && make plan, review it, then make apply)
  make configure # run ansible/site.yml on every VM (ARGS="--limit dns1" to narrow)
make status    # VM state and IPs
make ssh-web1  # log in to a VM as zooadmin
make host-dns  # optional, needs sudo: let the Mac resolve *.zoo.lab too
make down      # destroy the VMs
```

Before pushing, run what CI runs:

```bash
make lint test # what every PR must pass (ci-develop)
make scan      # the Trivy scan ci-main runs after a merge to main
make eol       # is anything in TOOLS.md losing support? (also runs monthly in CI)
```

## Layout

| Path | Contents |
|---|---|
| [`infra/`](infra/README.md) | VM definitions (Terraform drives `limactl`), Lima primer, troubleshooting |
| [`ansible/`](ansible/site.yml) | `site.yml` and one role per component: `common`, `bind`, `resolver` so far |
| [`scripts/`](scripts) | `preflight.sh` (`make check`), `tool-versions.sh` (reads `TOOLS.md`) |
| [`TOOLS.md`](TOOLS.md) | Every tool and the version the lab is built with, which tools to upgrade together |
| [`docs/decisions/`](docs/decisions/README.md) | Architecture Decision Records |

## Requirements
macOS on Apple Silicon, 24 GB RAM (16 GB with `TF_VARS=compact.tfvars`), and **at least ~30 GB free disk
(40+ recommended)**. Tools and their versions: [TOOLS.md](TOOLS.md) (`make prereqs` installs what's
missing, `make check` reports versions that differ). See also [infra/README.md](infra/README.md).
