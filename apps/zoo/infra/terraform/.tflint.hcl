# TFLint settings for the zoo VM layer. `make lint` (and CI) run tflint in this directory.
#
# preset = "all" turns on every rule of the bundled Terraform ruleset, not just the "recommended" subset
# TFLint uses without a config file: also documented and typed variables and outputs, snake_case names
# and the standard file layout (variables.tf, outputs.tf, versions.tf). There is no provider plugin
# to add: hashicorp/local and hashicorp/external have none (plugins exist for AWS, Azure and Google).
config {
  call_module_type = "local"
}

plugin "terraform" {
  enabled = true
  preset  = "all"
}
