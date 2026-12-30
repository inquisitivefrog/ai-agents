# Architecture Decision Records

Each record gives the context, the decision, the alternatives that were rejected and why, and the
consequences we accept. All were decided on 2026-12-16 for the first version of the zoo lab. Change a
decision by adding a new record that supersedes the old one; don't edit history.

| # | Decision | Status |
|---|---|---|
| [0001](0001-topology-one-vm-per-component.md) | One small VM per component (11 VMs), with an 8-VM compact option | Accepted, Redis → 0014 |
| [0002](0002-hypervisor-lima-vz.md) | Lima with Apple Virtualization.framework (`vz`) and vzNAT networking | Accepted |
| [0003](0003-terraform-drives-lima.md) | Terraform drives `limactl` and generates the Ansible inventory | Accepted |
| [0004](0004-guest-os-centos-stream-9.md) | CentOS Stream 9 aarch64 GenericCloud, hardened and minimal | Accepted, Redis → 0014 |

ADR 0014 (Valkey replaces Redis) arrives with the data-tier change. Until then, the `valkey1` VM in
`variables.tf` is what 0001 calls `redis1`.
