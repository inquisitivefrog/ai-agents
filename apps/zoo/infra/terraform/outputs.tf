output "hosts" {
  description = "VM name -> vzNAT IP."
  value       = { for k, v in local.hosts : k => v.ip }
}

output "lb_ip" {
  value = try([for k, v in local.hosts : v.ip if contains(v.groups, "lb")][0], null)
}

output "dns_ip" {
  value = try([for k, v in local.hosts : v.ip if contains(v.groups, "dns")][0], null)
}

output "urls" {
  description = "Entry points reachable from the Mac (by IP; `make host-dns` enables *.zoo.lab names)."
  value = {
    zoo        = try("http://${[for k, v in local.hosts : v.ip if contains(v.groups, "lb")][0]}/zoo/", null)
    haproxy    = try("http://${[for k, v in local.hosts : v.ip if contains(v.groups, "lb")][0]}:8404/stats", null)
    grafana    = try("http://${[for k, v in local.hosts : v.ip if contains(v.groups, "grafana")][0]}:3000/", null)
    prometheus = try("http://${[for k, v in local.hosts : v.ip if contains(v.groups, "prometheus")][0]}:9090/", null)
    kibana     = try("http://${[for k, v in local.hosts : v.ip if contains(v.groups, "kibana")][0]}:5601/", null)
  }
}
