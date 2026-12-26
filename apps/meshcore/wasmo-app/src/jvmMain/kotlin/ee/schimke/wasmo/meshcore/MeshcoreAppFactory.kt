package ee.schimke.wasmo.meshcore

import ee.schimke.meshcore.wasmo.MeshcoreBackend
import wasmo.app.WasmoAppFactory
import wit.wasmo.platform.v0_1_0.Wasmo

/** Runs MeshCore's own backend, which needs nothing beyond what upstream Wasmo offers apps. */
class MeshcoreAppFactory : WasmoAppFactory {
  override suspend fun create(host: Wasmo.Host): Wasmo.Guest = MeshcoreBackend(host)
}
