package wasmo.app

import wit.wasmo.http.v0_1_0.HttpService
import wit.wasmo.platform.v0_1_0.Wasmo

/**
 * What this fork's host offers built-in apps beyond the published platform world. It is a separate
 * interface so that the generated [Wasmo.Host] and its WIT stay exactly as they are upstream.
 */
interface OwnerServicesHost : Wasmo.Host {
  /** Bounded, redirect-free HTTPS to public Internet addresses. */
  val publicHttpsService: HttpService?

  /** Canonical installed app root URL from deployment configuration, never a forwarded Host. */
  val applicationUrl: String?

  /** Proxies the active release's manifest declares. */
  suspend fun webProxies(): List<WebProxy>
}

/** Implemented by apps that hold grants outside Wasmo. */
interface RemovableApp : Wasmo.Guest {
  /**
   * Invoked when the owner removes the app, before its URLs stop serving. The app's data is kept
   * for a reinstall, so use this to give up grants held outside Wasmo. Failures are ignored.
   */
  suspend fun beforeRemove()
}
