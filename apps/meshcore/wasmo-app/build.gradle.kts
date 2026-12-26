plugins {
  alias(libs.plugins.kotlin.multiplatform)
  id("wasmo-build")
}

wasmoBuild {
  libraryJvm()
}

// MeshCore's own source, from the pinned commit of its repository. See apps/meshcore/README.md.
val meshcoreSources =
  rootProject.file("submodules/meshcore-mobile/wasmo-backend/src/commonMain/kotlin")

check(meshcoreSources.isDirectory) {
  "MeshCore's source is missing. Run: git submodule update --init --depth 1"
}

kotlin {
  sourceSets {
    val jvmMain by getting {
      kotlin.srcDir(meshcoreSources)
      dependencies {
        implementation(libs.brevity)
        implementation(libs.kotlinx.serialization.json)
        implementation(libs.okio)
        implementation(projects.platform.api)
        implementation(projects.wasmox.wasmoxSql)
      }
    }
    val jvmTest by getting {
      dependencies {
        implementation(projects.apps.services.wasmoApp)
        implementation(libs.kotlinx.coroutines.test)
        implementation(projects.platform.testing)
      }
    }
  }
}
