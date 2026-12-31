# Zoo lab: local VMs on Apple Silicon (Lima, driven by Terraform), configured by Ansible.
# `make help` lists targets. Typical first run:  make check && make up && make status
SHELL := /bin/bash
.DEFAULT_GOAL := help

ROOT        := $(abspath $(dir $(lastword $(MAKEFILE_LIST))))
REPO        := $(abspath $(ROOT)/../..)
# Homebrew no longer packages TFLint, so prereqs builds it with go install (Go checks the module hash
# against its public checksum database), at the version listed in TOOLS.md.
TFLINT_VERSION := v$(shell $(ROOT)/scripts/tool-versions.sh get tflint)
TF_DIR      := $(ROOT)/infra/terraform
ANSIBLE_DIR := $(ROOT)/ansible
SSH_DIR     := $(ROOT)/infra/.ssh
SSH_KEY     := $(SSH_DIR)/zoo_ed25519
IMAGE_URL   := https://cloud.centos.org/centos/9-stream/aarch64/images/CentOS-Stream-GenericCloud-9-latest.aarch64.qcow2
IMAGE       := $(HOME)/.cache/zoo-lab/$(notdir $(IMAGE_URL))

TF_VARS ?=
TF_PLAN := $(TF_DIR)/tfplan
TF      := terraform -chdir=$(TF_DIR)
# -lockfile=readonly: fail instead of silently changing the committed provider lock file.
TF_INIT := $(TF) init -backend=false -input=false -lockfile=readonly >/dev/null
TF_ARGS  = -var image_path=$(IMAGE) -var ssh_public_key_path=$(SSH_KEY).pub -var ssh_private_key_path=$(SSH_KEY) \
           $(if $(TF_VARS),-var-file=$(TF_VARS))

.PHONY: help prereqs check lint test scan eol keys image start stop plan apply infra collections configure up status host-dns down

help: ## List targets
	@grep -hE '^[a-zA-Z%_-]+:.*## ' $(MAKEFILE_LIST) | awk -F':.*## ' '{printf "  \033[36m%-12s\033[0m %s\n", $$1, $$2}'

prereqs: ## Install missing host tools: Homebrew (lima, socket_vmnet, ansible, ansible-lint, shellcheck, actionlint, trivy), go install (tflint)
	@command -v limactl >/dev/null || brew install lima
	@[ -x /opt/homebrew/opt/socket_vmnet/bin/socket_vmnet ] || brew install socket_vmnet
	@[ -S /opt/homebrew/var/run/socket_vmnet ] || echo "socket_vmnet isn't running: sudo brew services start socket_vmnet (runs as root; see docs/decisions/0016)"
	@command -v ansible-playbook >/dev/null || brew install ansible
	@command -v ansible-lint >/dev/null || brew install ansible-lint
	@command -v go >/dev/null || brew install go
	@command -v tflint >/dev/null || go install github.com/terraform-linters/tflint@$(TFLINT_VERSION)
	@command -v shellcheck >/dev/null || brew install shellcheck
	@command -v actionlint >/dev/null || brew install actionlint
	@command -v trivy >/dev/null || brew install trivy

check: ## Preflight: tools and their versions (TOOLS.md), RAM, free disk
	@$(ROOT)/scripts/preflight.sh

# lint and test are exactly what CI runs (.github/workflows/checks.yml calls them), so a green
# `make lint test` on the Mac means a green CI. Neither needs Lima or touches a VM.
lint: collections ## Static checks: terraform fmt + validate, tflint, shellcheck, pins match TOOLS.md, ansible-lint, actionlint
	$(TF) fmt -check -recursive -diff
	$(TF_INIT)
	$(TF) validate
	cd $(TF_DIR) && tflint --init >/dev/null && tflint --format compact
	shellcheck $(ROOT)/scripts/*.sh $(TF_DIR)/scripts/*.sh
	$(ROOT)/scripts/tool-versions.sh pins
	python3 -m py_compile $(ROOT)/scripts/*.py
	cd $(ANSIBLE_DIR) && ansible-lint
	cd $(REPO) && actionlint

test: ## Unit tests: plan-only Terraform tests (layouts, generated YAML parses), default and compact
	$(TF_INIT)
	$(TF) test -filter=tests/vms.tftest.hcl -filter=tests/yaml.tftest.hcl
	$(TF) test -filter=tests/compact.tftest.hcl -filter=tests/yaml.tftest.hcl -var-file=compact.tfvars

# Loss of support only (end of life, archived repo, dropped by Homebrew), never "newer version available".
# Uses your gh login, if any, for GitHub's API (60 anonymous requests an hour would be enough today, barely).
EOL_WARN_DAYS ?= 180
eol: ## Lifecycle report: anything in TOOLS.md losing support within EOL_WARN_DAYS (180)
	GITHUB_TOKEN=$${GITHUB_TOKEN:-$$(gh auth token 2>/dev/null)} python3 $(ROOT)/scripts/eol.py --warn-days $(EOL_WARN_DAYS)

# The same Trivy scan ci-main runs after a merge to main, so you can see its result before pushing.
# CI pins the Trivy version in .github/workflows/ci-main.yml; a different local version can disagree.
# Trivy ignores .gitignore, so the skips below are the git-ignored folders CI never has: your SSH key
# (a real private key, which Trivy rightly flags), Terraform's provider cache and the Ansible caches
# and third-party collections.
SCAN_SKIP := infra/.ssh,infra/terraform/.terraform,ansible/.cache,ansible/.collections
scan: ## Security scan (Trivy): IaC misconfigurations + leaked secrets, HIGH/CRITICAL fail
	@trivy --version | head -1
	cd $(ROOT) && trivy fs --scanners misconfig,secret --severity HIGH,CRITICAL --exit-code 1 --skip-dirs $(SCAN_SKIP) .

keys: $(SSH_KEY) ## SSH key for the zooadmin automation user
$(SSH_KEY):
	@mkdir -p $(SSH_DIR) && chmod 700 $(SSH_DIR)
	ssh-keygen -q -t ed25519 -N '' -C zoo-lab-automation -f $@

image: $(IMAGE) ## Download + verify the CentOS Stream 9 aarch64 cloud image (once)
$(IMAGE):
	@mkdir -p $(dir $@)
	curl -fL --progress-bar -o $@.part $(IMAGE_URL)
	@expected=$$(curl -fsSL $(IMAGE_URL).SHA256SUM | awk '/^SHA256/{print $$NF}'); \
	  actual=$$(shasum -a 256 $@.part | awk '{print $$1}'); \
	  [ "$$expected" = "$$actual" ] || { echo "checksum mismatch: $$actual != $$expected"; exit 1; }
	mv $@.part $@

# Terraform starts a VM only when it creates it, so VMs stopped since (reboot, `make stop`) are started here.
# `make infra` runs this first; `make plan` does not (a plan changes nothing), so run it yourself before a plan.
start: ## Start any stopped zoo-* VMs
	@limactl list --format '{{.Name}} {{.Status}}' | awk '$$1 ~ /^zoo-/ && $$2 == "Stopped" {print $$1}' \
	  | xargs -n1 -P4 limactl start --tty=false

stop: ## Stop all running zoo-* VMs (frees their RAM; disks are kept)
	@limactl list --format '{{.Name}} {{.Status}}' | awk '$$1 ~ /^zoo-/ && $$2 == "Running" {print $$1}' \
	  | xargs -n1 -P4 limactl stop

# Saved-plan workflow: `make plan` writes infra/terraform/tfplan, you review it, `make apply` applies exactly
# that plan (Terraform refuses it if the state changed since). `make infra` = start + plan + apply in one step.
plan: keys image ## Terraform plan, saved to infra/terraform/tfplan (TF_VARS=compact.tfvars for 8 VMs)
	terraform -chdir=$(TF_DIR) init -input=false >/dev/null
	terraform -chdir=$(TF_DIR) plan -input=false -out=$(TF_PLAN) $(TF_ARGS)

apply: ## Apply the plan saved by `make plan`, then delete it
	@[ -f $(TF_PLAN) ] || { echo "no saved plan - run make plan first"; exit 1; }
	terraform -chdir=$(TF_DIR) apply -input=false -parallelism=4 $(TF_PLAN)
	rm -f $(TF_PLAN)

infra: keys image start ## Create/start VMs and write ansible/inventory/hosts.yml
	terraform -chdir=$(TF_DIR) init -input=false >/dev/null
	terraform -chdir=$(TF_DIR) apply -input=false -auto-approve -parallelism=4 $(TF_ARGS)
	rm -f $(TF_PLAN)

# Ansible collections go into ansible/.collections (git-ignored), not your user-wide ~/.ansible.
collections: ## Install the Ansible collections in ansible/requirements.yml
	@cd $(ANSIBLE_DIR) && ansible-galaxy collection install -r requirements.yml -p .collections >/dev/null

configure: collections ## Configure every VM (ansible/site.yml); ARGS="--limit web1" to narrow
	cd $(ANSIBLE_DIR) && ansible-playbook site.yml $(ARGS)

up: infra configure ## Everything so far: VMs, then configuration

status: ## VM state and IPs
	@limactl list | awk 'NR==1 || /^zoo-/'
	@terraform -chdir=$(TF_DIR) output hosts 2>/dev/null || true

ssh-%: ## SSH to a VM as zooadmin, e.g. make ssh-web1
	@ip=$$(terraform -chdir=$(TF_DIR) output -json hosts | python3 -c 'import json,sys; print(json.load(sys.stdin)["$*"])'); \
	ssh -i $(SSH_KEY) -o UserKnownHostsFile=$(SSH_DIR)/known_hosts -o StrictHostKeyChecking=accept-new zooadmin@$$ip

host-dns: ## (sudo) Let the Mac resolve *.zoo.lab via the dns VM (/etc/resolver/zoo.lab)
	@dns=$$(terraform -chdir=$(TF_DIR) output -json hosts | python3 -c 'import json,sys; print(json.load(sys.stdin).get("dns1", ""))' 2>/dev/null); \
	[ -n "$$dns" ] || { echo "no dns1 VM - run make infra"; exit 1; }; \
	sudo mkdir -p /etc/resolver && printf 'nameserver %s\n' "$$dns" | sudo tee /etc/resolver/zoo.lab

down: ## Destroy all zoo VMs (keeps the cached image and SSH key)
	terraform -chdir=$(TF_DIR) destroy -input=false -auto-approve $(TF_ARGS)
	rm -f $(SSH_DIR)/known_hosts $(TF_PLAN) $(ANSIBLE_DIR)/inventory/hosts.yml
	rm -rf $(ANSIBLE_DIR)/.cache/facts
