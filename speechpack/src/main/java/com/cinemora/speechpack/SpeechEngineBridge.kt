package com.cinemora.speechpack

import android.content.Context
import dev.ffmpegkit.whisper.Whisper
import dev.ffmpegkit.whisper.WhisperConfig
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

object SpeechEngineBridge {
    private val languageIdentifier by lazy { LanguageIdentification.getClient() }
    private val translators = ConcurrentHashMap<String, Translator>()

    @JvmStatic
    fun loadModel(context: Context, modelPath: String): Any =
        runBlocking(Dispatchers.IO) {
            Whisper.loadModel(context, modelPath)
        }

    @JvmStatic
    fun transcribe(model: Any, audioPath: String, language: String, threads: Int): Any =
        runBlocking(Dispatchers.Default) {
            Whisper.transcribe(
                model as dev.ffmpegkit.whisper.WhisperModel,
                audioPath,
                WhisperConfig(language = language, threads = threads)
            )
        }

    @JvmStatic
    fun releaseModel(model: Any) {
        Whisper.releaseModel(model as dev.ffmpegkit.whisper.WhisperModel)
    }

    @JvmStatic
    fun identifyLanguage(text: String): String =
        Tasks.await(languageIdentifier.identifyLanguage(text))

    @JvmStatic
    fun translateToArabic(sourceLanguageTag: String, text: String): String {
        val sourceLanguage = TranslateLanguage.fromLanguageTag(sourceLanguageTag)
            ?: return text
        if (sourceLanguage == TranslateLanguage.ARABIC) return text
        val translator = translators.getOrPut(sourceLanguage) {
            Translation.getClient(
                TranslatorOptions.Builder()
                    .setSourceLanguage(sourceLanguage)
                    .setTargetLanguage(TranslateLanguage.ARABIC)
                    .build()
            )
        }
        Tasks.await(translator.downloadModelIfNeeded(DownloadConditions.Builder().build()))
        return Tasks.await(translator.translate(text))
    }

    @JvmStatic
    fun closeTranslation() {
        translators.values.forEach { runCatching { it.close() } }
        translators.clear()
    }
}
