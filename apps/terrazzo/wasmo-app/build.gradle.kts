plugins {
  alias(libs.plugins.kotlin.multiplatform)
  id("wasmo-build")
}

wasmoBuild {
  libraryJvm()
}

// Terrazzo's own source, from the pinned commit of its repository. See apps/terrazzo/README.md.
val terrazzoSources =
  rootProject.file("submodules/homeassistant-remotecompose/wasmo-backend/src/commonMain/kotlin")

check(terrazzoSources.isDirectory) {
  "Terrazzo's source is missing. Run: git submodule update --init --depth 1"
}

kotlin {
  sourceSets {
    val jvmMain by getting {
      kotlin.srcDir(terrazzoSources)
      dependencies {
        implementation(libs.brevity)
        implementation(libs.kotlinx.serialization.json)
        implementation(libs.okio)
        implementation(projects.apps.services.wasmoApp)
        implementation(projects.platform.api)
        implementation(projects.wasmox.wasmoxSql)
      }
    }
    val jvmTest by getting {
      dependencies {
        implementation(libs.kotlinx.coroutines.test)
        implementation(projects.platform.testing)
      }
    }
  }
}
