package ee.schimke.wasmo.cadence

import ee.schimke.wasmo.services.AppServicesApp
import ee.schimke.wasmo.services.SessionKeys
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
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

/** What this fork adds around Cadence's backend. Its own repository tests the backend itself. */
class CadenceAppFactoryTest {
  private val oldKey = "old:" + Base64.getEncoder().encodeToString(ByteArray(32) { 1 })
  private val newKey = "new:" + Base64.getEncoder().encodeToString(ByteArray(32) { 2 })
  private val factory = CadenceAppFactory(SessionKeys.parse(oldKey))
  private val outbound = mutableListOf<String>()

  private suspend fun TestScope.withPlatform(block: suspend (FakePlatform) -> Unit) {
    FakeSqlDatabaseFactory("wasmo_cadence_test", this).use { sql ->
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
      platform.publicHttpsService =
        FakeHttpService().apply {
          this += FakeHttpService.Handler { request ->
            outbound += request.url.value
            HttpResponse(body = """{"accessToken":"fresh","refreshToken":"rotated","expiresIn":3600,"podcasts":[]}""".encodeUtf8())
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
        url = "https://cadence-owner.example/api/wasmo/v1/$path",
        headers =
          listOf(Header("Content-Type", "application/json"), Header("X-Wasmo-Api", "1")),
        body = body?.encodeUtf8(),
      )
    )

  private suspend fun FakePlatform.sealed() =
    sqlDatabaseFactory.get().newConnection().use { connection ->
      connection.executeQuery("SELECT sealed FROM wasmo_services_pocketcasts").single { get(0)!!.string }
    }

  /** An install as the shared service left it, sealed the way that service sealed sign-ins. */
  private suspend fun FakePlatform.savedByTheSharedService() {
    val shared = AppServicesApp.Factory().create(this)
    assertEquals(204U, shared.request("kv/cadence.theme", "PUT", "\"dark\"").code)
    val session =
      """{"email":"owner@example.test","refreshToken":"kept-refresh","accessToken":"kept-access","expires":0}"""
    sqlDatabaseFactory.get().newConnection().use { connection ->
      val database =
        connection.executeQuery("SELECT current_database()::TEXT").single { get(0)!!.string }
      connection.execute(
        "UPDATE wasmo_services_pocketcasts SET sealed = $1",
        listOf(
          SessionKeys.parse(oldKey)!!.seal(database, session, "wasmo-pocketcasts-session-v1").sql
        ),
      )
    }
  }

  private suspend fun Wasmo.Guest.upNext() =
    request("pocketcasts/call", "POST", """{"path":"/up_next/list","body":{}}""")

  @Test
  fun keepsTheSettingsAndSignInTheSharedServiceSaved() = runTest {
    withPlatform { platform ->
      platform.savedByTheSharedService()
      val app = factory.create(platform)
      app.afterInstall(1, 2)
      assertEquals("""{"cadence.theme":"dark"}""", app.request("kv").body.utf8())
      assertEquals(
        """{"signedIn":true,"email":"owner@example.test"}""",
        app.request("pocketcasts/session").body.utf8(),
      )
      assertEquals(200U, app.upNext().code)
      assertEquals("https://api.pocketcasts.com/up_next/list", outbound.last())
    }
  }

  @Test
  fun sealsASignInAgainOnceTheOperatorAddsAKey() = runTest {
    withPlatform { platform ->
      platform.savedByTheSharedService()
      val rotated = CadenceAppFactory(SessionKeys.parse("$newKey,$oldKey")).create(platform)
      assertEquals(200U, rotated.upNext().code)
      assertEquals("new", platform.sealed().substringBefore('.'))
      val replaced = CadenceAppFactory(SessionKeys.parse(newKey)).create(platform)
      assertEquals(200U, replaced.upNext().code)
    }
  }

  @Test
  fun removingTheAppForgetsTheSignInAndKeepsSettings() = runTest {
    withPlatform { platform ->
      platform.savedByTheSharedService()
      factory.create(platform).beforeRemove()
      val app = factory.create(platform)
      assertEquals("""{"signedIn":false}""", app.request("pocketcasts/session").body.utf8())
      assertEquals("""{"cadence.theme":"dark"}""", app.request("kv").body.utf8())
    }
  }

  @Test
  fun offersNoSignInWithoutKeysOrPublicHttps() = runTest {
    withPlatform { platform ->
      suspend fun pocketCasts(factory: CadenceAppFactory) =
        "\"pocketCasts\":true" in factory.create(platform).request("capabilities").body.utf8()
      assertEquals(true, pocketCasts(factory))
      assertEquals(false, pocketCasts(CadenceAppFactory(null)))
      platform.publicHttpsService = null
      assertEquals(false, pocketCasts(factory))
    }
  }
}
