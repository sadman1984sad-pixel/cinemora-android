package com.cinemora.speechpack

import android.content.Context
import dev.ffmpegkit.whisper.Whisper
import dev.ffmpegkit.whisper.WhisperConfig

object SpeechEngineBridge {
    @JvmStatic
    fun loadModel(context: Context, modelPath: String): Any =
        Whisper.loadModel(context, modelPath)

    @JvmStatic
    fun transcribe(model: Any, audioPath: String, language: String, threads: Int): Any =
        Whisper.transcribe(
            model as dev.ffmpegkit.whisper.WhisperModel,
            audioPath,
            WhisperConfig(language = language, threads = threads)
        )

    @JvmStatic
    fun releaseModel(model: Any) {
        Whisper.releaseModel(model as dev.ffmpegkit.whisper.WhisperModel)
    }
}
