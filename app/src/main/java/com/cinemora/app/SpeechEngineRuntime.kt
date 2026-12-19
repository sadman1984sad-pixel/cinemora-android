package com.cinemora.app

import android.content.Context
import com.google.android.play.core.splitinstall.SplitInstallManagerFactory
import com.google.android.play.core.splitinstall.SplitInstallRequest
import com.google.android.play.core.splitinstall.model.SplitInstallSessionStatus
import com.google.android.play.core.splitinstall.SplitInstallStateUpdatedListener
import com.google.android.gms.tasks.Tasks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal data class SpeechEngineSegment(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

internal suspend fun ensureSpeechEngineInstalled(
    context: Context,
    onStatus: suspend (String) -> Unit
) = withContext(Dispatchers.IO) {
    val manager = SplitInstallManagerFactory.create(context)
    if ("speechpack" !in manager.installedModules) {
        onStatus("تنزيل حزمة الترجمة والتعرف على الكلام عند الطلب...")
        val request = SplitInstallRequest.newBuilder().addModule("speechpack").build()
        val sessionId = Tasks.await(manager.startInstall(request))
        suspendCancellableCoroutine<Unit> { continuation ->
            lateinit var listener: SplitInstallStateUpdatedListener
            listener = SplitInstallStateUpdatedListener { state ->
                if (state.sessionId() == sessionId && continuation.isActive) {
                    when (state.status()) {
                        SplitInstallSessionStatus.INSTALLED -> continuation.resume(Unit)
                        SplitInstallSessionStatus.FAILED -> continuation.resumeWithException(
                            IllegalStateException("فشل تنزيل حزمة الترجمة (رمز ${state.errorCode()}).")
                        )
                        SplitInstallSessionStatus.CANCELED -> continuation.resumeWithException(
                            IllegalStateException("أُلغي تنزيل حزمة الترجمة.")
                        )
                        SplitInstallSessionStatus.REQUIRES_USER_CONFIRMATION ->
                            continuation.resumeWithException(
                                IllegalStateException("يتطلب تنزيل محرك الترجمة تأكيداً من متجر Google Play.")
                            )
                    }
                }
            }
            manager.registerListener(listener)
            continuation.invokeOnCancellation { manager.unregisterListener(listener) }
            if ("speechpack" in manager.installedModules && continuation.isActive) {
                continuation.resume(Unit)
            }
        }
        onStatus("تم تنزيل حزمة الترجمة والتعرف على الكلام.")
    }
}

internal object SpeechEngineRuntime {
    private const val BRIDGE = "com.cinemora.speechpack.SpeechEngineBridge"

    private fun bridge() = Class.forName(BRIDGE)

    fun loadModel(context: Context, modelPath: String): Any =
        bridge().getMethod("loadModel", Context::class.java, String::class.java)
            .invoke(null, context, modelPath)

    fun transcribe(model: Any, audioPath: String, language: String, threads: Int): List<SpeechEngineSegment> {
        val result = bridge().getMethod(
            "transcribe", Any::class.java, String::class.java, String::class.java, Int::class.javaPrimitiveType
        ).invoke(null, model, audioPath, language, threads)
        val segments = result.javaClass.getMethod("getSegments").invoke(result) as Iterable<*>
        return segments.mapNotNull { item ->
            if (item == null) return@mapNotNull null
            val type = item.javaClass
            val text = type.getMethod("getText").invoke(item) as? String ?: return@mapNotNull null
            val start = (type.getMethod("getStartMs").invoke(item) as Number).toLong()
            val end = (type.getMethod("getEndMs").invoke(item) as Number).toLong()
            SpeechEngineSegment(start, end, text)
        }
    }

    fun releaseModel(model: Any) {
        bridge().getMethod("releaseModel", Any::class.java).invoke(null, model)
    }

    fun identifyLanguage(text: String): String =
        bridge().getMethod("identifyLanguage", String::class.java)
            .invoke(null, text) as String

    fun translateToArabic(sourceLanguageTag: String, text: String): String =
        bridge().getMethod("translateToArabic", String::class.java, String::class.java)
            .invoke(null, sourceLanguageTag, text) as String

    fun closeTranslation() {
        bridge().getMethod("closeTranslation").invoke(null)
    }
}
