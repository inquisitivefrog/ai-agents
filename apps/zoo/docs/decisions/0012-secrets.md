# 0012 - Lab-default secrets in group_vars, Ansible Vault for anything real

**Status:** Accepted

## Decision
- The lab's credentials (MySQL root, app and exporter users, Redis `requirepass`, Grafana admin) have
  obvious **lab defaults** in `ansible/group_vars/all/main.yml`. The lab then comes up with no setup, and
  the agent examples can find credentials where an operator would.
- To use real secrets, create `ansible/group_vars/all/vault.yml` (already in `.gitignore`):
  `ansible-vault create ansible/group_vars/all/vault.yml`. Redefine the same variable names there, and
  run Ansible with `--ask-vault-pass` (for example `make configure ARGS=--ask-vault-pass`). Ansible
  loads the vault file after `main.yml`, so its values take precedence.
- Secret files on the VMs are readable only by the service that needs them:
  `/opt/zoo/config/application.properties` (0640 root:tomcat), `/etc/default/<exporter>` (0600),
  `/etc/mysqld_exporter.cnf` (0600) and `/root/.my.cnf` (0600). Tasks that handle passwords use `no_log`.
- The SSH key for `zooadmin` is generated per machine (`make keys`) into `infra/.ssh/`, which is
  git-ignored. Terraform only reads the *public* key; the private key is only referenced by path in the
  inventory, so it never enters Terraform state.

## Consequences
- The lab-default values are public, in this repository. Never reuse them, and never expose the lab
  network beyond the Mac.
