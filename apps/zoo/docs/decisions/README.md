# Architecture Decision Records

Each record gives the context, the decision, the alternatives that were rejected and why, and the
consequences we accept. All were decided on 2026-12-16 for the first version of the zoo lab. Change a
decision by adding a new record that supersedes the old one; don't edit history.

| # | Decision | Status |
|---|---|---|
| [0001](0001-topology-one-vm-per-component.md) | One small VM per component (11 VMs), with an 8-VM compact option | Accepted, Redis → 0014 |
| [0002](0002-hypervisor-lima-vz.md) | Lima with Apple Virtualization.framework (`vz`) and vzNAT networking | Accepted, networking → 0016 |
| [0003](0003-terraform-drives-lima.md) | Terraform drives `limactl` and generates the Ansible inventory | Accepted |
| [0004](0004-guest-os-centos-stream-9.md) | CentOS Stream 9 aarch64 GenericCloud, hardened and minimal | Accepted, Redis → 0014 |
| [0005](0005-ansible-layout.md) | Ansible: one role per component, controller-side download cache | Accepted, Redis → 0014 |
| [0008](0008-network-dns-and-access.md) | `zoo.lab` DNS on BIND, service CNAMEs, key-only SSH, firewalld | Accepted, Redis → 0014 |
| [0012](0012-secrets.md) | Lab-default secrets in group_vars, Ansible Vault for anything real | Accepted, Redis → 0014 |
| [0016](0016-network-socket-vmnet.md) | Lab network on socket_vmnet, not vzNAT (vzNAT VMs can't reach each other) | Accepted |

The missing numbers arrive with the stage they describe. ADR 0014 (Valkey replaces Redis) comes with the
data tier; until then, read "Redis" in these records as Valkey (the `valkey1` VM in `variables.tf` is what
0001 calls `redis1`). 0005 and 0012 describe the whole Ansible layout, including roles, versions and
credentials that later stages add; this stage brings `common`, `bind` and `resolver`.
