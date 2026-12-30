# Unit tests for the compact 8-VM layout, taken from the real compact.tfvars (so mistakes there are caught).
# Safe to run anywhere, including CI, because every run is `command = plan`:
# - plan never runs provisioners, so no limactl call and no VM is touched;
# - plan never writes files, so no Lima YAML or inventory is created.
# Never switch a run to `command = apply`: Terraform runs local-exec provisioners even for overridden
# or mocked resources, so an apply here would create real VMs and its teardown would delete them.
# The vzNAT IPs come from vm-facts.sh after the VMs exist, so they are unknown at plan time; the
# tests check everything that is known: Lima configs, group membership, host names, validation.
# Compare lists with tolist([...]): sort() returns a list, [..] is a tuple, and list == tuple is false.
# Run: terraform -chdir=infra/terraform test -filter=tests/compact.tftest.hcl -var-file=compact.tfvars

variables {
  image_path           = "tests/fixtures/image.qcow2"
  ssh_public_key_path  = "tests/fixtures/test_ed25519.pub"
  ssh_private_key_path = "tests/fixtures/test_ed25519"
}

run "compact_layout_has_8_vms" {
  command = plan

  assert {
    condition     = length(local_file.lima_config) == 8
    error_message = "Expected 8 Lima configs (was -var-file=compact.tfvars passed?), got ${length(local_file.lima_config)}."
  }
}

run "compact_layout_colocates_groups" {
  command = plan

  assert {
    condition = alltrue([
      local.groups["mysql"] == tolist(["data1"]), local.groups["kafka"] == tolist(["data1"]),
      local.groups["prometheus"] == tolist(["monitoring1"]), local.groups["grafana"] == tolist(["monitoring1"]),
      local.groups["elasticsearch"] == tolist(["logging1"]), local.groups["kibana"] == tolist(["logging1"]),
      local.groups["tomcat"] == tolist(["web1", "web2"]),
    ])
    error_message = "compact.tfvars must put MySQL+Kafka on data1, Prometheus+Grafana on monitoring1, Elasticsearch+Kibana on logging1. Got ${jsonencode(local.groups)}."
  }
}
