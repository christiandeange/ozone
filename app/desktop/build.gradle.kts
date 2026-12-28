import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
  kotlin("plugin.serialization")
  id("ozone-multiplatform")
  id("ozone-compose")
}

ozone {
  jvm()
}

kotlin {
  sourceSets {
    jvmMain.configure {
      dependencies {
        implementation(project(":app:common"))
        implementation(compose.desktop.currentOs)
        implementation(kotlin("reflect"))
        implementation(libs.app.platform.renderer.compose)
      }
    }
  }
}

compose.desktop {
  application {
    mainClass = "sh.christian.ozone.MainKt"
    jvmArgs("--enable-native-access=ALL-UNNAMED")

    nativeDistributions {
      targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
      packageName = "ozone"
      packageVersion = "1.0.0"
    }
  }
}
