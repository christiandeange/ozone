package sh.christian.ozone.api.gradle

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.UnknownTaskException
import org.gradle.api.tasks.TaskContainer
import org.gradle.api.tasks.TaskProvider
import org.gradle.jvm.tasks.Jar
import org.gradle.kotlin.dsl.create
import org.gradle.kotlin.dsl.register
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinSingleTargetExtension
import org.jetbrains.kotlin.gradle.dsl.kotlinExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType
import org.jetbrains.kotlin.gradle.plugin.KotlinTarget
import sh.christian.ozone.buildconfig.Dependencies

class LexiconGeneratorPlugin : Plugin<Project> {
  override fun apply(target: Project) = target.applyPlugin()
}

private fun Project.applyPlugin() {
  val extension = extensions.create<LexiconGeneratorExtension>("lexicons")
  val configuration = configurations.create("lexicons")
  val referenceConfiguration = configurations.create("referenceLexicons")

  val generateLexicons = tasks.register<LexiconGeneratorTask>("generateLexicons") {
    schemasClasspath.from(configuration)
    referenceSchemasClasspath.from(referenceConfiguration)
    namespace.set(extension.namespace)
    defaults.set(extension.defaults.buildDefaultsConfiguration())
    apiConfigurations.set(extension.apiConfigurations)
    outputDirectory.set(extension.outputDirectory)
  }

  val pluginConfiguration: Plugin<*>.() -> Unit = {
    tasks.locateTask<Jar>("sourcesJar")?.configure {
      dependsOn(generateLexicons)
    }

    when (val kotlinExtension = project.kotlinExtension) {
      is KotlinSingleTargetExtension<*> -> {
        kotlinExtension.sourceSets.getByName("main").kotlin.srcDir(generateLexicons)
        kotlinExtension.target.apply {
          applyConfiguration("main", generateLexicons)
        }
      }

      is KotlinMultiplatformExtension -> {
        kotlinExtension.sourceSets.getByName("commonMain").kotlin.srcDir(generateLexicons)
        kotlinExtension.targets.configureEach {
          applyConfiguration("commonMain", generateLexicons)
        }
      }

      else -> error("Unknown Kotlin plugin extension: $kotlinExtension")
    }
  }

  plugins.withId("org.jetbrains.kotlin.android", pluginConfiguration)
  plugins.withId("org.jetbrains.kotlin.js", pluginConfiguration)
  plugins.withId("org.jetbrains.kotlin.jvm", pluginConfiguration)
  plugins.withId("org.jetbrains.kotlin.multiplatform", pluginConfiguration)
}

private fun KotlinTarget.applyConfiguration(
  sourceSetName: String,
  compileTaskDependency: TaskProvider<LexiconGeneratorTask>,
) {
  compileTaskDependency.configure {
    if (platformType == KotlinPlatformType.js) {
      if (apiConfigurations.get().any { !it.suspending }) {
        error("Cannot generate non-suspending methods for JS targets.")
      }
    }
  }

  project.plugins.apply("org.jetbrains.kotlin.plugin.serialization")

  project.kotlinExtension.sourceSets.all {
    languageSettings.optIn("kotlinx.serialization.ExperimentalSerializationApi")
  }

  project.kotlinExtension.sourceSets.getByName(sourceSetName).apply {
    dependencies {
      api("io.ktor:ktor-client-core:${Dependencies.KTOR}")
      api("org.jetbrains.kotlinx:kotlinx-serialization-cbor:${Dependencies.KOTLINX_SERIALIZATION}")
      api("org.jetbrains.kotlinx:kotlinx-serialization-core:${Dependencies.KOTLINX_SERIALIZATION}")

      // Expose certain types that are publicly used in the generated classes.
      api("sh.christian.ozone:api-gen-runtime:${Dependencies.OZONE}")

      // Keep some internal utility methods only on the runtime classpath
      implementation("sh.christian.ozone:api-gen-runtime-internal:${Dependencies.OZONE}")
    }
  }

  components.forEach {
    project.tasks.locateTask<Jar>("${it.name}SourcesJar")?.configure {
      dependsOn(compileTaskDependency)
    }
  }

  compilations.configureEach {
    compileTaskProvider.configure {
      dependsOn(compileTaskDependency)
    }
  }
}

private inline fun <reified T : Task> TaskContainer.locateTask(name: String): TaskProvider<T>? {
  return try {
    withType(T::class.java).named(name)
  } catch (e: UnknownTaskException) {
    null
  }
}
