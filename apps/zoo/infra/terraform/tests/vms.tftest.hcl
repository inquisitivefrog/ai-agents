# Unit tests for the VM layer, default 11-VM layout.
# Safe to run anywhere, including CI, because every run is `command = plan`:
# - plan never runs provisioners, so no limactl call and no VM is touched;
# - plan never writes files, so no Lima YAML or inventory is created.
# Never switch a run to `command = apply`: Terraform runs local-exec provisioners even for overridden
# or mocked resources, so an apply here would create real VMs and its teardown would delete them.
# The lab IPs come from vm-facts.sh after the VMs exist, so they are unknown at plan time; the
# tests check everything that is known: Lima configs, group membership, host names, validation.
# Compare lists with tolist([...]): sort() returns a list, [..] is a tuple, and list == tuple is false.
# Run: terraform -chdir=infra/terraform test -filter=tests/vms.tftest.hcl

variables {
  image_path           = "tests/fixtures/image.qcow2"
  ssh_public_key_path  = "tests/fixtures/test_ed25519.pub"
  ssh_private_key_path = "tests/fixtures/test_ed25519"
}

run "default_layout_has_11_vms" {
  command = plan

  assert {
    condition     = length(local_file.lima_config) == 11
    error_message = "Expected 11 Lima configs, got ${length(local_file.lima_config)}."
  }

  assert {
    condition     = local_file.lima_config["web1"].filename == "./.generated/zoo-web1.yaml"
    error_message = "Lima configs must be named zoo-<host>.yaml under .generated/."
  }

  assert {
    condition     = toset(keys(output.hosts)) == toset(keys(var.vms))
    error_message = "output.hosts must list every VM."
  }
}

run "lima_config_is_isolated_vz_on_socket_vmnet" {
  command = plan

  assert {
    condition = alltrue([
      strcontains(local_file.lima_config["web1"].content, "vmType: vz"),
      strcontains(local_file.lima_config["web1"].content, "cpus: 2"),
      strcontains(local_file.lima_config["web1"].content, "memory: \"1536MiB\""),
      strcontains(local_file.lima_config["web1"].content, "- socket: \"/opt/homebrew/var/run/socket_vmnet\""),
      !strcontains(local_file.lima_config["web1"].content, "vzNAT: true"),
      strcontains(local_file.lima_config["web1"].content, "mounts: []"),
      strcontains(local_file.lima_config["web1"].content, "loadDotSSHPubKeys: false"),
    ])
    error_message = "web1's Lima config lost vz, its size, the socket_vmnet network (or got vzNAT back), or its isolation settings."
  }

  assert {
    condition     = strcontains(local_file.lima_config["elasticsearch1"].content, "disk: \"14GiB\"")
    error_message = "elasticsearch1 should get its larger 14GiB disk."
  }

  assert {
    condition     = strcontains(local_file.lima_config["dns1"].content, trimspace(file("tests/fixtures/test_ed25519.pub")))
    error_message = "The zooadmin public key must be installed by the provision script."
  }
}

run "inventory_groups" {
  command = plan

  assert {
    condition     = local.groups["tomcat"] == tolist(["web1", "web2"])
    error_message = "The tomcat group must be exactly web1 and web2, got ${jsonencode(local.groups["tomcat"])}."
  }

  assert {
    condition     = length(local.groups) == 10 && alltrue([for g, members in local.groups : length(members) == 1 if g != "tomcat"])
    error_message = "Default layout: 10 groups (web1 and web2 share tomcat), one host each except tomcat."
  }
}

run "rejects_disk_smaller_than_base_image" {
  command = plan
  variables {
    vms = { web1 = { groups = ["tomcat"], cpus = 1, memory = "512MiB", disk = "8GiB" } }
  }
  expect_failures = [var.vms]
}

run "rejects_disk_not_in_gib" {
  command = plan
  variables {
    vms = { web1 = { groups = ["tomcat"], cpus = 1, memory = "512MiB", disk = "10240MiB" } }
  }
  expect_failures = [var.vms]
}
