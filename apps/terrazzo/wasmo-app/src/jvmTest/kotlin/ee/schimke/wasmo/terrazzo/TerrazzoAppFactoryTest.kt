package ee.schimke.wasmo.terrazzo

import ee.schimke.wasmo.services.AppServicesApp
import ee.schimke.wasmo.services.SessionKeys
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okio.ByteString.Companion.encodeUtf8
import wasmo.app.FakePlatform
import wasmo.http.FakeHttpService
import wasmo.http.HttpRequest
import wasmo.http.HttpResponse
import wasmo.sql.FakeSqlDatabaseFactory
import wasmo.sql.execute
import wasmo.sql.executeQuery
import wasmo.sql.get
import wasmo.sql.sql
import wasmo.sql.string
import wasmox.sql.single
import wit.wasmo.http.v0_1_0.Header
import wit.wasmo.platform.v0_1_0.Wasmo
import wit.wasmo.sql.v0_1_0.SqlDatabase
import wit.wasmo.sql.v0_1_0.SqlDatabaseFactory

/** What this fork adds around Terrazzo's backend. Its own repository tests the backend itself. */
class TerrazzoAppFactoryTest {
  private val oldKey = "old:" + Base64.getEncoder().encodeToString(ByteArray(32) { 1 })
  private val newKey = "new:" + Base64.getEncoder().encodeToString(ByteArray(32) { 2 })
  private val factory = TerrazzoAppFactory(SessionKeys.parse(oldKey))
  private val outbound = mutableListOf<String>()

  private suspend fun TestScope.withPlatform(block: suspend (FakePlatform) -> Unit) {
    FakeSqlDatabaseFactory("wasmo_terrazzo_test", this).use { sql ->
      val borrowed =
        object : SqlDatabaseFactory {
          override suspend fun get(name: String): SqlDatabase {
            val shared = sql.get(name)
            return object : SqlDatabase() {
              override suspend fun newConnection() = shared.newConnection()

              override fun close() {}
            }
          }
        }
      val platform = FakePlatform(borrowed)
      platform.applicationUrl = "https://terrazzo-owner.example/"
      platform.publicHttpsService =
        FakeHttpService().apply {
          this += FakeHttpService.Handler { request ->
            outbound += request.url.value
            HttpResponse(body = """{"access_token":"fresh","expires_in":1800}""".encodeUtf8())
          }
        }
      block(platform)
    }
  }

  private suspend fun Wasmo.Guest.request(
    path: String,
    method: String = "GET",
    body: String? = null,
  ) =
    httpService.execute(
      HttpRequest(
        method = method,
        url = "https://terrazzo-owner.example/api/wasmo/v1/$path",
        headers =
          listOf(Header("Content-Type", "application/json"), Header("X-Wasmo-Api", "1")),
        body = body?.encodeUtf8(),
      )
    )

  private suspend fun FakePlatform.sealed() =
    sqlDatabaseFactory.get().newConnection().use { connection ->
      connection.executeQuery("SELECT sealed FROM wasmo_services_ha").single { get(0)!!.string }
    }

  /** An install as the shared service left it, sealed the way that service sealed sign-ins. */
  private suspend fun FakePlatform.savedByTheSharedService() {
    val shared = AppServicesApp.Factory(SessionKeys.parse(oldKey)).create(this)
    assertEquals(204U, shared.request("kv/terrazzo.usage.sharing", "PUT", "true").code)
    val session =
      """{"hassUrl":"https://ha.example.test","clientId":"https://terrazzo-owner.example/","refreshToken":"kept-refresh","accessToken":"kept-access","expires":0}"""
    sqlDatabaseFactory.get().newConnection().use { connection ->
      val database =
        connection.executeQuery("SELECT current_database()::TEXT").single { get(0)!!.string }
      connection.execute(
        "UPDATE wasmo_services_ha SET initialized = TRUE, session_id = 'kept', sealed = $1",
        listOf(SessionKeys.parse(oldKey)!!.seal(database, session, "wasmo-ha-session-v1").sql),
      )
    }
  }

  @Test
  fun keepsTheSettingsAndSignInTheSharedServiceSaved() = runTest {
    withPlatform { platform ->
      platform.savedByTheSharedService()
      val app = factory.create(platform)
      app.afterInstall(1, 2)
      assertEquals("""{"terrazzo.usage.sharing":true}""", app.request("kv").body.utf8())
      assertEquals(
        """{"signedIn":true,"sessionId":"kept","hassUrl":"https://ha.example.test"}""",
        app.request("ha/session").body.utf8(),
      )
      val token = app.request("ha/token", "POST", """{"sessionId":"kept"}""")
      assertContains(token.body.utf8(), "\"access_token\":\"fresh\"")
      assertEquals(listOf("https://ha.example.test/auth/token"), outbound)
    }
  }

  @Test
  fun sealsASignInAgainOnceTheOperatorAddsAKey() = runTest {
    withPlatform { platform ->
      platform.savedByTheSharedService()
      val rotated = TerrazzoAppFactory(SessionKeys.parse("$newKey,$oldKey")).create(platform)
      assertEquals(200U, rotated.request("ha/token", "POST", """{"sessionId":"kept"}""").code)
      assertEquals("new", platform.sealed().substringBefore('.'))
      assertFalse("kept-refresh" in platform.sealed())
      val replaced = TerrazzoAppFactory(SessionKeys.parse(newKey)).create(platform)
      platform.systemClock.now += 1.hours
      assertEquals(200U, replaced.request("ha/token", "POST", """{"sessionId":"kept"}""").code)
    }
  }

  @Test
  fun removingTheAppRevokesTheSignInAndKeepsSettings() = runTest {
    withPlatform { platform ->
      platform.savedByTheSharedService()
      factory.create(platform).beforeRemove()
      assertEquals(listOf("https://ha.example.test/auth/revoke"), outbound)
      val app = factory.create(platform)
      assertContains(app.request("ha/session").body.utf8(), "\"signedIn\":false")
      assertEquals("""{"terrazzo.usage.sharing":true}""", app.request("kv").body.utf8())
    }
  }

  @Test
  fun offersNoSignInWithoutKeysPublicHttpsOrAnHttpsUrl() = runTest {
    withPlatform { platform ->
      suspend fun haSession(factory: TerrazzoAppFactory) =
        "\"haSession\":true" in factory.create(platform).request("capabilities").body.utf8()
      assertEquals(true, haSession(factory))
      assertEquals(false, haSession(TerrazzoAppFactory(null)))
      platform.applicationUrl = "http://terrazzo-owner.example/"
      assertEquals(false, haSession(factory))
      platform.applicationUrl = "https://terrazzo-owner.example/"
      platform.publicHttpsService = null
      assertEquals(false, haSession(factory))
    }
  }
}
