# Local VMs on Apple Silicon: Terraform owns the desired set of VMs and drives Lima (Apple
# Virtualization.framework) through limactl. See docs/decisions/0002-hypervisor-lima-vz.md and
# docs/decisions/0003-terraform-drives-lima.md.

locals {
  generated_dir = "${path.module}/.generated"
  instances     = { for k, v in var.vms : k => merge(v, { instance = "${var.name_prefix}-${k}" }) }
  ssh_pubkey    = trimspace(file(var.ssh_public_key_path))
}

resource "local_file" "lima_config" {
  for_each        = local.instances
  filename        = "${local.generated_dir}/${each.value.instance}.yaml"
  file_permission = "0644"
  content = templatefile("${path.module}/templates/lima.yaml.tftpl", {
    hostname     = each.key
    cpus         = each.value.cpus
    memory       = each.value.memory
    disk         = each.value.disk
    image_path   = abspath(var.image_path)
    ssh_pubkey   = local.ssh_pubkey
    vmnet_socket = var.vmnet_socket
  })
}

# One Lima instance per VM. Any change to its rendered config replaces (deletes + recreates) the VM.
resource "terraform_data" "vm" {
  for_each         = local.instances
  triggers_replace = [local_file.lima_config[each.key].content_sha256]
  input = {
    instance = each.value.instance
    config   = abspath(local_file.lima_config[each.key].filename)
  }

  provisioner "local-exec" {
    command = "${path.module}/scripts/lima-up.sh '${self.input.instance}' '${self.input.config}'"
  }

  provisioner "local-exec" {
    when       = destroy
    command    = "limactl delete --force '${self.input.instance}' || true"
    on_failure = continue
  }
}

# Address on the socket_vmnet lab network (reachable from the Mac and from the other VMs) + the Lima login user.
data "external" "vm" {
  for_each = terraform_data.vm
  program  = ["${path.module}/scripts/vm-facts.sh"]
  query    = { instance = each.value.output.instance }
}

locals {
  hosts = {
    for k, v in local.instances : k => {
      instance  = v.instance
      ip        = data.external.vm[k].result.ip
      lima_user = data.external.vm[k].result.lima_user
      groups    = v.groups
    }
  }
  all_groups = distinct(flatten([for v in var.vms : v.groups]))
  # Ansible group -> sorted member hosts. Known at plan time (unlike the IPs), so tests can check it.
  groups = { for g in local.all_groups : g => sort([for k, v in var.vms : k if contains(v.groups, g)]) }
}

resource "local_file" "inventory" {
  filename        = "${path.module}/../../ansible/inventory/hosts.yml"
  file_permission = "0644"
  content = templatefile("${path.module}/templates/inventory.yml.tftpl", {
    hosts            = local.hosts
    groups           = local.groups
    domain           = var.domain
    private_key_path = abspath(var.ssh_private_key_path)
  })
}
