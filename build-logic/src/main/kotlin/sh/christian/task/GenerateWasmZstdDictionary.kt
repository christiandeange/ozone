package sh.christian.task

import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.util.Base64

@CacheableTask
abstract class GenerateWasmZstdDictionary : DefaultTask() {
  @get:InputFile
  @get:PathSensitive(PathSensitivity.NONE)
  abstract val dictionaryFile: RegularFileProperty

  @get:OutputDirectory
  abstract val outputDirectory: DirectoryProperty

  @TaskAction
  fun generate() {
    val encoded = Base64.getEncoder().encodeToString(dictionaryFile.get().asFile.readBytes())
    val source = outputDirectory.file("JetstreamZstdDictionary.kt").get().asFile

    source.parentFile.mkdirs()
    source.writeText(
      """
      package sh.christian.ozone.jetstream

      internal const val zstdDictionaryBase64 = "$encoded"
      """.trimIndent() + "\n"
    )
  }
}
