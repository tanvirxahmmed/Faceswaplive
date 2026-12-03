package com.example.faceswaplive

import android.content.Context
import java.io.File

object ModelDownloader {

    fun modelsDirFor(context: Context): File {
        return File(context.getExternalFilesDir(null), "faceswap_models").apply { mkdirs() }
    }

    fun modelPath(context: Context, name: String): String {
        return File(modelsDirFor(context), name).absolutePath
    }

    fun isDownloaded(context: Context, name: String): Boolean {
        return File(modelsDirFor(context), name).exists()
    }

    fun listDownloaded(context: Context): List<String> {
        return modelsDirFor(context).listFiles()?.map { it.name } ?: emptyList()
    }

    fun clearAll(context: Context) {
        modelsDirFor(context).listFiles()?.forEach { it.delete() }
    }

    data class ModelInfo(
        val name: String,
        val url: String,
        val sizeMb: Long
    )

    val DEFAULT_MODELS = listOf(
        ModelInfo("det_10g.onnx", "https://huggingface.co/leonelhs/insightface/resolve/main/det_10g.onnx", 16),
        ModelInfo("w600k_r50.onnx", "https://huggingface.co/leonelhs/insightface/resolve/main/w600k_r50.onnx", 166),
        ModelInfo("inswapper_128.onnx", "https://huggingface.co/leonelhs/insightface/resolve/main/inswapper_128.onnx", 553)
    )
}
