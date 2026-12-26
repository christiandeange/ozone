@file:OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)

import org.jetbrains.dokka.gradle.tasks.DokkaBaseTask
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile
import sh.christian.task.GenerateWasmZstdDictionary

plugins {
  id("ozone-dokka")
  id("ozone-multiplatform")
  id("ozone-publish")
  id("sh.christian.ozone.generator")
}

// A consuming Wasm executable does not copy binary resources from dependency KLIBs.
val generateWasmZstdDictionary = tasks.register<GenerateWasmZstdDictionary>("generateWasmZstdDictionary") {
  description = "Generate zstd dictionary for decompressing jetstream firehose."

  dictionaryFile.set(layout.projectDirectory.file("src/wasmJsMain/zstd_dictionary.bin"))
  outputDirectory.set(layout.buildDirectory.dir("generated/wasmZstdDictionary"))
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
      dependencies {
        implementation(dependencies.variantOf(libs.zstd) { artifactType("aar") })
      }
    }
    named("androidHostTest") {
      dependencies {
        runtimeOnly(libs.zstd)
      }
    }
    jvmMain.configure {
      dependencies {
        implementation(libs.zstd)
      }
    }
    wasmJsMain.configure {
      kotlin.srcDir(generateWasmZstdDictionary)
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
