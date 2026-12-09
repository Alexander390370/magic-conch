package com.conch.magic

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 负责把模型文件从 APK 的 assets 里解到内部存储。
 *
 * 模型约 170MB，不适合直接放在 assets 里让原生层读（assets 是压缩的，
 * 原生层拿不到真实路径），所以首次启动时整体拷一份到 filesDir。
 */
object ModelInstaller {

    private const val TAG = "Conch"
    private const val ASSET_DIR = "MNN-Pocket-0.3B-MNN"

    /** 模型运行需要的文件清单（与原模型目录一致） */
    private val MODEL_FILES = listOf(
        "config.json",
        "llm_config.json",
        "llm.mnn",
        "llm.mnn.weight",
        "tokenizer.mtok",
    )

    /** 拷贝进度：已完成字节 / 总字节 */
    data class Progress(val doneBytes: Long, val totalBytes: Long) {
        val fraction: Float get() = if (totalBytes <= 0) 0f else doneBytes.toFloat() / totalBytes
    }

    /**
     * 确保模型已就位。
     * @return config.json 的绝对路径
     */
    suspend fun ensureModel(
        context: Context,
        onProgress: (Progress) -> Unit = {},
    ): String = withContext(Dispatchers.IO) {
        val targetDir = File(context.filesDir, ASSET_DIR)
        val configFile = File(targetDir, "config.json")

        // 全部文件都在且大小对得上，才算装好了
        if (isInstalled(context, targetDir)) {
            Log.i(TAG, "model already installed at ${targetDir.absolutePath}")
            return@withContext configFile.absolutePath
        }

        Log.i(TAG, "installing model to ${targetDir.absolutePath}")
        targetDir.mkdirs()

        val totalBytes = MODEL_FILES.sumOf { assetSize(context, "$ASSET_DIR/$it") }
        var doneBytes = 0L

        for (name in MODEL_FILES) {
            val out = File(targetDir, name)
            context.assets.open("$ASSET_DIR/$name").use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(1 shl 20)  // 1MB
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        output.write(buf, 0, n)
                        doneBytes += n
                        onProgress(Progress(doneBytes, totalBytes))
                    }
                }
            }
            Log.i(TAG, "copied $name (${out.length()} bytes)")
        }

        // 写个标记文件，下次启动不用再校验大小
        File(targetDir, ".installed").writeText(System.currentTimeMillis().toString())
        configFile.absolutePath
    }

    private fun isInstalled(context: Context, dir: File): Boolean {
        if (!File(dir, ".installed").exists()) return false
        return MODEL_FILES.all { name ->
            val f = File(dir, name)
            f.exists() && f.length() == assetSize(context, "$ASSET_DIR/$name")
        }
    }

    private fun assetSize(context: Context, path: String): Long = try {
        context.assets.openFd(path).use { it.length }
    } catch (_: Exception) {
        // noCompress 没生效时会走压缩流，openFd 抛异常；此时退化为实际拷贝时累加
        0L
    }
}
