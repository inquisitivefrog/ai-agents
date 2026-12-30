output "hosts" {
  description = "VM name -> vzNAT IP."
  value       = { for k, v in local.hosts : k => v.ip }
}
