package com.cinemora.app

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

private fun describePlaybackFailure(error: PlaybackException): String {
    val causes = mutableListOf<Throwable>()
    var current: Throwable? = error
    while (current != null && causes.size < 8) {
        causes += current
        current = current.cause
    }
    val detail = when {
        causes.any { it is java.net.UnknownHostException } ->
            "تعذر العثور على خادم الفيديو (DNS)."
        causes.any { it is java.net.SocketTimeoutException } ->
            "انتهت مهلة الاتصال بخادم الفيديو."
        causes.any { it is javax.net.ssl.SSLException } ->
            "فشل الاتصال الآمن بخادم الفيديو."
        else -> causes.asSequence().mapNotNull { it.message }
            .firstOrNull { it.isNotBlank() }
            ?.replace(Regex("""https?://\S+"""), "[رابط المصدر]")
            ?.take(120)
            ?: "لم يقدّم الخادم بيانات فيديو قابلة للتشغيل."
    }
    return error.errorCodeName + ": " + detail
}

@OptIn(UnstableApi::class)
@Composable
fun CinemoraPlayerScreen(
    urls: List<String>,
    title: String,
    sourceDiagnostic: String?,
    onBack: () -> Unit,
    onPlaybackResult: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val player = remember(context) {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("CINEMORA-Android/0.5.0")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15000)
            .setReadTimeoutMs(20000)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
            .build()
    }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var statusMessage by remember { mutableStateOf("يتم تجهيز المصدر داخل مشغل سينيمورا.") }
    var isBuffering by remember { mutableStateOf(false) }
    var hasRenderedFirstFrame by remember { mutableStateOf(false) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING ||
                    (state == Player.STATE_READY && !hasRenderedFirstFrame)
                statusMessage = when (state) {
                    Player.STATE_IDLE -> "المشغل في وضع الانتظار."
                    Player.STATE_BUFFERING -> "جارٍ الاتصال بالمصدر وتحميل الفيديو…"
                    Player.STATE_READY -> if (hasRenderedFirstFrame) {
                        "الفيديو جاهز ويجري عرضه."
                    } else {
                        "وصلت بيانات المصدر؛ ننتظر ظهور الصورة الأولى…"
                    }
                    Player.STATE_ENDED -> "انتهى تشغيل الفيديو."
                    else -> "حالة المشغل غير معروفة."
                }
            }
            override fun onRenderedFirstFrame() {
                hasRenderedFirstFrame = true
                isBuffering = false
                errorMessage = null
                statusMessage = "ظهرت الصورة الأولى؛ الفيديو يعمل داخل CINEMORA."
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying && hasRenderedFirstFrame) {
                    statusMessage = "الفيديو قيد التشغيل داخل CINEMORA."
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                errorMessage = "تعذّر تشغيل هذا الرابط. " + describePlaybackFailure(error)
                statusMessage = "توقف التشغيل بسبب خطأ في المصدر أو صيغة الفيديو."
                isBuffering = false
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener); player.release() }
    }

    LaunchedEffect(urls, sourceDiagnostic) {
        val candidates = urls.filter { it.startsWith("https://") || it.startsWith("http://") }.distinct()
        var lastFailure = "لم يرد المصدر ببيانات فيديو قابلة للعرض."
        if (candidates.isEmpty()) {
            errorMessage = "لا يوجد رابط تشغيل صالح لهذا العنوان." +
                (sourceDiagnostic?.let { " " + it } ?: "")
            isBuffering = false
            onPlaybackResult(false)
        } else {
            candidates.forEachIndexed { index, candidate ->
                errorMessage = null
                hasRenderedFirstFrame = false
                isBuffering = true
                statusMessage = "محاولة رابط التشغيل " + (index + 1) + " من " + candidates.size + "…"
                val uri = Uri.parse(candidate)
                val path = uri.lastPathSegment.orEmpty().lowercase()
                val mediaItem = MediaItem.Builder().setUri(uri).apply {
                    when {
                        path.endsWith(".m3u8") -> setMimeType(MimeTypes.APPLICATION_M3U8)
                        path.endsWith(".mpd") -> setMimeType(MimeTypes.APPLICATION_MPD)
                        path.endsWith(".mp4") -> setMimeType(MimeTypes.VIDEO_MP4)
                    }
                }.build()
                player.setMediaItem(mediaItem)
                player.prepare()
                player.playWhenReady = true

                val outcome = withTimeoutOrNull(20000L) {
                    snapshotFlow { hasRenderedFirstFrame to errorMessage }
                        .first { it.first || it.second != null }
                }
                if (outcome?.first == true) {
                    val startPosition = player.currentPosition
                    kotlinx.coroutines.delay(2200L)
                    val progressed = player.currentPosition > startPosition + 250L
                    if (progressed || player.playbackState == Player.STATE_ENDED) {
                        errorMessage = null
                        isBuffering = false
                        statusMessage = "ظهرت الصورة وتقدم وقت الفيديو داخل CINEMORA."
                        onPlaybackResult(true)
                        return@LaunchedEffect
                    }
                    lastFailure = "ظهرت صورة أولية لكن وقت الفيديو لم يتقدم."
                } else {
                    lastFailure = outcome?.second
                        ?: "لم تصل الصورة الأولى خلال 20 ثانية."
                }

                player.stop()
                hasRenderedFirstFrame = false
                if (index < candidates.lastIndex) {
                    errorMessage = null
                    isBuffering = true
                    statusMessage = "تعذّر الرابط الحالي؛ نجرب رابطاً بديلاً…"
                }
            }
            errorMessage = "فشلت تجربة " + candidates.size + " روابط تشغيل. " + lastFailure +
                (sourceDiagnostic?.let { " تشخيص المصدر: " + it } ?: "")
            statusMessage = "لم يبدأ عرض الفيديو."
            isBuffering = false
            player.stop()
            onPlaybackResult(false)
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Column(Modifier.fillMaxSize().background(Color(0xFF090A0E))
            .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Button(onClick = onBack, shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF292A31),
                        contentColor = Color(0xFFF3F0E9))) { Text("العودة") }
            }
            Text(title, color = Color(0xFFF3F0E9), fontSize = 17.sp)
            AndroidView(
                factory = { viewContext ->
                    PlayerView(viewContext).apply {
                        useController = true
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        keepScreenOn = true
                        this.player = player
                    }
                },
                update = { it.player = player },
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black)
            )
            if (isBuffering && errorMessage == null) {
                CircularProgressIndicator(color = Color(0xFFD8B77A), strokeWidth = 2.dp)
            }
            Text(errorMessage ?: statusMessage,
                color = if (errorMessage == null) Color(0xFFB9B5AC) else Color(0xFFFF8F86),
                fontSize = 13.sp, lineHeight = 20.sp)
            Text("ظهور العنوان في المكتبة لا يضمن أن المصدر ما زال متاحاً للتشغيل.",
                color = Color(0xFF77746E), fontSize = 11.sp, lineHeight = 17.sp)
        }
    }
}
