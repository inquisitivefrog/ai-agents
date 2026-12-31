# 0002 - Lima with Apple Virtualization.framework and vzNAT networking

**Status:** Accepted; networking (vzNAT) superseded by [0016](0016-network-socket-vmnet.md)

## Context
The VMs must run locally on an Apple Silicon Mac (M4, macOS 27.2.1) as aarch64 Linux guests. They must
be creatable from code (ADR 0003), reach each other and be reachable from the Mac (for JMeter and the web
UIs), and be quick to boot. UTM, QEMU, Docker and Terraform were already installed; Lima was not.

## Decision
Use **Lima 2.x** (`brew install lima`) with:
- `vmType: vz`: Apple's Virtualization.framework, near-native speed on Apple Silicon. Lima converts the
  qcow2 cloud image to a sparse raw disk.
- A second NIC with `vzNAT: true`. Every VM gets a DHCP address on Apple's vmnet shared network
  (`192.168.64.0/24` by default). The Mac and all other VMs can reach that address, and it needs no root
  helper (unlike `socket_vmnet`).
- Lima's own user-mode NIC (`192.168.5.0/24`) stays as the default route and is what `limactl shell` uses.
- `mounts: []`, `containerd` disabled, and port-forward rules that ignore every port. Lima would otherwise
  forward each guest port to the Mac's `localhost`, and 11 VMs all listening on 9100 would collide.

## Alternatives considered
| Option | Why not |
|---|---|
| UTM (installed) | Its scripting interface (`utmctl`) can't create VMs from a declarative config. There is no Terraform provider and no cloud-init flow. |
| QEMU + libvirt (`dmacvicar/libvirt` provider) | The most "Terraform-native" option, but libvirt networking on macOS is user-mode only, so VMs can't talk to each other without extra plumbing. HVF-accelerated QEMU is also slower than `vz`. |
| VirtualBox 7.x | ARM-host support is still maturing, and Terraform/Vagrant support for ARM guests is patchy. |
| VMware Fusion (free) | Heavy install, and its Vagrant/Terraform integration needs extra plugins. Doesn't run CentOS cloud images with cloud-init as simply. |
| Multipass | Ubuntu images only. |
| Tart | Built mainly for macOS VMs and OCI-packaged images; no CentOS cloud image workflow. |

## Consequences
- IPs come from macOS DHCP, so they aren't static. They are usually stable for each VM (each Lima
  instance has a fixed MAC), but they can change. We discover them after boot instead of assigning them
  (ADR 0003). Re-running `make infra configure` brings DNS, HAProxy and Prometheus back in line.
- Lima creates its own login user, named after the Mac user, and that user must stay allowed through
  sshd (ADR 0008).
- vmnet's subnet belongs to macOS. If something else on the Mac uses `192.168.64.0/24` (another
  hypervisor's NAT), addresses can overlap.
