# ai-agents
using AI Agents effectively as an SRE and SE

## Branches and CI

One engineer, two long-lived branches:

```
feature/* --PR--> develop --PR--> main
             ci-develop      ci-develop, then ci-main after the merge
```

| Workflow | When | What |
|---|---|---|
| [`ci-develop`](.github/workflows/ci-develop.yml) | Every PR into `develop` or `main`, every push to `develop` | The shared suite in [`checks.yml`](.github/workflows/checks.yml): `make lint` (Terraform fmt/validate, tflint, shellcheck, ansible-lint, actionlint), `make test` (Terraform unit tests, generated YAML parses), Makefile dry runs. Required to merge. |
| [`ci-main`](.github/workflows/ci-main.yml) | Every push to `main` (after the merge) | The same suite on the merged result, plus a Trivy scan for IaC misconfigurations and leaked secrets (`make -C apps/zoo scan` runs it locally) |
| [`lifecycle`](.github/workflows/lifecycle.yml) | Monthly, and on demand | `make eol`: anything in [`TOOLS.md`](apps/zoo/TOOLS.md) losing support. Keeps one `lifecycle` issue up to date instead of opening new ones |

Run the same checks locally before pushing: `make -C apps/zoo lint test` (`make prereqs` installs the
linters; [`apps/zoo/TOOLS.md`](apps/zoo/TOOLS.md) lists every tool version, and `make lint` fails if CI's pins differ from it). GitHub's hosted runners can't start Lima VMs, so creating the VMs (`make infra`) is tested by hand before
merging; see [`apps/zoo/infra/README.md`](apps/zoo/infra/README.md).
