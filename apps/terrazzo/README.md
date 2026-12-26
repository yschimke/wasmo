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

See [Apps this server runs](../README.md) for these hooks and for taking a newer Terrazzo.
