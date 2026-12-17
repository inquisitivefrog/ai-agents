# Zoo lab documentation

The zoo lab is a small but realistic deployed system on local VMs. The SRE/SE agent examples in this
repository run against it. Its documentation:

| Document | What it covers |
|---|---|
| [architecture.md](architecture.md) | VMs, services, ports, request and event flows |
| [api.md](api.md) | REST API (CRUDS per exhibit, animal-type popularity), with curl examples |
| [operations.md](operations.md) | Bring-up, deploy, load, teardown, troubleshooting, failure injection |
| [decisions/](decisions/README.md) | Architecture Decision Records: why each choice was made |
| [images/zoo-map.svg](images/zoo-map.svg) | The generated zoo map (the app also serves it live) |

![Zoo map](images/zoo-map.svg)
