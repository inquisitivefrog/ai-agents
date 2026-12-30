# 0003 - Terraform drives Lima and generates the Ansible inventory

**Status:** Accepted

## Context
The VMs should be deployed with Terraform and configured with Ansible. No maintained Terraform provider
for Lima exists, and community providers are experimental. The handoff from Terraform to Ansible needs
each VM's IP address, which is only known after boot (ADR 0002).

## Decision
In [`infra/terraform`](../../infra/terraform):
1. `var.vms` is the desired state: name → `{groups, cpus, memory, disk}`.
2. `local_file.lima_config` renders one Lima YAML per VM from `templates/lima.yaml.tftpl`. The template
   pins the local image, the NIC layout, no mounts, and a provision script that creates the key-only
   `zooadmin` user with the generated SSH key.
3. `terraform_data.vm` runs `scripts/lima-up.sh`, which creates the VM if it is missing, starts it if it
   is stopped, and does nothing if it is running. A destroy-time provisioner runs `limactl delete`. The
   resource is replaced whenever the rendered YAML's hash changes.
4. The `external` data source `scripts/vm-facts.sh` asks each guest for its vzNAT IP and its Lima user.
5. `local_file.inventory` writes `ansible/inventory/hosts.yml` with hosts, IPs and groups.

The base image is downloaded once and checksum-verified by `make image` (`~/.cache/zoo-lab/`). Every VM
is created from that local file, so we don't download 1.2 GB eleven times.

## Alternatives considered
- **A community Lima provider.** Unmaintained or experimental. A wrapper around `limactl` with about 40
  lines of shell is easier to read and fix.
- **Static IPs.** vmnet hands out addresses by DHCP. Static addresses in the same subnet could collide
  with leases, and Lima has no native static-IP setting for vzNAT.
- **Ansible creating the VMs too.** That works, but the request was Terraform. Keeping Terraform also
  keeps the same split as cloud setups (provision vs configure), which the agent examples will reflect.

## Consequences
- Terraform state records that the VMs were created, but it doesn't track their live status. A VM
  deleted outside Terraform shows up on the next `apply` as `vm-facts.sh` failing. `make status` shows
  the real state.
- Changing a VM's size replaces it: it is deleted and recreated, so its data is lost. That's acceptable
  for a lab whose configuration is fully reproducible.
- `apply` runs with `-auto-approve` from `make infra`, because it only touches local VMs whose names
  start with `zoo-`. Use `make plan` to preview.
