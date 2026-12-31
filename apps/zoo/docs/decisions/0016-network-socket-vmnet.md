# 0016 - Lab network on socket_vmnet, not vzNAT

**Status:** Accepted (2026-12-31). Supersedes the networking part of [0002](0002-hypervisor-lima-vz.md).
Where 0003 and 0008 say "vzNAT IP" or "vzNAT subnet", read "lab network (socket_vmnet)".

## Context
ADR 0002 chose Lima's `vzNAT` network for the VMs' second NIC. It said "the Mac and all other VMs can reach
that address", and the generated Lima configs repeated that claim in a comment. Nobody had tested it: the
first bring-up (2026-12-16) stopped before any VM tried to reach another one.

The first full `make up` (2026-12-31) failed at `resolver : Lab names resolve` on every VM except dns1.
What we found:

- Every VM could ping the Mac (`192.168.64.1`), and the Mac could reach every VM.
- No VM could reach any other VM. The neighbour (ARP) lookups stayed `INCOMPLETE`, so the traffic never
  even reached IP.
- `ifconfig -v bridge100` on the Mac showed every VM's port flagged `PRIVATE`. A macOS bridge doesn't
  forward traffic between private ports. macOS's `ifconfig` has no option to clear that flag.

A side-by-side test on two existing VMs (web1, web2) then added a socket_vmnet NIC next to vzNAT:

| Check | vzNAT (`192.168.64.x`) | socket_vmnet (`192.168.105.x`) |
|---|---|---|
| web1 ↔ web2 | 100% loss | replies both ways, under 1 ms |
| Mac → VM | works | works |
| VM → internet (HTTPS) | works | works |

## Decision
- Every VM's lab NIC (`lima0`) connects to **socket_vmnet** through its socket:
  `networks: [{socket: /opt/homebrew/var/run/socket_vmnet}]` (Terraform variable `vmnet_socket`).
- socket_vmnet comes from Homebrew (`brew install socket_vmnet`) and runs as a root launchd service
  (`sudo brew services start socket_vmnet`): gateway `192.168.105.1`, DHCP on `192.168.105.0/24`.
- Its socket is `root:staff`, mode 770, so Lima connects as the Mac user. Lima's own `lima: shared` mode
  isn't needed, and neither is its sudoers file.
- `scripts/vm-facts.sh` reports the `lima0` address. `make check` fails if the socket is missing or
  can't be written to. socket_vmnet is in TOOLS.md and in the `make eol` lifecycle table.

## Alternatives considered
| Option | Why not |
|---|---|
| Keep vzNAT | VMs can't reach each other (above). Every service-to-service path in the lab (web → MySQL/Kafka/Valkey, Prometheus → everything, DNS) depends on that. |
| Lima `lima: shared` (Lima starts socket_vmnet itself) | Needs socket_vmnet installed in a root-owned path (`/opt/socket_vmnet`, built from source or a release tarball) and a sudoers file from `limactl sudoers`. Same network result, with more setup and a sudoers entry to maintain. |
| Lima `user-v2` network as a third NIC | No root needed, but the Mac can't reach guests by IP, only through port forwards. Ansible, JMeter and the web UIs all need Mac → VM by IP, so it would add a second address per VM for the same result. |
| Clear the `PRIVATE` flag on bridge100 by hand | macOS `ifconfig` can't, and macOS would set the flag again whenever a VM restarts anyway. |

## Consequences
- **A root service from a user-writable path.** `brew services` runs `/opt/homebrew/opt/socket_vmnet/bin/socket_vmnet`
  as root. Homebrew makes that binary and its `bin/` folder root-owned, but the folders above it
  (`/opt/homebrew/Cellar`, ...) are writable by the Mac user. Malware running as that user could, in
  principle, swap in a different binary and get root at the next service start. That's acceptable for a
  single-user lab Mac. On a shared or managed Mac, use Lima's `lima: shared` with a root-owned install
  instead. This is why Lima's docs prefer that layout.
- **Upgrades need sudo.** `brew upgrade socket_vmnet` hits the root-owned paths. Homebrew prints the
  `sudo rm` it needs, then `sudo brew services restart socket_vmnet`. Upgrade it like any tool in
  TOOLS.md: on purpose, then `make up`.
- **Changing the network replaces every VM.** The Lima config is part of each VM's replace trigger, so the
  first apply after this change deletes and recreates all VMs. They hold only configuration that Ansible
  rebuilds.
- **New subnet.** IPs move from `192.168.64.x` to `192.168.105.x`, still by DHCP. They're discovered after
  boot as before (ADR 0003), so nothing hardcodes them. `make host-dns` must be re-run afterwards, because
  dns1's address changes.
- **The lesson for reviewers.** A design document and a code comment both stated a network property as
  fact. Only a two-VM ping would have shown it was false, before 11 VMs were built on it.
