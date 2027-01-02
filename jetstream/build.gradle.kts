@file:OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)

import org.jetbrains.dokka.gradle.tasks.DokkaBaseTask
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
  id("ozone-dokka")
  id("ozone-multiplatform")
  id("ozone-publish")
  id("sh.christian.ozone.generator")
}

ozone {
  androidLibrary {
    namespace = "sh.christian.ozone.jetstream"
    withHostTest {}
  }
  js()
  jvm()
}

dependencies {
  lexicons(fileTree("schemas") {
    include("**/*.json")
  })

  // Add the lexicons for the `:bluesky` module as a linked reference.
  referenceLexicons(project(":lexicons"))
}

lexicons {
  defaults {
    generateUnknownsForEnums.set(true)
  }
}

kotlin {
  wasmJs {
    browser {
      testTask {
        useKarma {
          useChromeHeadless()
        }
      }
    }
  }

  sourceSets {
    val commonJvmMain = create("commonJvmMain") {
      dependsOn(commonMain.get())
    }
    val commonJvmTest = create("commonJvmTest") {
      dependsOn(commonTest.get())
    }

    commonMain.configure {
      dependencies {
        api(libs.bluesky)
      }
    }
    commonTest.configure {
      dependencies {
        implementation(libs.kotlinx.coroutines.test)
        implementation(libs.ktor.test)
      }
    }
    androidMain.configure {
      dependsOn(commonJvmMain)
      dependencies {
        implementation(dependencies.variantOf(libs.zstd) { artifactType("aar") })
      }
    }
    named("androidHostTest") {
      dependsOn(commonJvmTest)
      dependencies {
        runtimeOnly(libs.zstd)
      }
    }
    jvmMain.configure {
      dependsOn(commonJvmMain)
      dependencies {
        implementation(libs.zstd)
      }
    }
    jvmTest.configure {
      dependsOn(commonJvmTest)
    }
    wasmJsMain.configure {
      dependencies {
        implementation(npm("zstd-codec", "0.1.5"))
      }
    }
  }
}

val generateLexicons = tasks.generateLexicons
tasks.apiDump.configure { dependsOn(generateLexicons) }
tasks.apiCheck.configure { dependsOn(generateLexicons) }

tasks.withType<DokkaBaseTask>().configureEach {
  dependsOn(tasks.withType<KotlinCompile>())
}
