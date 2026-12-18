package com.cinemora.app

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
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
            .setUserAgent("CINEMORA-Android/0.6.2")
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
    var retryToken by remember { mutableStateOf(0) }
    var preferredSourceIndex by remember { mutableStateOf(0) }
    var currentSourceIndex by remember { mutableStateOf(0) }
    var expandedVideo by remember { mutableStateOf(false) }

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

    LaunchedEffect(urls, sourceDiagnostic, retryToken, preferredSourceIndex) {
        val candidates = urls.filter { it.startsWith("https://") || it.startsWith("http://") }.distinct()
        val orderedCandidates = if (candidates.isEmpty()) emptyList() else {
            val startAt = preferredSourceIndex.coerceIn(0, candidates.lastIndex)
            candidates.drop(startAt) + candidates.take(startAt)
        }
        var lastFailure = "لم يرد المصدر ببيانات فيديو قابلة للعرض."
        if (candidates.isEmpty()) {
            errorMessage = "لا يوجد رابط تشغيل صالح لهذا العنوان." +
                (sourceDiagnostic?.let { " " + it } ?: "")
            isBuffering = false
            onPlaybackResult(false)
        } else {
            orderedCandidates.forEachIndexed { index, candidate ->
                currentSourceIndex = candidates.indexOf(candidate).coerceAtLeast(0)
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
                if (index < orderedCandidates.lastIndex) {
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

    BackHandler(enabled = expandedVideo) { expandedVideo = false }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        if (expandedVideo) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                CinemoraVideoSurface(player, Modifier.fillMaxSize())
                Button(
                    onClick = { expandedVideo = false },
                    modifier = Modifier.align(Alignment.TopStart).padding(14.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xDD171920),
                        contentColor = Color(0xFFF3F0E9)
                    )
                ) {
                    Text("العودة إلى التفاصيل")
                }
            }
        } else {
            Column(
                Modifier.fillMaxSize()
                    .background(Color(0xFF090A0E))
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "CINEMORA",
                            color = Color(0xFFD8B77A),
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            "مشغل العرض السينمائي",
                            color = Color(0xFFAAA7A0),
                            fontSize = 11.sp
                        )
                    }
                    OutlinedButton(
                        onClick = onBack,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = Color(0xFFF3F0E9)
                        )
                    ) {
                        Text("رجوع")
                    }
                }

                Card(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF171920))
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            "الآن تشاهد",
                            color = Color(0xFFD8B77A),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            title,
                            color = Color(0xFFF3F0E9),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 25.sp
                        )
                        Text(
                            "تشغيل مباشر داخل تطبيق CINEMORA",
                            color = Color(0xFFAAA7A0),
                            fontSize = 11.sp
                        )
                    }
                }

                Box(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black)
                ) {
                    CinemoraVideoSurface(
                        player,
                        Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                    )
                    if (isBuffering && errorMessage == null) {
                        Surface(
                            Modifier.align(Alignment.Center),
                            color = Color(0xDD171920),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(
                                Modifier.padding(horizontal = 15.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = Color(0xFFD8B77A),
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    "جارٍ الاتصال بالمصدر…",
                                    color = Color(0xFFF3F0E9),
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        color = when {
                            errorMessage != null -> Color(0xFF3A2022)
                            isBuffering -> Color(0xFF30291D)
                            hasRenderedFirstFrame -> Color(0xFF1D3329)
                            else -> Color(0xFF292A31)
                        },
                        shape = RoundedCornerShape(50.dp)
                    ) {
                        Text(
                            when {
                                errorMessage != null -> "تعذّر التشغيل"
                                isBuffering -> "جارٍ التحميل"
                                hasRenderedFirstFrame -> "الفيديو يعمل"
                                else -> "في انتظار التشغيل"
                            },
                            color = when {
                                errorMessage != null -> Color(0xFFFF9B91)
                                isBuffering -> Color(0xFFD8B77A)
                                hasRenderedFirstFrame -> Color(0xFF8AD0A5)
                                else -> Color(0xFFB9B5AC)
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                    Text(
                        "المصدر ${(currentSourceIndex + 1).coerceAtMost(urls.filter { it.startsWith("https://") || it.startsWith("http://") }.distinct().size.coerceAtLeast(1))} / ${urls.filter { it.startsWith("https://") || it.startsWith("http://") }.distinct().size.coerceAtLeast(1)}",
                        color = Color(0xFFAAA7A0),
                        fontSize = 11.sp
                    )
                }

                if (errorMessage != null) {
                    Card(
                        Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(15.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF2A1B1E))
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            Text(
                                "لم يبدأ عرض الفيديو",
                                color = Color(0xFFFF9B91),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                errorMessage.orEmpty(),
                                color = Color(0xFFE7D9D7),
                                fontSize = 12.sp,
                                lineHeight = 19.sp
                            )
                            if (!sourceDiagnostic.isNullOrBlank()) {
                                Text(
                                    "تفاصيل المصدر: " + sourceDiagnostic,
                                    color = Color(0xFFB9B5AC),
                                    fontSize = 10.sp,
                                    lineHeight = 16.sp
                                )
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { retryToken++ },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(11.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFFD8B77A),
                                        contentColor = Color(0xFF090A0E)
                                    )
                                ) { Text("إعادة المحاولة") }
                                OutlinedButton(
                                    onClick = {
                                        val count = urls.filter {
                                            it.startsWith("https://") || it.startsWith("http://")
                                        }.distinct().size
                                        if (count > 1) {
                                            preferredSourceIndex = (preferredSourceIndex + 1) % count
                                            retryToken++
                                        }
                                    },
                                    enabled = urls.filter {
                                        it.startsWith("https://") || it.startsWith("http://")
                                    }.distinct().size > 1,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(11.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = Color(0xFFD8B77A)
                                    )
                                ) { Text("مصدر بديل") }
                            }
                        }
                    }
                } else {
                    Text(
                        errorMessage ?: statusMessage,
                        color = Color(0xFFB9B5AC),
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                }

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    OutlinedButton(
                        onClick = { expandedVideo = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = Color(0xFFD8B77A)
                        )
                    ) { Text("تكبير العرض") }
                    OutlinedButton(
                        onClick = {
                            val count = urls.filter {
                                it.startsWith("https://") || it.startsWith("http://")
                            }.distinct().size
                            if (count > 1) {
                                preferredSourceIndex = (preferredSourceIndex + 1) % count
                                retryToken++
                            }
                        },
                        enabled = urls.filter {
                            it.startsWith("https://") || it.startsWith("http://")
                        }.distinct().size > 1,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = Color(0xFFD8B77A)
                        )
                    ) { Text("تبديل المصدر") }
                }

                Card(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF171920))
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(13.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            "إعدادات المشاهدة",
                            color = Color(0xFFD8B77A),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "تظهر خيارات الجودة والترجمة والصوت وفق المسارات التي يوفّرها مصدر الفيديو. لا يعرض التطبيق خيارات غير متاحة فعلياً.",
                            color = Color(0xFFAAA7A0),
                            fontSize = 11.sp,
                            lineHeight = 17.sp
                        )
                    }
                }

                Text(
                    "عند تعذّر المصدر، جرّب إعادة المحاولة أو الانتقال إلى رابط بديل.",
                    color = Color(0xFF77746E),
                    fontSize = 10.sp,
                    lineHeight = 15.sp
                )
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun CinemoraVideoSurface(player: ExoPlayer, modifier: Modifier) {
    AndroidView(
        factory = { viewContext ->
            PlayerView(viewContext).apply {
                useController = true
                controllerShowTimeoutMs = 3500
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                keepScreenOn = true
                this.player = player
            }
        },
        update = { view ->
            if (view.player !== player) view.player = player
        },
        modifier = modifier.background(Color.Black)
    )
}
