package sh.christian.ozone.jetstream

import com.sun.management.ThreadMXBean
import kotlinx.coroutines.test.runTest
import java.lang.management.ManagementFactory
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertTrue

class ZstdAllocationTest {
  @Test
  fun smallFramesDoNotAllocateTheMaximumOutputSize() = runTest {
    val bean = ManagementFactory.getThreadMXBean() as ThreadMXBean
    check(bean.isThreadAllocatedMemorySupported && bean.isThreadAllocatedMemoryEnabled) {
      "Thread memory allocation tracking is not supported"
    }

    val threadId = Thread.currentThread().id
    val original = ByteArray(16 * 1024)
    ZstdDecompressor(testDictionary).use { decompressor ->
      for (includeSize in listOf(true, false)) {
        val frame = compressZstd(original, includeSize)
        assertContentEquals(original, decompressor.decompress(frame))
        repeat(3) { decompressor.decompress(frame) }

        val before = bean.getThreadAllocatedBytes(threadId)
        repeat(8) { decompressor.decompress(frame) }
        val bytesPerFrame = (bean.getThreadAllocatedBytes(threadId) - before) / 8
        assertTrue(bytesPerFrame < 1024 * 1024, "Allocated $bytesPerFrame bytes per 16 KiB frame")
      }
    }
  }
}
