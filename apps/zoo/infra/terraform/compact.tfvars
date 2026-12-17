# Fewer, larger VMs (8 instead of 11): ~2.5 GiB less RAM and ~5 GB less disk.
# Usage: make infra TF_VARS=compact.tfvars
vms = {
  dns1        = { groups = ["dns"], cpus = 1, memory = "512MiB", disk = "10GiB" }
  lb1         = { groups = ["lb"], cpus = 1, memory = "512MiB", disk = "10GiB" }
  valkey1     = { groups = ["valkey"], cpus = 1, memory = "768MiB", disk = "10GiB" }
  web1        = { groups = ["tomcat"], cpus = 2, memory = "1536MiB", disk = "10GiB" }
  web2        = { groups = ["tomcat"], cpus = 2, memory = "1536MiB", disk = "10GiB" }
  data1       = { groups = ["mysql", "kafka"], cpus = 2, memory = "2560MiB", disk = "14GiB" }
  monitoring1 = { groups = ["prometheus", "grafana"], cpus = 2, memory = "1536MiB", disk = "12GiB" }
  logging1    = { groups = ["elasticsearch", "kibana"], cpus = 2, memory = "3584MiB", disk = "16GiB" }
}
