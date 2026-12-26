# Terrazzo's backend

Terrazzo's server side (settings, and one Home Assistant sign-in for an owner's devices) is
[`wasmo-backend/`](https://github.com/yschimke/homeassistant-remotecompose/tree/main/wasmo-backend)
in its own repository, written against upstream Wasmo's interfaces only. Wasmo can't run app code
from an archive yet, so this module compiles those sources into the server from the commit that
`submodules/homeassistant-remotecompose` is pinned to. `WASMO_SERVICE_APPS` must list `terrazzo`,
and it serves the install of that name.

`TerrazzoAppFactory` is all this fork adds: the web requests limited to public addresses, install
URL, encryption keys and removal hook that upstream doesn't offer apps yet. Delete this module and
the submodule once upstream runs `app.wasm` and offers those.

After cloning, run `git submodule update --init --depth 1`. To take a newer Terrazzo:

```
git -C submodules/homeassistant-remotecompose fetch --depth 1 origin main
git -C submodules/homeassistant-remotecompose checkout FETCH_HEAD
./gradlew :apps:terrazzo:wasmo-app:jvmTest :os:server:wiring:compileKotlinJvm -x copyJsResources
git add submodules/homeassistant-remotecompose
```

New app features belong in the app's own repository, not here.
