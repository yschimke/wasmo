package ee.schimke.wasmo.meshcore

import ee.schimke.wasmo.services.AppServicesApp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest
import okio.ByteString.Companion.encodeUtf8
import wasmo.app.FakePlatform
import wasmo.http.HttpRequest
import wasmo.sql.FakeSqlDatabaseFactory
import wit.wasmo.http.v0_1_0.Header
import wit.wasmo.platform.v0_1_0.Wasmo
import wit.wasmo.sql.v0_1_0.SqlDatabase
import wit.wasmo.sql.v0_1_0.SqlDatabaseFactory

/** That an existing install carries over. MeshCore's repository tests the backend itself. */
class MeshcoreAppFactoryTest {
  private suspend fun Wasmo.Guest.request(
    path: String,
    method: String = "GET",
    body: String? = null,
  ) =
    httpService.execute(
      HttpRequest(
        method = method,
        url = "https://meshcore-owner.example/api/wasmo/v1/$path",
        headers = listOf(Header("Content-Type", "application/json"), Header("X-Wasmo-Api", "1")),
        body = body?.encodeUtf8(),
      )
    )

  @Test
  fun keepsTheRadiosTheSharedServiceSaved() = runTest {
    FakeSqlDatabaseFactory("wasmo_meshcore_test", this).use { sql ->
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
      val shared = AppServicesApp.Factory().create(platform)
      assertEquals(204U, shared.request("kv/radio.one", "PUT", """{"name":"Hill"}""").code)

      val app = MeshcoreAppFactory().create(platform)
      app.afterInstall(1, 2)
      assertEquals("""{"radio.one":{"name":"Hill"}}""", app.request("kv").body.utf8())
      assertEquals(204U, app.request("kv/radio.two", "PUT", """{"name":"Van"}""").code)
      assertEquals(204U, app.request("kv/radio.one", "DELETE").code)
      assertEquals("""{"radio.two":{"name":"Van"}}""", app.request("kv").body.utf8())
    }
  }
}
