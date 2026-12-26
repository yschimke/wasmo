package ee.schimke.wasmo.terrazzo

import ee.schimke.terrazzo.wasmo.SessionHost
import ee.schimke.terrazzo.wasmo.TerrazzoBackend
import ee.schimke.terrazzo.wasmo.Vault
import ee.schimke.wasmo.services.SessionKeys
import wasmo.app.OwnerServicesHost
import wasmo.app.RemovableApp
import wasmo.app.WasmoAppFactory
import wit.wasmo.platform.v0_1_0.Wasmo

/**
 * Runs Terrazzo's own backend, and gives it what upstream Wasmo doesn't offer apps yet. Without
 * [sessionKeys], public HTTPS or an HTTPS app URL it keeps settings but no Home Assistant sign-in.
 */
class TerrazzoAppFactory(private val sessionKeys: SessionKeys?) : WasmoAppFactory {
  override suspend fun create(host: Wasmo.Host): RemovableApp {
    val backend = TerrazzoBackend(host, (host as? OwnerServicesHost)?.sessionHost())
    return object : RemovableApp, Wasmo.Guest by backend {
      override suspend fun beforeRemove() = backend.beforeRemove()
    }
  }

  private fun OwnerServicesHost.sessionHost(): SessionHost? {
    val keys = sessionKeys ?: return null
    val http = publicHttpsService ?: return null
    val url = applicationUrl?.takeIf { it.startsWith("https://") } ?: return null
    return object : SessionHost {
      override val publicHttps = http
      override val applicationUrl = url
      override val vault = SessionKeysVault(keys)
    }
  }
}

private class SessionKeysVault(private val keys: SessionKeys) : Vault {
  override suspend fun seal(context: String, value: String) = keys.seal(context, value, PURPOSE)

  override suspend fun open(context: String, sealed: String) = keys.open(context, sealed, PURPOSE)

  override suspend fun isCurrent(sealed: String) = keys.isActive(sealed)

  private companion object {
    /** Part of every saved sign-in's encryption: changing it makes them all unreadable. */
    const val PURPOSE = "wasmo-ha-session-v1"
  }
}
