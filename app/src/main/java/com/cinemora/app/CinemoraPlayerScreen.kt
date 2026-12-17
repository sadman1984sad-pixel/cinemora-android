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

@OptIn(UnstableApi::class)
@Composable
fun CinemoraPlayerScreen(url: String, title: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val player = remember(context) {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("CINEMORA-Android/0.4")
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
                val detail = error.cause?.message?.takeIf { it.isNotBlank() } ?: error.errorCodeName
                errorMessage = "تعذّر تشغيل هذا الرابط (" + error.errorCodeName + "). " + detail
                statusMessage = "توقف التشغيل بسبب خطأ في المصدر أو صيغة الفيديو."
                isBuffering = false
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener); player.release() }
    }

    LaunchedEffect(url) {
        errorMessage = null
        hasRenderedFirstFrame = false
        isBuffering = true
        statusMessage = "جارٍ الاتصال بالمصدر…"
        val uri = Uri.parse(url)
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

        val firstFrame = withTimeoutOrNull(30000L) {
            snapshotFlow { hasRenderedFirstFrame }.first { it }
        }
        if (firstFrame != true && errorMessage == null) {
            errorMessage = if (player.playbackState == Player.STATE_READY) {
                "اتصل المشغّل بالمصدر، لكن لم تصل أول صورة خلال 30 ثانية. قد يكون الرابط صوتياً فقط أو لا يرسل فيديو قابلاً للعرض."
            } else {
                "لم تصل بيانات فيديو قابلة للتشغيل خلال 30 ثانية. قد يكون الرابط متوقفاً أو يمنع التشغيل المباشر."
            }
            statusMessage = "تعذّر بدء عرض الصورة."
            isBuffering = false
            player.stop()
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
