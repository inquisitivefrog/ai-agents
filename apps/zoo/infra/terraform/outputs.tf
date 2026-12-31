output "hosts" {
  description = "VM name -> lab network (socket_vmnet) IP."
  value       = { for k, v in local.hosts : k => v.ip }
}
