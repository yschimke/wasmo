# Apps this server runs

Upstream can't run an archive's `app.wasm` yet, so it registers its own Journal app as a
`WasmoAppFactory` in `ServiceBindings`. This fork registers three more the same way, each compiled
from a pinned commit of the app's own repository:

| Install name | Source | Submodule |
| --- | --- | --- |
| `terrazzo` | [homeassistant-remotecompose/wasmo-backend](https://github.com/yschimke/homeassistant-remotecompose/tree/main/wasmo-backend) | `submodules/homeassistant-remotecompose` |
| `cadence` | [cadence/wasmo-backend](https://github.com/yschimke/cadence/tree/main/wasmo-backend) | `submodules/cadence` |
| `meshcore` | [meshcore-mobile/wasmo-backend](https://github.com/yschimke/meshcore-mobile/tree/main/wasmo-backend) | `submodules/meshcore-mobile` |

`WASMO_SERVICE_APPS` must list a name before it runs. Any other name listed there gets the
[shared service](services/README.md).

## Hooks beyond upstream

The apps compile against unmodified upstream Wasmo. What they need beyond it is an interface in the
app's own code, and the `*AppFactory` here fills it in. As upstream delivers its
[plans](https://github.com/wasmcomputercompany/wasmo/tree/main/docs/platform/plans), each one goes:

| Hook here | Upstream's published plan | When upstream has it |
| --- | --- | --- |
| Compiling the app into the server | `app.wasm`, being built in milestone 3 | The archive carries the same source, which already compiles for `wasmWasi`. Delete the module and the submodule |
| `Vault`, encryption with `WASMO_SESSION_KEYS` | [Secrets vault](https://github.com/wasmcomputercompany/wasmo/blob/main/docs/platform/plans/secrets_vault.md), a key-value store with authenticated encryption. No interface yet | Keep the value there and use its key as the sealed text. Sign-ins sealed here need one last read with these keys |
| `publicHttps`, no redirects or private addresses | [Outbound HTTP calls](https://github.com/wasmcomputercompany/wasmo/blob/main/docs/platform/plans/outbound_http_calls.md), which says nothing on limits | Use the host's own service only if it has the same limits |
| `applicationUrl`, for Terrazzo | None found | |
| `beforeRemove`, called when the owner removes the app | None found. Only `afterInstall` exists | |

## Taking a newer version of an app

After cloning, run `git submodule update --init --depth 1`. Then, for Cadence for example:

```
git -C submodules/cadence fetch --depth 1 origin main
git -C submodules/cadence checkout FETCH_HEAD
./gradlew :apps:cadence:wasmo-app:jvmTest :os:server:wiring:compileKotlinJvm -x copyJsResources
git add submodules/cadence
```

New app features belong in the app's own repository, not here.
