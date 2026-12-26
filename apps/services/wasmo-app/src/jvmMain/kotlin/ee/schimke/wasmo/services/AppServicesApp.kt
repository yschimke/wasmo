package ee.schimke.wasmo.services

import wasmo.app.OwnerServicesHost
import wasmo.app.WasmoAppFactory
import wasmo.sql.get
import wit.wasmo.http.v0_1_0.HttpRequest
import wit.wasmo.http.v0_1_0.HttpResponse
import wit.wasmo.http.v0_1_0.HttpService
import wit.wasmo.jobs.v0_1_0.JobHandler
import wit.wasmo.jobs.v0_1_0.JobHandlerFactory
import wit.wasmo.platform.v0_1_0.Wasmo
import wit.wasmo.sql.v0_1_0.SqlDatabaseFactory

class AppServicesApp
internal constructor(
  private val host: OwnerServicesHost,
  private val proxyOrigins: Set<String>,
) : Wasmo.Guest {
  private val sql: SqlDatabaseFactory
    get() = host.sqlDatabaseFactory

  // The current JVM loader creates an app on every call. Own database handles per invocation,
  // rather than retaining a connection pool on an app instance the loader never closes.
  override val httpService =
    object : HttpService {
      override suspend fun execute(request: HttpRequest): HttpResponse =
        sql.get().use {
          AppServicesHttpService(AppServicesDb(it), webProxy()).execute(request)
        }
    }

  // These services never enqueue a job, so no queue has a handler.
  override val jobHandlerFactory =
    object : JobHandlerFactory {
      override fun get(name: String): JobHandler = error("unexpected job queue: $name")
    }

  override suspend fun afterInstall(oldVersion: Long, newVersion: Long) {
    sql.get().use { AppServicesDb(it).ensureSchema() }
  }

  private suspend fun webProxy(): WebProxyService? {
    val http = host.publicHttpsService ?: return null
    return WebProxyService(http, host.webProxies(), proxyOrigins)
  }

  /** [proxyOrigins] are the operator's approvals for this install; see [appProxies]. */
  class Factory(
    private val proxyOrigins: Set<String> = setOf(),
  ) : WasmoAppFactory {
    override suspend fun create(host: Wasmo.Host): AppServicesApp =
      AppServicesApp(
        host as? OwnerServicesHost ?: error("the host offers no owner services"),
        proxyOrigins,
      )
  }
}
