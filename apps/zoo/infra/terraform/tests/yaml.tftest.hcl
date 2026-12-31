# Parses every YAML file Terraform generates, so a template edit that breaks indentation or quoting
# fails here instead of in `limactl start` or `make configure`. Plan-only, like every test here
# (see vms.tftest.hcl for why never `command = apply`). Default 11-VM layout.
#
# The Lima configs are fully known at plan time, so the real local_file contents are parsed.
# The inventory is not: it holds each VM's lab IP and Lima user, which vm-facts.sh reads from the
# running VM after apply. Overriding data.external.vm doesn't help, because Terraform defers reading a
# data source until apply while a resource it depends on (terraform_data.vm) is still being created.
# So the inventory test renders the same template with the real groups and fixed IPs. Keep its
# arguments in step with local_file.inventory in main.tf.
# Run: terraform -chdir=infra/terraform test -filter=tests/yaml.tftest.hcl

variables {
  image_path           = "tests/fixtures/image.qcow2"
  ssh_public_key_path  = "tests/fixtures/test_ed25519.pub"
  ssh_private_key_path = "tests/fixtures/test_ed25519"
}

run "lima_configs_are_valid_yaml" {
  command = plan

  assert {
    condition = alltrue([for k, f in local_file.lima_config : (
      yamldecode(f.content).vmType == "vz" &&
      yamldecode(f.content).cpus == var.vms[k].cpus &&
      yamldecode(f.content).memory == var.vms[k].memory &&
      yamldecode(f.content).disk == var.vms[k].disk &&
      yamldecode(f.content).networks == [{ socket = var.vmnet_socket }] &&
      length(yamldecode(f.content).mounts) == 0 &&
      startswith(yamldecode(f.content).provision[0].script, "#!/bin/bash\n")
    )])
    error_message = "Every Lima config must parse as YAML with vz, its own cpus/memory/disk, one socket_vmnet network, no mounts and the provision script."
  }
}

run "inventory_template_renders_valid_yaml" {
  command = plan

  # `for inv in [ ... ]` parses the rendered inventory once and names it inv. Same arguments as
  # local_file.inventory in main.tf (groups is the real local.groups), with test values for the
  # apply-time facts: ip and lima_user.
  assert {
    condition = alltrue([for inv in [yamldecode(templatefile("templates/inventory.yml.tftpl", {
      hosts = { for k, v in var.vms : k => {
        instance = "zoo-${k}", ip = "192.168.105.10", lima_user = "tester", groups = v.groups
      } }
      groups           = local.groups
      domain           = var.domain
      private_key_path = "/keys/zoo_ed25519"
      }))] : alltrue(concat(
      [toset(keys(inv.all.hosts)) == toset(keys(var.vms))],
      [for g, members in local.groups : toset(keys(inv.all.children[g].hosts)) == toset(members)],
      [
        inv.all.hosts["web1"].ansible_host == "192.168.105.10",
        inv.all.hosts["web1"].lima_user == "tester",
        inv.all.hosts["web1"].lima_instance == "zoo-web1",
        inv.all.vars.ansible_user == "zooadmin",
        inv.all.vars.zoo_domain == var.domain,
      ],
    ))])
    error_message = "The inventory must parse as YAML: every VM under all.hosts, every group with exactly its local.groups members, host and group vars as values."
  }
}
