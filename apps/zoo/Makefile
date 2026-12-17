# Zoo lab: local VMs (Lima + Terraform), configuration (Ansible), app (Maven), load (JMeter).
# `make help` lists targets. Typical first run:  make check && make up && make load
SHELL := /bin/bash
.DEFAULT_GOAL := help

ROOT        := $(abspath $(dir $(lastword $(MAKEFILE_LIST))))
TF_DIR      := $(ROOT)/infra/terraform
ANSIBLE_DIR := $(ROOT)/ansible
SSH_DIR     := $(ROOT)/infra/.ssh
SSH_KEY     := $(SSH_DIR)/zoo_ed25519
IMAGE_URL   := https://cloud.centos.org/centos/9-stream/aarch64/images/CentOS-Stream-GenericCloud-9-latest.aarch64.qcow2
IMAGE       := $(HOME)/.cache/zoo-lab/$(notdir $(IMAGE_URL))

TF_VARS ?=
TF_ARGS  = -var image_path=$(IMAGE) -var ssh_public_key_path=$(SSH_KEY).pub -var ssh_private_key_path=$(SSH_KEY) \
           $(if $(TF_VARS),-var-file=$(TF_VARS))

DURATION ?= 600
TICKETS  ?=
KEEPERS  ?= 3
RESULTS  := $(ROOT)/loadtest/results/$(shell date +%Y%m%d-%H%M%S)

tf_out = $(shell terraform -chdir=$(TF_DIR) output -raw $(1) 2>/dev/null)

.PHONY: help prereqs check keys image plan infra collections configure build deploy up load status urls host-dns down map seed

help: ## List targets
	@grep -hE '^[a-zA-Z%_-]+:.*## ' $(MAKEFILE_LIST) | awk -F':.*## ' '{printf "  \033[36m%-12s\033[0m %s\n", $$1, $$2}'

prereqs: ## Install missing host tools with Homebrew (lima, ansible)
	@command -v limactl >/dev/null || brew install lima
	@command -v ansible-playbook >/dev/null || brew install ansible

check: ## Preflight: tools, RAM, free disk
	@$(ROOT)/scripts/preflight.sh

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

plan: keys image ## Terraform plan (TF_VARS=compact.tfvars for the 8-VM layout)
	terraform -chdir=$(TF_DIR) init -input=false >/dev/null
	terraform -chdir=$(TF_DIR) plan -input=false $(TF_ARGS)

infra: keys image ## Create/start VMs and write ansible/inventory/hosts.yml
	terraform -chdir=$(TF_DIR) init -input=false >/dev/null
	terraform -chdir=$(TF_DIR) apply -input=false -auto-approve -parallelism=4 $(TF_ARGS)

collections:
	@cd $(ANSIBLE_DIR) && ansible-galaxy collection install -r requirements.yml -p .collections >/dev/null

configure: collections ## Configure every VM (ansible/site.yml); ARGS="--limit web1" to narrow
	cd $(ANSIBLE_DIR) && ansible-playbook site.yml $(ARGS)

build: ## Build and test the WAR (app/target/zoo.war)
	cd $(ROOT)/app && mvn -B -q verify

deploy: build collections ## Build, then rolling-deploy the WAR (one Tomcat at a time)
	cd $(ANSIBLE_DIR) && ansible-playbook deploy-app.yml $(ARGS)

up: infra build configure urls ## Everything: VMs + configuration + app

load: ## JMeter: one zoo day in DURATION s (600) with 400-600 tickets (TICKETS=n fixes it); report in loadtest/results/
	@lb=$(call tf_out,lb_ip); [ -n "$$lb" ] || { echo "no lb_ip - run make infra"; exit 1; }; \
	mkdir -p $(RESULTS) && cd $(RESULTS) && \
	jmeter -n -t $(ROOT)/loadtest/zoo-load.jmx -Jhost=$$lb -Jduration=$(DURATION) $(if $(TICKETS),-Jtickets_per_day=$(TICKETS)) \
	  -Jkeepers=$(KEEPERS) -l results.jtl -j jmeter.log -e -o report && \
	echo "report: $(RESULTS)/report/index.html"

status: ## VM state + health of the app through HAProxy
	@limactl list | awk 'NR==1 || /^zoo-/'
	@lb=$(call tf_out,lb_ip); [ -z "$$lb" ] || { \
	  printf 'zoo readiness via HAProxy: '; curl -s -m 3 -o /dev/null -w '%{http_code}\n' http://$$lb/zoo/actuator/health/readiness; }

urls: ## Entry points reachable from the Mac
	@terraform -chdir=$(TF_DIR) output urls

ssh-%: ## SSH to a VM as zooadmin, e.g. make ssh-web1
	@ip=$$(terraform -chdir=$(TF_DIR) output -json hosts | python3 -c 'import json,sys; print(json.load(sys.stdin)["$*"])'); \
	ssh -i $(SSH_KEY) -o UserKnownHostsFile=$(SSH_DIR)/known_hosts -o StrictHostKeyChecking=accept-new zooadmin@$$ip

host-dns: ## (sudo) Let the Mac resolve *.zoo.lab via the dns VM (/etc/resolver/zoo.lab)
	@dns=$(call tf_out,dns_ip); [ -n "$$dns" ] || { echo "no dns_ip - run make infra"; exit 1; }; \
	sudo mkdir -p /etc/resolver && printf 'nameserver %s\n' $$dns | sudo tee /etc/resolver/zoo.lab

down: ## Destroy all zoo VMs (keeps the cached image and SSH key)
	terraform -chdir=$(TF_DIR) destroy -input=false -auto-approve $(TF_ARGS)
	rm -f $(SSH_DIR)/known_hosts $(ANSIBLE_DIR)/inventory/hosts.yml
	rm -rf $(ANSIBLE_DIR)/.cache/facts

map: ## Regenerate docs/images/zoo-map*.svg from the seeded exhibits
	cd $(ROOT)/app && mvn -B -q test -Dtest=ZooMapDocsTest -Dzoo.docs.out=$(ROOT)/docs/images

seed: ## Regenerate the DB seed (V2 migration) from catalog/exhibits.csv - before the first deploy only
	python3 $(ROOT)/scripts/gen-seed.py
