# Zoo lab

A small but realistic deployed web app that the SRE/SE agent examples in this repository observe,
troubleshoot and operate. It runs entirely on an Apple Silicon Mac as CentOS Stream 9 VMs (Lima +
Apple Virtualization.framework), created by **Terraform**.

The lab is built up in small pull requests. This stage provides the **VMs only**: 11 hosts by default
(8 with `TF_VARS=compact.tfvars`), each reachable from the Mac and from each other, with a key-only
`zooadmin` user for automation. Later stages configure them and deploy the app.

## Quick start

```bash
cd apps/zoo
make prereqs   # brew install lima (if missing)
make check     # RAM / disk / tools preflight
make infra     # download + verify the image, create/start the VMs, write the Ansible inventory
               # (or step by step: make start && make plan, review it, then make apply)
make status    # VM state and IPs
make ssh-web1  # log in to a VM as zooadmin
make down      # destroy the VMs
```

## Layout

| Path | Contents |
|---|---|
| [`infra/`](infra/README.md) | VM definitions (Terraform drives `limactl`), Lima primer, troubleshooting |
| [`scripts/`](scripts) | `preflight.sh` (`make check`) |
| [`docs/decisions/`](docs/decisions/README.md) | Architecture Decision Records |

## Requirements
macOS on Apple Silicon, 24 GB RAM (16 GB with `TF_VARS=compact.tfvars`), and **at least ~30 GB free disk
(40+ recommended)**. Tools: Homebrew, Terraform 1.17 (via tfenv, pinned in
`infra/terraform/.terraform-version`), Lima 2.x. See [infra/README.md](infra/README.md).
