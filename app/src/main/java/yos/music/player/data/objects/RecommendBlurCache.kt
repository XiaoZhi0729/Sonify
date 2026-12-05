package yos.music.player.data.objects

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import yos.music.player.code.utils.artist.BoundedLru
import yos.music.player.ui.widgets.effects.progressiveblur.RecommendCardBlurBaker
import java.io.File
import java.security.MessageDigest

/**
 * 推荐大卡（主页「VIP专属推荐」与资料库「最近播放」）底部渐进模糊条带缓存。
 *
 * - 内存级：[BoundedLru]（40 条 / 16 MB 双闸），命中时组合期即可同步落位，回访零闪烁；
 * - 磁盘级：`<filesDir>/recommend_blur_cache/<md5(key)>.png`（上限 80 张），冷启动免重烘；
 * - 单飞去重：[ensure] 运行在缓存自身 [Dispatchers.IO] 作用域，离开页面不取消在途烘焙，
 *   并发复用同一封面请求。
 */
object RecommendBlurCache {
    private const val DIR_NAME = "recommend_blur_cache"
    private const val MAX_MEMORY_ENTRIES = 40
    private const val MAX_MEMORY_BYTES = 16L * 1024 * 1024
    private const val MAX_DISK_ENTRIES = 80
    private const val MAX_CONCURRENT_WARMUP = 3

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val gate = Semaphore(MAX_CONCURRENT_WARMUP)
    private val inFlightGuard = Mutex()
    private val inFlight = HashMap<String, Deferred<ImageBitmap?>>()

    private val memoryLock = Any()
    private val mem = BoundedLru<String, ImageBitmap>(
        maxCount = MAX_MEMORY_ENTRIES,
        maxBytes = MAX_MEMORY_BYTES,
        sizeOf = { it.width.toLong() * it.height * 4L }
    )

    @Volatile
    private var dir: File? = null

    fun keyOf(thumb: Any?): String? {
        val raw = thumb?.toString()?.takeIf { it.isNotBlank() } ?: return null
        return "v${RecommendCardBlurBaker.RECIPE_VERSION}|$raw"
    }

    fun peek(key: String?): ImageBitmap? {
        if (key.isNullOrBlank()) return null
        return synchronized(memoryLock) { mem.get(key) }
    }

    suspend fun ensure(context: Context, thumb: Any?): ImageBitmap? {
        val key = keyOf(thumb) ?: return null
        peek(key)?.let { return it }

        val appContext = context.applicationContext ?: context
        val job = inFlightGuard.withLock {
            inFlight[key] ?: scope.async {
                try {
                    peek(key)?.let { return@async it }
                    loadFromDisk(appContext, key)?.let { return@async it }

                    val request = ImageRequest.Builder(appContext)
                        .data(thumb)
                        .size(RecommendCardBlurBaker.BAKE_WIDTH_PX)
                        .allowHardware(false)
                        .build()
                    val loaded = runCatching {
                        (appContext.imageLoader.execute(request) as? SuccessResult)?.drawable?.toBitmap()
                    }.getOrNull() ?: return@async null

                    // loaded 可能是 Coil 内存缓存共享 Bitmap，禁止 recycle(loaded)
                    val baked = RecommendCardBlurBaker.bakeBottomProgressiveBlur(loaded)
                    putMemoryAndDisk(appContext, key, baked)
                } catch (_: Throwable) {
                    null
                } finally {
                    withContext(NonCancellable) {
                        inFlightGuard.withLock { inFlight.remove(key) }
                    }
                }
            }.also { inFlight[key] = it }
        }
        return try {
            job.await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    }

    fun warmUp(context: Context, thumbs: Iterable<Any?>) {
        val appContext = context.applicationContext ?: context
        val candidates = thumbs.mapNotNull { thumb ->
            val key = keyOf(thumb) ?: return@mapNotNull null
            if (peek(key) != null) null else thumb
        }.distinctBy { keyOf(it) }
        if (candidates.isEmpty()) return

        scope.launch {
            for (thumb in candidates) {
                launch {
                    gate.withPermit {
                        ensure(appContext, thumb)
                    }
                }
            }
        }
    }

    fun clear(context: Context) {
        synchronized(memoryLock) { mem.clear() }
        runCatching { dir(context).listFiles()?.forEach { it.delete() } }
    }

    private fun dir(context: Context): File =
        dir ?: synchronized(this) {
            dir ?: File(context.applicationContext.filesDir, DIR_NAME).also { it.mkdirs() }.also { dir = it }
        }

    private fun fileFor(context: Context, key: String): File =
        File(dir(context), md5(key) + ".png")

    private fun loadFromDisk(context: Context, key: String): ImageBitmap? {
        val f = fileFor(context, key)
        if (!f.isFile) return null
        val decoded = runCatching { BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() }.getOrNull()
        if (decoded == null) {
            runCatching { f.delete() }
            return null
        }
        synchronized(memoryLock) { mem.put(key, decoded) }
        return decoded
    }

    private fun putMemoryAndDisk(context: Context, key: String, bitmap: Bitmap): ImageBitmap {
        val imageBitmap = bitmap.asImageBitmap()
        synchronized(memoryLock) { mem.put(key, imageBitmap) }
        runCatching { writeFile(context, key, bitmap) }
        return imageBitmap
    }

    private fun writeFile(context: Context, key: String, bitmap: Bitmap) {
        val target = fileFor(context, key)
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (!tmp.renameTo(target)) {
            target.delete()
            if (!tmp.renameTo(target)) tmp.delete()
        }
        trimDisk(context)
    }

    private fun trimDisk(context: Context) {
        val files = dir(context).listFiles()?.filter { it.isFile && it.name.endsWith(".png") } ?: return
        if (files.size <= MAX_DISK_ENTRIES) return
        files.sortedBy { it.lastModified() }.take(files.size - MAX_DISK_ENTRIES).forEach { it.delete() }
    }

    private fun md5(value: String): String =
        MessageDigest.getInstance("MD5").digest(value.toByteArray())
            .joinToString("") { "%02x".format(it) }
}
