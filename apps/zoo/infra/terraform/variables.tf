variable "name_prefix" {
  description = "Prefix for Lima instance names (zoo-dns, zoo-web1, ...)."
  type        = string
  default     = "zoo"
}

variable "domain" {
  description = "Private DNS zone served by the dns VM."
  type        = string
  default     = "zoo.lab"
}

variable "image_path" {
  description = "Local CentOS Stream 9 aarch64 GenericCloud qcow2 (downloaded once by `make image`)."
  type        = string
}

variable "vmnet_socket" {
  description = "Unix socket of the socket_vmnet service the VMs' lab NIC connects to (ADR 0016)."
  type        = string
  default     = "/opt/homebrew/var/run/socket_vmnet"
}

variable "ssh_public_key_path" {
  description = "Public key installed for the zooadmin automation user (Ansible)."
  type        = string
}

variable "ssh_private_key_path" {
  description = "Matching private key, written into the Ansible inventory."
  type        = string
}

variable "vms" {
  description = <<-EOT
    One entry per VM; the key is the hostname (<key>.zoo.lab). Hosts are numbered (mysql1) so they
    never collide with Ansible group / service names (mysql.zoo.lab is a CNAME to mysql1). `groups` are Ansible groups (= roles placed on the VM); a VM may carry several
    groups to save RAM (see compact.tfvars). Memory/disk use Lima syntax ("1GiB", "1536MiB").
  EOT
  type = map(object({
    groups = list(string)
    cpus   = number
    memory = string
    disk   = string
  }))
  default = {
    dns1           = { groups = ["dns"], cpus = 1, memory = "512MiB", disk = "10GiB" }
    lb1            = { groups = ["lb"], cpus = 1, memory = "512MiB", disk = "10GiB" }
    valkey1        = { groups = ["valkey"], cpus = 1, memory = "768MiB", disk = "10GiB" }
    web1           = { groups = ["tomcat"], cpus = 2, memory = "1536MiB", disk = "10GiB" }
    web2           = { groups = ["tomcat"], cpus = 2, memory = "1536MiB", disk = "10GiB" }
    kafka1         = { groups = ["kafka"], cpus = 2, memory = "1536MiB", disk = "10GiB" }
    mysql1         = { groups = ["mysql"], cpus = 2, memory = "1536MiB", disk = "10GiB" }
    prometheus1    = { groups = ["prometheus"], cpus = 1, memory = "1GiB", disk = "10GiB" }
    grafana1       = { groups = ["grafana"], cpus = 1, memory = "768MiB", disk = "10GiB" }
    elasticsearch1 = { groups = ["elasticsearch"], cpus = 2, memory = "2560MiB", disk = "14GiB" }
    kibana1        = { groups = ["kibana"], cpus = 1, memory = "1536MiB", disk = "10GiB" }
  }

  # The CentOS Stream 9 GenericCloud image has a 10 GiB virtual disk and Lima can't shrink it.
  validation {
    condition     = alltrue([for v in values(var.vms) : can(regex("^[0-9]+GiB$", v.disk)) && tonumber(trimsuffix(v.disk, "GiB")) >= 10])
    error_message = "Each VM's disk must be written as <n>GiB with n >= 10 (the base image is 10 GiB and can't be shrunk)."
  }
}
