package com.cinemora.app

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.provider.OpenableColumns
import android.provider.Settings
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.webkit.JavascriptInterface
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.hls.DefaultHlsExtractorFactory
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.flow.first
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.withTimeoutOrNull


private fun extractSupportedProviderPage(rawUrl: String?): String? {
    val value = rawUrl?.takeIf { it.startsWith("https://") } ?: return null
    val uri = runCatching { Uri.parse(value) }.getOrNull() ?: return null
    val host = uri.host.orEmpty().lowercase(Locale.ROOT)
    val path = uri.path.orEmpty().lowercase(Locale.ROOT)
    val extension = path.substringAfterLast('.', "")
    // Direct media stays in Media3; web pages are opened in the embedded provider surface.
    if (extension in setOf("mp4", "m4v", "webm", "ogv", "mov", "mkv", "m3u8", "mpd", "3gp")) {
        return null
    }
    val knownProvider = host == "rtve.es" || host.endsWith(".rtve.es") ||
        host == "watch.plex.tv" || host.endsWith(".plex.tv") ||
        host == "flickermagazine.art" || host.endsWith(".flickermagazine.art") ||
        host == "omlhq.com" || host.endsWith(".omlhq.com") ||
        host == "redcoraluniverse.com" || host.endsWith(".redcoraluniverse.com") ||
        host == "tv5mondeplus.com" || host.endsWith(".tv5mondeplus.com") ||
        host == "nfb.ca" || host.endsWith(".nfb.ca") ||
        host == "youtube.com" || host.endsWith(".youtube.com") ||
        host == "fuse.tv" || host.endsWith(".fuse.tv") ||
        host == "france.tv" || host.endsWith(".france.tv") ||
        host == "bfi.org.uk" || host.endsWith(".bfi.org.uk") ||
        host == "sling.com" || host.endsWith(".sling.com") ||
        host == "lesflicks.com" || host.endsWith(".lesflicks.com") ||
        host == "tellofilms.com" || host.endsWith(".tellofilms.com") ||
        host == "revry.tv" || host.endsWith(".revry.tv") ||
        host == "archive.org" || host.endsWith(".archive.org") ||
        host == "tubitv.com" || host.endsWith(".tubitv.com") ||
        host == "pluto.tv" || host.endsWith(".pluto.tv") ||
        host == "filmzie.com" || host.endsWith(".filmzie.com") ||
        host == "vimeo.com" || host.endsWith(".vimeo.com") ||
        host == "dailymotion.com" || host.endsWith(".dailymotion.com") ||
        host == "abema.tv" || host.endsWith(".abema.tv") ||
        host == "viki.com" || host.endsWith(".viki.com") ||
        host == "iq.com" || host.endsWith(".iq.com") ||
        host == "wetv.vip" || host.endsWith(".wetv.vip") ||
        host == "mgtv.com" || host.endsWith(".mgtv.com") ||
        host == "arte.tv" || host.endsWith(".arte.tv") ||
        host == "electricnow.tv" || host.endsWith(".electricnow.tv") ||
        host == "kanopy.com" || host.endsWith(".kanopy.com") ||
        host == "hoopladigital.com" || host.endsWith(".hoopladigital.com") ||
        host == "primevideo.com" || host.endsWith(".primevideo.com") ||
        host == "sbs.com.au" || host.endsWith(".sbs.com.au") ||
        host == "justwatch.com" || host.endsWith(".justwatch.com") ||
        host == "therokuchannel.roku.com" || host.endsWith(".therokuchannel.roku.com")
    val peerTubeWatchPage = path.startsWith("/w/") || path.contains("/videos/watch/")
    val pageLike = path.isBlank() || peerTubeWatchPage || listOf(
        "/watch", "/movie", "/film", "/video", "/title", "/play",
        "/details", "/on-demand", "/watch-films", "/watch-short-films"
    ).any(path::contains)
    return value.takeIf { knownProvider || pageLike }
}
private fun providerDisplayName(rawUrl: String?): String {
    val host = runCatching { Uri.parse(rawUrl.orEmpty()).host.orEmpty().lowercase(Locale.ROOT) }
        .getOrDefault("")
    return when {
        host == "therokuchannel.roku.com" -> "The Roku Channel"
        host == "rtve.es" || host.endsWith(".rtve.es") -> "RTVE Play"
        host == "watch.plex.tv" -> "Plex"
        host == "flickermagazine.art" || host.endsWith(".flickermagazine.art") -> "Flicker"
        host == "omlhq.com" || host.endsWith(".omlhq.com") -> "OML"
        host == "redcoraluniverse.com" || host.endsWith(".redcoraluniverse.com") -> "Red Coral Universe"
        host == "tv5mondeplus.com" || host.endsWith(".tv5mondeplus.com") -> "TV5MONDE+"
        host == "nfb.ca" || host.endsWith(".nfb.ca") -> "NFB"
        host == "youtube.com" || host.endsWith(".youtube.com") -> "YouTube"
        host == "fuse.tv" || host.endsWith(".fuse.tv") -> "OUTflix Movies"
        host == "france.tv" || host.endsWith(".france.tv") -> "France.tv"
        host == "bfi.org.uk" || host.endsWith(".bfi.org.uk") -> "BFI Replay"
        host == "sling.com" || host.endsWith(".sling.com") -> "Sling Freestream"
        host == "lesflicks.com" || host.endsWith(".lesflicks.com") -> "Lesflicks"
        host == "tellofilms.com" || host.endsWith(".tellofilms.com") -> "Tello Films"
        host == "revry.tv" || host.endsWith(".revry.tv") -> "Revry"
        host == "abema.tv" || host.endsWith(".abema.tv") -> "ABEMA"
        host == "viki.com" || host.endsWith(".viki.com") -> "Viki"
        host == "iq.com" || host.endsWith(".iq.com") -> "iQIYI"
        host == "wetv.vip" || host.endsWith(".wetv.vip") -> "WeTV"
        host == "mgtv.com" || host.endsWith(".mgtv.com") -> "Mango TV"
        host == "arte.tv" || host.endsWith(".arte.tv") -> "ARTE"
        host == "electricnow.tv" || host.endsWith(".electricnow.tv") -> "ElectricNOW"
        host == "tubitv.com" || host.endsWith(".tubitv.com") -> "Tubi"
        host == "kanopy.com" || host.endsWith(".kanopy.com") -> "Kanopy"
        host == "hoopladigital.com" || host.endsWith(".hoopladigital.com") -> "Hoopla"
        host == "primevideo.com" || host.endsWith(".primevideo.com") -> "Prime Video"
        host == "sbs.com.au" || host.endsWith(".sbs.com.au") -> "SBS On Demand"
        host == "justwatch.com" || host.endsWith(".justwatch.com") -> "JustWatch"
        else -> "المنصة الأصلية"
    }
}

private fun openOfficialProvider(context: Context, rawUrl: String, providerName: String) {
    val appPackage = when (providerName) {
        "YouTube" -> "com.google.android.youtube"
        "Plex" -> "com.plexapp.android"
        else -> null
    }
    val uri = Uri.parse(rawUrl)
    val appIntent = Intent(Intent.ACTION_VIEW, uri).apply {
        if (appPackage != null) setPackage(appPackage)
    }
    val intent = if (appPackage != null &&
        appIntent.resolveActivity(context.packageManager) != null
    ) appIntent else Intent(Intent.ACTION_VIEW, uri)
    context.startActivity(intent)
}

private fun extractYouTubeVideoId(rawUrl: String?): String? {
    val uri = runCatching { Uri.parse(rawUrl.orEmpty()) }.getOrNull() ?: return null
    val host = uri.host.orEmpty().lowercase(Locale.ROOT)
    val candidate = when {
        host == "youtu.be" -> uri.pathSegments.firstOrNull()
        host == "youtube.com" || host.endsWith(".youtube.com") -> {
            uri.getQueryParameter("v")
                ?: uri.pathSegments.let { segments ->
                    val marker = segments.indexOfFirst { it in setOf("embed", "shorts", "live") }
                    if (marker >= 0) segments.getOrNull(marker + 1) else null
                }
        }
        else -> null
    }
    return candidate?.takeIf { Regex("^[A-Za-z0-9_-]{11}$").matches(it) }
}

@Composable
private fun CinemoraPlaybackSurface(
    player: ExoPlayer,
    youtubeVideoId: String?,
    providerPageUrl: String?,
    retryToken: Int,
    modifier: Modifier,
    resizeMode: Int = AspectRatioFrameLayout.RESIZE_MODE_FIT,
    onYouTubePlaying: () -> Unit,
    onYouTubeError: (String) -> Unit,
    onProviderPageReady: () -> Unit,
    onProviderError: (String) -> Unit
) {
    when {
        youtubeVideoId != null -> key(youtubeVideoId, retryToken) {
            CinemoraYouTubeSurface(
                videoId = youtubeVideoId,
                modifier = modifier,
                onPlaying = onYouTubePlaying,
                onError = onYouTubeError
            )
        }
        providerPageUrl != null -> key(providerPageUrl, retryToken) {
            CinemoraProviderWebSurface(
                pageUrl = providerPageUrl,
                modifier = modifier,
                onPageReady = onProviderPageReady,
                onError = onProviderError
            )
        }
        else -> CinemoraVideoSurface(player, modifier, resizeMode)
    }
}

@Suppress("SetJavaScriptEnabled")
@Composable
private fun CinemoraProviderWebSurface(
    pageUrl: String,
    modifier: Modifier,
    onPageReady: () -> Unit,
    onError: (String) -> Unit
) {
    val context = LocalContext.current
    val latestOnPageReady by rememberUpdatedState(onPageReady)
    val latestOnError by rememberUpdatedState(onError)
    val webViewRef = remember { mutableStateOf<WebView?>(null) }
    var rendererCrashed by remember(pageUrl) { mutableStateOf(false) }

    DisposableEffect(pageUrl) {
        onDispose {
            webViewRef.value?.let { webView ->
                runCatching {
                    webView.stopLoading()
                    (webView.parent as? android.view.ViewGroup)?.removeView(webView)
                    webView.destroy()
                }
            }
            webViewRef.value = null
        }
    }

    if (rendererCrashed) {
        Box(
            modifier = modifier.background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "تعذر عرض صفحة المنصة داخل المشغل.",
                    color = Color.White,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(pageUrl)))
                        }.onFailure {
                            latestOnError("تعذر فتح صفحة المنصة في المتصفح الخارجي.")
                        }
                    }
                ) { Text("فتح المنصة في المتصفح") }
            }
        }
    } else {
        AndroidView(
            factory = { viewContext ->
                WebView(viewContext).apply {
                    setBackgroundColor(android.graphics.Color.BLACK)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.databaseEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.javaScriptCanOpenWindowsAutomatically = true
                    settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    settings.setSupportZoom(false)
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webChromeClient = WebChromeClient()
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView, url: String) {
                            super.onPageFinished(view, url)
                            latestOnPageReady()
                        }

                        override fun onReceivedError(
                            view: WebView,
                            request: android.webkit.WebResourceRequest,
                            error: android.webkit.WebResourceError
                        ) {
                            super.onReceivedError(view, request, error)
                            if (request.isForMainFrame) latestOnError(error.description.toString())
                        }

                        override fun onReceivedHttpError(
                            view: WebView,
                            request: android.webkit.WebResourceRequest,
                            errorResponse: android.webkit.WebResourceResponse
                        ) {
                            super.onReceivedHttpError(view, request, errorResponse)
                            if (request.isForMainFrame && errorResponse.statusCode >= 400) {
                                latestOnError("HTTP " + errorResponse.statusCode)
                            }
                        }

                        override fun onRenderProcessGone(
                            view: WebView,
                            detail: android.webkit.RenderProcessGoneDetail
                        ): Boolean {
                            rendererCrashed = true
                            latestOnError("توقف محرك عرض صفحة المنصة؛ يمكنك فتحها في المتصفح الخارجي.")
                            webViewRef.value = null
                            runCatching {
                                (view.parent as? android.view.ViewGroup)?.removeView(view)
                                view.destroy()
                            }
                            return true
                        }
                    }
                    webViewRef.value = this
                    loadUrl(pageUrl)
                }
            },
            update = { webView ->
                if (webViewRef.value !== webView) webViewRef.value = webView
            },
            modifier = modifier.background(Color.Black)
        )
    }
}

@Suppress("SetJavaScriptEnabled")
@Composable
private fun CinemoraYouTubeSurface(
    videoId: String,
    modifier: Modifier,
    onPlaying: () -> Unit,
    onError: (String) -> Unit
) {
    val latestOnPlaying by rememberUpdatedState(onPlaying)
    val latestOnError by rememberUpdatedState(onError)
    val webViewRef = remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef.value?.let { webView ->
                runCatching {
                    webView.stopLoading()
                    (webView.parent as? android.view.ViewGroup)?.removeView(webView)
                    webView.removeJavascriptInterface("CinemoraBridge")
                    webView.destroy()
                }
            }
            webViewRef.value = null
        }
    }

    AndroidView(
        factory = { viewContext ->
            WebView(viewContext).apply {
                setBackgroundColor(android.graphics.Color.BLACK)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.setSupportZoom(false)
                webChromeClient = WebChromeClient()
                webViewClient = object : WebViewClient() {
                    override fun onReceivedError(
                        view: WebView,
                        request: android.webkit.WebResourceRequest,
                        error: android.webkit.WebResourceError
                    ) {
                        super.onReceivedError(view, request, error)
                        if (request.isForMainFrame) latestOnError("WEBVIEW_" + error.errorCode)
                    }

                    override fun onRenderProcessGone(
                        view: WebView,
                        detail: android.webkit.RenderProcessGoneDetail
                    ): Boolean {
                        latestOnError("WEBVIEW_RENDER_GONE")
                        webViewRef.value = null
                        runCatching {
                            (view.parent as? android.view.ViewGroup)?.removeView(view)
                            view.destroy()
                        }
                        return true
                    }
                }
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                addJavascriptInterface(object {
                    private val mainHandler = Handler(Looper.getMainLooper())

                    @JavascriptInterface
                    fun onPlaying() {
                        mainHandler.post { latestOnPlaying() }
                    }

                    @JavascriptInterface
                    fun onError(code: String) {
                        mainHandler.post { latestOnError(code.take(24)) }
                    }
                }, "CinemoraBridge")
                webViewRef.value = this
                loadDataWithBaseURL(
                    // YouTube rejects pseudo-origins based on Android package names.
                    // Use a real HTTPS origin to provide a valid WebView referrer.
                    "https://www.youtube.com/",
                    youtubeEmbedHtml(videoId, "https://www.youtube.com"),
                    "text/html",
                    "UTF-8",
                    null
                )
            }
        },
        update = { webView ->
            if (webViewRef.value !== webView) webViewRef.value = webView
        },
        modifier = modifier.background(Color.Black)
    )
}

private fun youtubeEmbedHtml(videoId: String, appOrigin: String): String = """
<!doctype html>
<html>
<head>
<meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no">
<meta name="referrer" content="strict-origin-when-cross-origin">
<style>
html,body,#player{margin:0;padding:0;width:100%;height:100%;background:#000;overflow:hidden}
iframe{display:block;width:100%;height:100%;border:0}
</style>
</head>
<body>
<iframe
  id="player"
  title="YouTube video player"
  type="text/html"
  width="100%"
  height="100%"
  src="https://www.youtube.com/embed/$videoId?enablejsapi=1&amp;origin=$appOrigin&amp;playsinline=1&amp;controls=1&amp;fs=1&amp;rel=0&amp;iv_load_policy=3"
  frameborder="0"
  allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share"
  referrerpolicy="strict-origin-when-cross-origin"
  allowfullscreen>
</iframe>
<script>
var player;
function onYouTubeIframeAPIReady() {
  player = new YT.Player('player', {
    events:{
      'onStateChange':function(event){
        if(event.data === YT.PlayerState.PLAYING){CinemoraBridge.onPlaying();}
      },
      'onError':function(event){CinemoraBridge.onError(String(event.data));},
      'onAutoplayBlocked':function(){CinemoraBridge.onError('AUTOPLAY_BLOCKED');}
    }
  });
}
</script>
<script src="https://www.youtube.com/iframe_api"></script>
</body>
</html>
""".trimIndent()

/**
 * Resolves IPTV transport type from both the URL path and provider query hints.
 * Some Xtream-style providers expose MPEG-TS through opaque PHP endpoints such as
 * /play/live.php?extension=ts, so looking only at the final path suffix is insufficient.
 */
private fun inferPlaybackMimeType(uri: Uri): String? {
    val pathExtension = uri.lastPathSegment.orEmpty()
        .substringAfterLast('.', "")
        .lowercase(Locale.ROOT)
    val queryExtension = runCatching {
        uri.getQueryParameter("extension")?.trim()?.lowercase(Locale.ROOT)
    }.getOrNull()
    val extension = queryExtension?.takeIf { it.isNotBlank() } ?: pathExtension

    return when (extension) {
        "m3u8" -> MimeTypes.APPLICATION_M3U8
        "mpd" -> MimeTypes.APPLICATION_MPD
        "ts", "mpegts", "m2ts", "mts" -> MimeTypes.VIDEO_MP2T
        "mp4", "m4v" -> MimeTypes.VIDEO_MP4
        else -> null
    }
}

private fun describePlaybackFailure(error: PlaybackException): String {
    val causes = mutableListOf<Throwable>()
    var current: Throwable? = error
    while (current != null && causes.size < 8) {
        causes += current
        current = current.cause
    }
    val httpError = causes.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
    val detail = when {
        causes.any { it is java.net.UnknownHostException } ->
            "تعذر العثور على خادم الفيديو (DNS)."
        causes.any { it is java.net.SocketTimeoutException } ->
            "انتهت مهلة الاتصال بخادم الفيديو."
        causes.any { it is javax.net.ssl.SSLException } ->
            "فشل الاتصال الآمن بخادم الفيديو."
        httpError != null -> when (httpError.responseCode) {
            401, 403 -> "رفض الخادم الوصول (HTTP ${httpError.responseCode}). قد يتطلب المصدر جلسة أو اشتراكاً أو يكون غير متاح في منطقتك."
            404 -> "لم يعثر الخادم على المقطع أو قائمة البث (HTTP 404)."
            410 -> "أزال مزود الخدمة هذا الرابط (HTTP 410)."
            429 -> "حدّ مزود الخدمة من الطلبات مؤقتاً (HTTP 429). أعد المحاولة لاحقاً."
            in 500..599 -> "يوجد عطل مؤقت لدى خادم مزود البث (HTTP ${httpError.responseCode})."
            else -> "رفض خادم المصدر الطلب برمز HTTP ${httpError.responseCode}."
        }
        else -> causes.asSequence().mapNotNull { it.message }
            .firstOrNull { it.isNotBlank() }
            ?.replace(Regex("""https?://\S+"""), "[رابط المصدر]")
            ?.take(120)
            ?: "لم يقدّم الخادم بيانات فيديو قابلة للتشغيل."
    }
    return error.errorCodeName + ": " + detail
}

private fun subtitleLanguageName(language: String?): String {
    val code = language?.lowercase(Locale.ROOT).orEmpty()
    return when {
        code.startsWith("ar") -> "العربية"
        code.startsWith("en") -> "English"
        code.isBlank() || code == "und" -> "لغة غير محددة"
        else -> code
    }
}

private fun attachExternalSubtitle(
    player: ExoPlayer,
    uri: Uri,
    mimeType: String,
    language: String
): Boolean {
    val currentItem = player.currentMediaItem ?: return false
    val subtitle = MediaItem.SubtitleConfiguration.Builder(uri)
        .setMimeType(mimeType)
        .setLanguage(language)
        .setLabel(subtitleLanguageName(language))
        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
        .build()
    val updatedItem = currentItem.buildUpon()
        .setSubtitleConfigurations(listOf(subtitle))
        .build()
    val position = player.currentPosition
    val shouldResume = player.playWhenReady
    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
        .setPreferredTextLanguage(language)
        .clearOverridesOfType(C.TRACK_TYPE_TEXT)
        .build()
    player.setMediaItem(updatedItem, position)
    player.prepare()
    player.playWhenReady = shouldResume
    return true
}

@OptIn(UnstableApi::class)
@Composable
fun CinemoraPlayerScreen(
    urls: List<String>,
    title: String,
    sourceDiagnostic: String?,
    requestHeaders: Map<String, String> = emptyMap(),
    channelPosition: Int? = null,
    channelCount: Int = 0,
    channelTitles: List<String> = emptyList(),
    queuePosition: Int? = null,
    queueTitles: List<String> = emptyList(),
    queueContentType: String = "قائمة التشغيل",
    selectedChannelIndex: Int = 0,
    onSelectChannel: (Int) -> Unit = {},
    onQueueSelect: (Int) -> Unit = {},
    onChannelStep: (Int) -> Unit = {},
    onBack: () -> Unit,
    onPlaybackResult: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isChannelPlayback = channelPosition != null && channelTitles.isNotEmpty()
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val maxMusicVolume = remember(audioManager) {
        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    }
    var volumeFraction by remember(audioManager) {
        mutableFloatStateOf(
            audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() /
                maxMusicVolume.toFloat()
        )
    }
    val originalWindowBrightness = remember(activity) {
        activity?.window?.attributes?.screenBrightness ?: -1f
    }
    val initialWindowBrightness = remember(context, originalWindowBrightness) {
        if (originalWindowBrightness >= 0f) originalWindowBrightness.coerceIn(0.05f, 1f)
        else runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
                .toFloat() / 255f
        }.getOrDefault(0.5f).coerceIn(0.05f, 1f)
    }
    var currentWindowBrightness by remember(initialWindowBrightness) {
        mutableFloatStateOf(initialWindowBrightness)
    }
    // Some IPTV TS feeds omit AUD markers and/or use non-IDR H.264 keyframes.
    // These flags allow Media3 to split samples and start on those streams.
    val tsExtractorFlags =
        DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS or
            DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES
    val playbackSpeechCapture = remember(context) { PlaybackSpeechAudioCapture() }
    val playerSettings = remember(context) {
        context.getSharedPreferences("cinemora_player_settings", Context.MODE_PRIVATE)
    }
    var networkMode by remember(context) {
        mutableStateOf(
            (playerSettings.getString("iptv_network_mode", "auto") ?: "auto")
                .takeIf { it in setOf("auto", "balanced", "weak", "data") } ?: "auto"
        )
    }
    val player = remember(context, playbackSpeechCapture, isChannelPlayback, networkMode) {
        val safeHeaders = IptvM3uSupport.sanitizeHeaders(requestHeaders)
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(safeHeaders["User-Agent"] ?: "CINEMORA-Android/0.9.9")
            .setDefaultRequestProperties(
                buildMap {
                    put("Accept", "*/*")
                    putAll(safeHeaders.filterKeys { it != "User-Agent" })
                }
            )
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(30_000)

        // Profiles balance startup delay, network jitter tolerance and memory use.
        // Weak-network mode deliberately waits for a deeper buffer before playback.
        val bufferProfile = when {
            isChannelPlayback && networkMode == "weak" ->
                intArrayOf(45_000, 120_000, 8_000, 18_000, 64 * 1024 * 1024)
            isChannelPlayback && networkMode == "balanced" ->
                intArrayOf(30_000, 90_000, 5_000, 14_000, 48 * 1024 * 1024)
            isChannelPlayback && networkMode == "data" ->
                intArrayOf(25_000, 90_000, 4_000, 12_000, 40 * 1024 * 1024)
            isChannelPlayback ->
                intArrayOf(20_000, 75_000, 3_000, 12_000, 48 * 1024 * 1024)
            networkMode == "weak" ->
                intArrayOf(45_000, 120_000, 8_000, 18_000, 64 * 1024 * 1024)
            networkMode == "balanced" ->
                intArrayOf(30_000, 90_000, 5_000, 14_000, 56 * 1024 * 1024)
            networkMode == "data" ->
                intArrayOf(25_000, 90_000, 4_000, 12_000, 40 * 1024 * 1024)
            else ->
                intArrayOf(30_000, 90_000, 4_000, 8_000, 64 * 1024 * 1024)
        }
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                bufferProfile[0], bufferProfile[1], bufferProfile[2], bufferProfile[3]
            )
            .setTargetBufferBytes(bufferProfile[4])
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        val teeProcessor = TeeAudioProcessor(playbackSpeechCapture)
        val renderersFactory = object : DefaultRenderersFactory(context) {
            init {
                // Try a lower-priority compatible codec if the preferred decoder fails.
                setEnableDecoderFallback(true)
            }

            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioOutputPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
                    .setAudioProcessors(arrayOf(teeProcessor))
                    .build()
            }
        }
        // Keep adaptive HLS/DASH quality selection enabled while allowing compatible
        // mixed MIME renditions and non-seamless switches when providers vary codecs.
        val adaptiveTrackSelector = DefaultTrackSelector(context).apply {
            parameters = buildUponParameters()
                .setForceLowestBitrate(false)
                .setAllowVideoMixedMimeTypeAdaptiveness(true)
                .setAllowVideoNonSeamlessAdaptiveness(true)
                .build()
        }
        val mediaSourceFactory = DefaultMediaSourceFactory(
            httpFactory,
            DefaultExtractorsFactory().setTsExtractorFlags(tsExtractorFlags)
        ).setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(6))
        val builtPlayer = ExoPlayer.Builder(context, renderersFactory)
            .setTrackSelector(adaptiveTrackSelector)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .build()
        if (networkMode == "data") {
            // Adaptive HLS/DASH sources may select a smaller rendition in data-saving mode.
            // A single-quality TS stream cannot be transcoded or downscaled by this setting.
            builtPlayer.trackSelectionParameters = builtPlayer.trackSelectionParameters.buildUpon()
                .setMaxVideoBitrate(1_200_000)
                .setMaxVideoSize(854, 480)
                .build()
        }
        builtPlayer
    }
    // Count decoded video frames, not just the first rendered frame or a generic READY state.
    val decodedVideoFrameCount = remember(player) { AtomicLong(0L) }
    var startupValidationComplete by remember(player, urls) { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var statusMessage by remember { mutableStateOf("يتم تجهيز المصدر داخل مشغل سينيمورا.") }
    var isBuffering by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var isLiveStream by remember { mutableStateOf(isChannelPlayback) }
    var hasRenderedFirstFrame by remember { mutableStateOf(false) }
    var retryToken by remember { mutableStateOf(0) }
    // Preserve VOD position across automatic source reconstruction after a network stall/error.
    var pendingResumePositionMs by remember { mutableStateOf<Long?>(null) }
    var preferredSourceIndex by remember { mutableStateOf(0) }
    var currentSourceIndex by remember { mutableStateOf(0) }
    var expandedVideo by remember(isChannelPlayback) { mutableStateOf(isChannelPlayback) }
    var videoResizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var runtimeRecoveryMessage by remember { mutableStateOf<String?>(null) }
    var overlayControlsVisible by rememberSaveable { mutableStateOf(true) }
    var gestureFeedbackText by remember { mutableStateOf<String?>(null) }
    var gestureStartX by remember { mutableFloatStateOf(0f) }
    var gestureStartY by remember { mutableFloatStateOf(0f) }
    var gestureLastY by remember { mutableFloatStateOf(0f) }
    var gestureMode by remember { mutableIntStateOf(0) } // 0=tap/hold, 1=brightness, 2=volume, 3=horizontal
    var gestureMoved by remember { mutableStateOf(false) }
    var longPressTriggered by remember { mutableStateOf(false) }
    var fastForwardActive by remember { mutableStateOf(false) }
    val gestureHandler = remember { Handler(Looper.getMainLooper()) }
    var longPressTask by remember { mutableStateOf<Runnable?>(null) }
    var channelQueueVisible by rememberSaveable(channelPosition) { mutableStateOf(true) }
    var showSubtitleDialog by remember { mutableStateOf(false) }
    var showSubtitleLanguageDialog by remember { mutableStateOf(false) }
    var pendingSubtitleUri by remember { mutableStateOf<Uri?>(null) }
    var pendingSubtitleMime by remember { mutableStateOf<String?>(null) }
    var subtitleNotice by remember { mutableStateOf("اختر مساراً مضمناً أو أرفق ملف SRT/VTT من هاتفك.") }
    var tracksVersion by remember { mutableStateOf(0) }
    var playbackPositionMs by remember { mutableLongStateOf(0L) }
    var showQualityDialog by remember { mutableStateOf(false) }
    var showAudioDialog by remember { mutableStateOf(false) }
    var showAdvancedPlayerDialog by remember { mutableStateOf(false) }
    var showPlayerStatsDialog by remember { mutableStateOf(false) }
    var playbackSpeed by remember(playerSettings) {
        mutableFloatStateOf(playerSettings.getFloat("playback_speed", 1f).coerceIn(0.5f, 2f))
    }
    var sleepTimerMinutes by remember { mutableIntStateOf(0) }
    var sleepTimerRemainingSeconds by remember { mutableLongStateOf(0L) }
    var statsRefreshTick by remember { mutableIntStateOf(0) }
    var automaticRecoveryCount by remember { mutableIntStateOf(0) }
    var preferredSubtitleLanguage by remember(context) {
        mutableStateOf(
            context.getSharedPreferences("cinemora_player_settings", android.content.Context.MODE_PRIVATE)
                .getString("subtitle_language", "ar") ?: "ar"
        )
    }
    val speechModePreferenceKey = remember(title) {
        "speech_subtitle_mode_" + title.hashCode().toUInt().toString(16)
    }
    var smartSubtitleMode by remember(title, context) {
        mutableStateOf(playerSettings.getString(speechModePreferenceKey, "off") ?: "off")
    }
    var speechSubtitleStatus by remember {
        mutableStateOf("اختر النص باللغة الأصلية أو الترجمة العربية.")
    }
    var speechModelProgress by remember { mutableFloatStateOf(0f) }
    var selectedSpeechModelPath by remember(context) {
        mutableStateOf(playerSettings.getString("speech_model_path", null))
    }
    var selectedSpeechModelName by remember(context) {
        mutableStateOf(playerSettings.getString("speech_model_name", null) ?: "النموذج الافتراضي")
    }
    val speechModelPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            speechSubtitleStatus = "جارٍ استيراد نموذج التعرف الصوتي من الجهاز..."
            kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                val modelDir = File(context.filesDir, "speech-models")
                val staging = File(modelDir, "whisper-imported.bin.importing")
                val imported = File(modelDir, "whisper-imported.bin")
                val backup = File(modelDir, "whisper-imported.bin.previous")
                var previousModelMoved = false
                var replacementStarted = false
                var transactionCommitted = false
                runCatching {
                    if (!modelDir.exists() && !modelDir.mkdirs()) {
                        error("تعذر إنشاء مجلد حفظ نموذج التعرف الصوتي.")
                    }
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        staging.outputStream().buffered().use { output -> input.copyTo(output) }
                    } ?: error("تعذر قراءة ملف النموذج المحدد.")
                    require(isValidWhisperGgmlModel(staging)) {
                        "هذا الملف ليس نموذج Whisper GGML متوافقاً. اختر ggml-base.bin أو نموذج GGML متوافقاً؛ لا يكفي أن يكون حجمه كبيراً."
                    }
                    if (backup.exists() && !backup.delete()) {
                        error("تعذر إزالة النسخة الاحتياطية القديمة بأمان.")
                    }
                    if (imported.exists()) {
                        if (!imported.renameTo(backup)) {
                            error("تعذر حفظ النموذج السابق قبل الاستبدال.")
                        }
                        previousModelMoved = true
                    }
                    replacementStarted = true
                    val installed = staging.renameTo(imported)
                    if (!installed) {
                        staging.copyTo(imported, overwrite = true)
                        staging.delete()
                    }
                    require(isValidWhisperGgmlModel(imported)) {
                        "فشل التحقق النهائي من النموذج بعد نسخه."
                    }
                    transactionCommitted = true
                    backup.delete()
                    withContext(Dispatchers.Main) {
                        selectedSpeechModelPath = imported.absolutePath
                        selectedSpeechModelName = "نموذج مستورد • ${imported.length() / (1024L * 1024L)} MB"
                        playerSettings.edit()
                            .putString("speech_model_path", imported.absolutePath)
                            .putString("speech_model_name", selectedSpeechModelName)
                            .apply()
                        speechSubtitleStatus = "تم استيراد النموذج وحفظه على الجهاز. فعّل النص الأصلي أو العربية لبدء التعرف."
                    }
                }.onFailure { importFailure ->
                    val rollbackFailure = if (!transactionCommitted) runCatching {
                        staging.delete()
                        if (replacementStarted && imported.exists() && !imported.delete()) {
                            error("تعذر حذف ملف النموذج غير المكتمل.")
                        }
                        if (previousModelMoved && backup.exists() && !backup.renameTo(imported)) {
                            error("تعذر استعادة النموذج السابق من النسخة الاحتياطية.")
                        }
                    }.exceptionOrNull() else null
                    withContext(Dispatchers.Main) {
                        val rollbackMessage = rollbackFailure?.message?.let { " فشل التراجع الآمن: $it" }.orEmpty()
                        speechSubtitleStatus = "تعذر استيراد النموذج: ${importFailure.message ?: "تحقق من الملف."}$rollbackMessage"
                    }
                }
            }
        }
    }
    val speechCaptions = remember(title) { mutableStateListOf<PlaybackSpeechCaption>() }
    var displayedSpeechCaption by remember(title) { mutableStateOf("") }
    val currentSpeechSubtitleMode by rememberUpdatedState(smartSubtitleMode)
    val speechSubtitlesEnabled = smartSubtitleMode != "off"

    DisposableEffect(activity, isChannelPlayback) {
        val previousOrientation = activity?.requestedOrientation
        if (isChannelPlayback) {
            // IPTV is presented as a television experience in landscape by default.
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        onDispose {
            if (activity != null && isChannelPlayback) {
                activity.requestedOrientation = previousOrientation
                    ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    LaunchedEffect(overlayControlsVisible, isPlaying) {
        if (overlayControlsVisible && isPlaying) {
            delay(3500L)
            overlayControlsVisible = false
        }
    }

    LaunchedEffect(channelQueueVisible, isChannelPlayback) {
        if (channelQueueVisible && isChannelPlayback) {
            delay(4500L)
            channelQueueVisible = false
        }
    }

    LaunchedEffect(gestureFeedbackText) {
        if (gestureFeedbackText != null) {
            delay(1100L)
            gestureFeedbackText = null
        }
    }

    DisposableEffect(activity, originalWindowBrightness) {
        onDispose {
            activity?.window?.let { window ->
                val params = window.attributes
                params.screenBrightness = originalWindowBrightness
                window.attributes = params
            }
        }
    }

    DisposableEffect(gestureHandler, player) {
        onDispose {
            longPressTask?.let(gestureHandler::removeCallbacks)
            if (fastForwardActive) {
                runCatching { player.setPlaybackParameters(PlaybackParameters(playbackSpeed)) }
            }
        }
    }

    val playbackUrlList = remember(urls) {
        urls.filter { it.startsWith("https://") || it.startsWith("http://") }.distinct()
    }
    val activePlaybackUrl = remember(playbackUrlList, preferredSourceIndex) {
        playbackUrlList.getOrNull(preferredSourceIndex.coerceIn(0, (playbackUrlList.size - 1).coerceAtLeast(0)))
            ?: playbackUrlList.firstOrNull()
    }
    val youtubeVideoId = remember(activePlaybackUrl) {
        extractYouTubeVideoId(activePlaybackUrl)
    }
    val providerPageUrl = remember(activePlaybackUrl) {
        extractSupportedProviderPage(activePlaybackUrl)
    }
    val providerName = remember(providerPageUrl) {
        providerDisplayName(providerPageUrl)
    }

    val subtitleFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val contentType = context.contentResolver.getType(uri)?.lowercase(Locale.ROOT).orEmpty()
            val displayName = runCatching {
                context.contentResolver.query(
                    uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0).orEmpty() else ""
                }.orEmpty()
            }.getOrDefault("")
            val extension = (displayName.ifBlank { uri.lastPathSegment.orEmpty() })
                .substringAfterLast('.', "").lowercase(Locale.ROOT)
            val subtitleMime = when {
                contentType == "text/vtt" || extension == "vtt" -> MimeTypes.TEXT_VTT
                contentType.contains("subrip") || extension == "srt" ||
                    contentType == "text/plain" -> MimeTypes.APPLICATION_SUBRIP
                extension in setOf("ass", "ssa") || contentType.contains("substation") ->
                    MimeTypes.TEXT_SSA
                extension in setOf("ttml", "dfxp") || contentType.contains("ttml") ->
                    MimeTypes.APPLICATION_TTML
                else -> null
            }
            if (subtitleMime == null) {
                subtitleNotice = "صيغة الملف غير مدعومة. الصيغ المقبولة: SRT وVTT وASS/SSA وTTML."
            } else {
                pendingSubtitleUri = uri
                pendingSubtitleMime = subtitleMime
                showSubtitleLanguageDialog = true
            }
        }
    }

    LaunchedEffect(player, speechSubtitlesEnabled) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, speechSubtitlesEnabled)
            .build()
    }

    LaunchedEffect(player, youtubeVideoId, providerPageUrl) {
        while (isActive) {
            isLiveStream = isChannelPlayback || player.isCurrentMediaItemLive
            isPlaying = player.isPlaying
            if (youtubeVideoId == null && providerPageUrl == null && !isLiveStream) {
                playbackPositionMs = player.currentPosition.coerceAtLeast(0L)
            }
            delay(400L)
        }
    }

    LaunchedEffect(player, playbackSpeechCapture) {
        while (isActive) {
            playbackSpeechCapture.playbackPositionMs = player.currentPosition
            delay(100L)
        }
    }

    LaunchedEffect(player, playbackSpeed, isChannelPlayback) {
        if (!isChannelPlayback) {
            runCatching { player.setPlaybackParameters(PlaybackParameters(playbackSpeed)) }
        }
    }

    LaunchedEffect(player, sleepTimerMinutes) {
        if (sleepTimerMinutes <= 0) {
            sleepTimerRemainingSeconds = 0L
            return@LaunchedEffect
        }
        val deadline = SystemClock.elapsedRealtime() + sleepTimerMinutes * 60_000L
        while (isActive) {
            val remaining = ((deadline - SystemClock.elapsedRealtime() + 999L) / 1_000L)
                .coerceAtLeast(0L)
            sleepTimerRemainingSeconds = remaining
            if (remaining <= 0L) break
            delay(1_000L)
        }
        if (isActive && sleepTimerMinutes > 0) {
            player.pause()
            sleepTimerMinutes = 0
            sleepTimerRemainingSeconds = 0L
            statusMessage = "انتهى مؤقت النوم؛ تم إيقاف التشغيل تلقائياً."
        }
    }

    LaunchedEffect(showPlayerStatsDialog) {
        while (isActive && showPlayerStatsDialog) {
            statsRefreshTick++
            delay(500L)
        }
    }

    LaunchedEffect(player, urls, youtubeVideoId, providerPageUrl, startupValidationComplete) {
        if (youtubeVideoId != null || providerPageUrl != null || !startupValidationComplete) {
            return@LaunchedEffect
        }
        var lastPositionMs = player.currentPosition.coerceAtLeast(0L)
        var lastFrameCount = decodedVideoFrameCount.get()
        var lastProgressAt = SystemClock.elapsedRealtime()
        var recoveryAttempts = 0
        var nextRecoveryAt = 0L
        val backoffScheduleMs = longArrayOf(1_000L, 2_000L, 4_000L, 8_000L, 15_000L, 30_000L)
        while (isActive) {
            delay(1_000L)
            val now = SystemClock.elapsedRealtime()
            val livePlayback = isChannelPlayback || player.isCurrentMediaItemLive
            if (!player.playWhenReady ||
                (!livePlayback && player.playbackState == Player.STATE_ENDED) ||
                (player.playbackState == Player.STATE_IDLE && errorMessage == null)
            ) {
                lastPositionMs = player.currentPosition.coerceAtLeast(0L)
                lastProgressAt = now
                lastFrameCount = decodedVideoFrameCount.get()
                continue
            }

            val position = player.currentPosition.coerceAtLeast(0L)
            val currentFrameCount = decodedVideoFrameCount.get()
            val framesAdvanced = currentFrameCount > lastFrameCount
            val positionAdvanced = player.isPlaying && position > lastPositionMs + 350L
            val advanced = if (livePlayback) framesAdvanced else positionAdvanced
            if (advanced) {
                lastPositionMs = position
                lastFrameCount = currentFrameCount
                lastProgressAt = now
                recoveryAttempts = 0
                nextRecoveryAt = 0L
                val wasFailed = errorMessage != null
                errorMessage = null
                isBuffering = false
                runtimeRecoveryMessage = null
                if (wasFailed) {
                    statusMessage = "استُعيد تدفق الفيديو؛ القناة تعمل داخل CINEMORA."
                    onPlaybackResult(true)
                }
                continue
            }

            val failed = errorMessage != null
            val endedLive = livePlayback && player.playbackState == Player.STATE_ENDED
            val stalled = endedLive ||
                player.playbackState == Player.STATE_BUFFERING ||
                (player.playbackState == Player.STATE_READY && !player.isPlaying) ||
                (livePlayback && hasRenderedFirstFrame && now - lastProgressAt >= 8_000L)
            if (!failed && !stalled) {
                if (!livePlayback) {
                    lastPositionMs = position
                    lastProgressAt = now
                }
                lastFrameCount = currentFrameCount
                continue
            }

            val waitBeforeRecovery = when {
                failed || endedLive -> 1_000L
                livePlayback -> 2_000L
                else -> 5_000L
            }
            if (now - lastProgressAt < waitBeforeRecovery || now < nextRecoveryAt) continue

            recoveryAttempts++
            val backoffIndex = (recoveryAttempts - 1).coerceIn(0, backoffScheduleMs.lastIndex)
            val retryDelayMs = backoffScheduleMs[backoffIndex]
            nextRecoveryAt = now + retryDelayMs
            val resumeAt = maxOf(position, lastPositionMs)
            isBuffering = true
            errorMessage = null
            runtimeRecoveryMessage = "انقطع تدفق الإطارات؛ إعادة بناء الاتصال تلقائياً، المحاولة $recoveryAttempts…"
            statusMessage = runtimeRecoveryMessage.orEmpty()

            // Rotate to another provider URL when available, for both live and VOD.
            // Recreate the MediaSource so fresh HTTP sessions and playlist headers are applied.
            val sourceCount = urls.filter {
                it.startsWith("https://") || it.startsWith("http://")
            }.distinct().size
            preferredSourceIndex = if (sourceCount > 1) {
                (currentSourceIndex + 1).mod(sourceCount)
            } else {
                currentSourceIndex.coerceAtLeast(0)
            }
            if (!livePlayback) {
                // A failed ExoPlayer item may remain in IDLE/ERROR after seekTo().
                // Rebuild the MediaSource and prepare it again, then resume at this position.
                pendingResumePositionMs = resumeAt
            }
            automaticRecoveryCount++
            retryToken++
            lastPositionMs = resumeAt
            lastFrameCount = decodedVideoFrameCount.get()
            lastProgressAt = now
        }
    }

    LaunchedEffect(speechSubtitlesEnabled, youtubeVideoId, providerPageUrl, title, selectedSpeechModelPath) {
        if (!speechSubtitlesEnabled) {
            playbackSpeechCapture.enabled = false
            playbackSpeechCapture.clearPending()
            speechCaptions.clear()
            displayedSpeechCaption = ""
            speechSubtitleStatus = "الترجمة الذكية متوقفة."
            speechModelProgress = 0f
            return@LaunchedEffect
        }

        if (youtubeVideoId != null || providerPageUrl != null) {
            playbackSpeechCapture.enabled = false
            speechSubtitleStatus = "هذا المصدر يعمل داخل صفحة WebView خارج مشغل الصوت الداخلي؛ استخدم ترجمة CC الخاصة بالمصدر أو ملف SRT/VTT."
            return@LaunchedEffect
        }

        if (android.os.Build.SUPPORTED_ABIS.none { it == "arm64-v8a" }) {
            playbackSpeechCapture.enabled = false
            speechSubtitleStatus = "محرك التعرف المحلي الحالي يحتاج جهاز Android بمعمارية arm64-v8a."
            return@LaunchedEffect
        }

        var whisperModel: Any? = null
        val sampleBuffer = ByteArrayOutputStream()
        var chunkStartMs = -1L
        var sampleRateHz = 0
        var chunkDurationBytes = 0
        var lastPositionMs = -1L

        try {
            speechSubtitleStatus = "جارٍ تجهيز حزمة الترجمة الذكية عند الطلب..."
            ensureSpeechEngineInstalled(context) { message ->
                withContext(Dispatchers.Main) { speechSubtitleStatus = message }
            }
            val modelFile = selectedSpeechModelPath?.let { path ->
                File(path).takeIf(::isValidWhisperGgmlModel)
            } ?: ensureWhisperBaseModel(context) { downloaded, total ->
                withContext(Dispatchers.Main) {
                    speechModelProgress = if (total > 0L) {
                        (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    val downloadedMb = downloaded / (1024L * 1024L)
                    val totalMb = if (total > 0L) total / (1024L * 1024L) else 0L
                    speechSubtitleStatus = if (totalMb > 0L) {
                        "تنزيل نموذج الكلام على الجهاز: $downloadedMb من $totalMb ميغابايت"
                    } else {
                        "تنزيل نموذج الكلام على الجهاز: $downloadedMb ميغابايت"
                    }
                }
            }

            speechSubtitleStatus = "جارٍ تحميل محرك التعرف المحلي..."
            whisperModel = withContext(Dispatchers.Default) {
                SpeechEngineRuntime.loadModel(context, modelFile.absolutePath)
            }
            speechModelProgress = 1f
            speechSubtitleStatus = "استمع إلى صوت الفيلم؛ ستظهر الجمل المكتشفة أسفل الصورة."

            playbackSpeechCapture.clearPending()
            playbackSpeechCapture.enabled = true

            while (isActive && currentSpeechSubtitleMode != "off") {
                val packet = withTimeoutOrNull(1200L) {
                    playbackSpeechCapture.packets.receive()
                } ?: continue

                val formatChanged = chunkDurationBytes == 0
                val positionJump = lastPositionMs >= 0L &&
                    (packet.positionMs < lastPositionMs - 800L ||
                     packet.positionMs > lastPositionMs + 1800L)
                if (formatChanged || positionJump) {
                    sampleBuffer.reset()
                    chunkStartMs = packet.positionMs
                    sampleRateHz = 16000
                    chunkDurationBytes = sampleRateHz * 2 * 5
                }
                lastPositionMs = packet.positionMs

                // PCM conversion and resampling are CPU work: never run them on
                // the Compose main thread while the video surface is active.
                val monoPcm = withContext(Dispatchers.Default) {
                    resampleMonoPcm16(
                        convertPlaybackPcmToMono16(packet),
                        packet.sampleRateHz,
                        16000
                    )
                }
                if (monoPcm.isEmpty()) continue
                if (chunkStartMs < 0L) chunkStartMs = packet.positionMs
                sampleBuffer.write(monoPcm)

                while (chunkDurationBytes > 0 && sampleBuffer.size() >= chunkDurationBytes) {
                    val (pcmChunk, remainingPcm) = withContext(Dispatchers.Default) {
                        val allPcm = sampleBuffer.toByteArray()
                        Pair(
                            allPcm.copyOfRange(0, chunkDurationBytes),
                            allPcm.copyOfRange(chunkDurationBytes, allPcm.size)
                        )
                    }
                    val audioStartMs = chunkStartMs
                    val audioDurationMs = (chunkDurationBytes.toLong() * 1000L) /
                        (sampleRateHz.toLong() * 2L)
                    val audioFile = File(context.cacheDir, "cinemora-speech-$audioStartMs.wav")
                    withContext(Dispatchers.IO) {
                        writeMonoPcmWav(audioFile, pcmChunk, sampleRateHz)
                    }

                    try {
                        val transcript = withContext(Dispatchers.Default) {
                            SpeechEngineRuntime.transcribe(
                                whisperModel ?: error("محرك التعرف غير جاهز."),
                                audioFile.absolutePath,
                                "auto",
                                (Runtime.getRuntime().availableProcessors() - 1).coerceIn(1, 2)
                            )
                        }

                        val segments = transcript.filter { it.text.isNotBlank() }
                        var translationLanguage: String? = null
                        if (currentSpeechSubtitleMode == "ar" && segments.isNotEmpty()) {
                            speechSubtitleStatus = "جارٍ تحديد لغة الحوار وترجمة السطور إلى العربية..."
                            val wholeChunkText = segments.joinToString(" ") { it.text }.take(1200)
                            val detectedTag = withContext(Dispatchers.IO) {
                                SpeechEngineRuntime.identifyLanguage(wholeChunkText)
                            }
                            translationLanguage = detectedTag.takeIf { it != "und" }
                            if (translationLanguage != null && translationLanguage != "ar") {
                                speechSubtitleStatus = "جارٍ تجهيز نموذج الترجمة العربية..."
                            } else if (detectedTag == "und") {
                                speechSubtitleStatus = "لم يتم التعرف على لغة الحوار بدقة؛ تظهر هذه الجمل بلغتها الأصلية."
                            }
                        }

                        for (segment in segments) {
                            val originalText = segment.text.trim()
                            if (originalText.isBlank()) continue
                            val displayText = if (
                                currentSpeechSubtitleMode == "ar" &&
                                translationLanguage != null &&
                                translationLanguage != "ar"
                            ) {
                                try {
                                    withContext(Dispatchers.IO) {
                                        SpeechEngineRuntime.translateToArabic(
                                            translationLanguage!!,
                                            originalText
                                        )
                                    }
                                } catch (_: Exception) {
                                    speechSubtitleStatus = "تعذر تنزيل نموذج الترجمة العربية حالياً؛ سأعرض الكلام بلغته الأصلية."
                                    originalText
                                }
                            } else originalText

                            if (displayText.isNotBlank()) {
                                speechCaptions.add(
                                    PlaybackSpeechCaption(
                                        startMs = audioStartMs + segment.startMs,
                                        endMs = audioStartMs + segment.endMs,
                                        text = displayText
                                    )
                                )
                                while (speechCaptions.size > 240) speechCaptions.removeAt(0)
                            }
                        }
                        if (currentSpeechSubtitleMode == "original") {
                            speechSubtitleStatus = "التعرف على الكلام باللغة الأصلية يعمل."
                        } else if (translationLanguage != null || segments.isEmpty()) {
                            speechSubtitleStatus = "الترجمة المكتوبة إلى العربية تعمل مع استمرار الصوت الأصلي."
                        }
                    } finally {
                        audioFile.delete()
                    }

                    chunkStartMs += audioDurationMs
                    sampleBuffer.reset()
                    if (remainingPcm.isNotEmpty()) sampleBuffer.write(remainingPcm)
                }
            }
        } catch (error: Exception) {
            val failureText = generateSequence(error as Throwable?) { it.cause }
                .mapNotNull { it.message }
                .joinToString(" ")
            speechSubtitleStatus = if (
                failureText.contains("APP_NOT_OWNED", ignoreCase = true) ||
                failureText.contains("SplitInstallException", ignoreCase = true)
            ) {
                "محرك الترجمة الصوتية المحلي غير متاح في نسخة APK المثبتة خارج Google Play؛ لا يمكن تنزيل حزمة speechpack بهذه النسخة. يمكنك استخدام ترجمة CC أو إرفاق ملف SRT/VTT. لم يتوقف تشغيل الفيلم."
            } else {
                "تعذّر إنشاء الترجمة من صوت الفيلم: " +
                    (error.message ?: "حدث خطأ في محرك التعرف أو نموذج اللغة.")
            }
        } finally {
            playbackSpeechCapture.enabled = false
            playbackSpeechCapture.clearPending()
            runCatching { SpeechEngineRuntime.closeTranslation() }
            whisperModel?.let { runCatching { SpeechEngineRuntime.releaseModel(it) } }
            if (currentSpeechSubtitleMode == "off") {
                speechSubtitleStatus = "الترجمة الذكية متوقفة."
            }
        }
    }

    LaunchedEffect(player, speechSubtitlesEnabled) {
        if (!speechSubtitlesEnabled) {
            displayedSpeechCaption = ""
            return@LaunchedEffect
        }
        while (isActive) {
            val position = player.currentPosition
            val activeCaption = speechCaptions.lastOrNull {
                position >= it.startMs && position <= it.endMs
            }
            displayedSpeechCaption = activeCaption?.text.orEmpty()
            while (speechCaptions.isNotEmpty() &&
                speechCaptions.first().endMs < position - 45000L
            ) {
                speechCaptions.removeAt(0)
            }
            delay(90L)
        }
    }

    LaunchedEffect(youtubeVideoId, retryToken) {
        if (youtubeVideoId != null) {
            kotlinx.coroutines.delay(25000L)
            if (!hasRenderedFirstFrame && errorMessage == null) {
                isBuffering = false
                errorMessage = "لم يبدأ YouTube التشغيل خلال المهلة. قد يحتاج الفيديو إلى تأكيد العمر أو تسجيل الدخول؛ جرّب فتحه في YouTube الرسمي."
                statusMessage = "تعذّر بدء تشغيل YouTube داخل التطبيق."
                onPlaybackResult(false)
            }
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                isLiveStream = isChannelPlayback || player.isCurrentMediaItemLive
                isPlaying = player.isPlaying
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
                isLiveStream = isChannelPlayback || player.isCurrentMediaItemLive
                isPlaying = player.isPlaying
                isBuffering = false
                errorMessage = null
                statusMessage = "ظهرت الصورة الأولى؛ الفيديو يعمل داخل CINEMORA."
            }
            override fun onIsPlayingChanged(isPlayingNow: Boolean) {
                isPlaying = isPlayingNow
                if (isPlayingNow && hasRenderedFirstFrame) {
                    statusMessage = "الفيديو قيد التشغيل داخل CINEMORA."
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                isPlaying = false
                errorMessage = "انقطع التشغيل؛ CINEMORA تحاول إعادة الاتصال تلقائياً. " +
                    describePlaybackFailure(error)
                statusMessage = "حدث انقطاع؛ جارٍ تجهيز اتصال بديل تلقائياً…"
                runtimeRecoveryMessage = statusMessage
                isBuffering = true
            }
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                tracksVersion++
            }
        }
        val analyticsListener = object : AnalyticsListener {
            override fun onVideoFrameProcessingOffset(
                eventTime: AnalyticsListener.EventTime,
                totalProcessingOffsetUs: Long,
                frameCount: Int
            ) {
                if (frameCount > 0) decodedVideoFrameCount.addAndGet(frameCount.toLong())
            }
        }
        player.addListener(listener)
        player.addAnalyticsListener(analyticsListener)
        onDispose {
            player.removeListener(listener)
            player.removeAnalyticsListener(analyticsListener)
            player.release()
        }
    }

    LaunchedEffect(player, urls, sourceDiagnostic, retryToken, preferredSourceIndex) {
        if (youtubeVideoId != null) {
            player.stop()
            errorMessage = null
            hasRenderedFirstFrame = false
            isBuffering = true
            statusMessage = "يجري تحميل مشغل YouTube الرسمي داخل CINEMORA…"
            return@LaunchedEffect
        }
        if (providerPageUrl != null) {
            player.stop()
            errorMessage = null
            hasRenderedFirstFrame = false
            isBuffering = true
            statusMessage = "يجري فتح صفحة العرض الرسمية داخل CINEMORA…"
            return@LaunchedEffect
        }
        startupValidationComplete = false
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
            startupValidationComplete = true
            onPlaybackResult(false)
        } else {
            orderedCandidates.forEachIndexed { index, candidate ->
                currentSourceIndex = candidates.indexOf(candidate).coerceAtLeast(0)
                errorMessage = null
                hasRenderedFirstFrame = false
                isBuffering = true
                statusMessage = "محاولة رابط التشغيل " + (index + 1) + " من " + candidates.size + "…"
                val uri = Uri.parse(candidate)
                val inferredMimeType = inferPlaybackMimeType(uri)
                val mediaItem = MediaItem.Builder().setUri(uri).apply {
                    inferredMimeType?.let(::setMimeType)
                    if (isChannelPlayback) {
                        // Stay a little behind the live edge so short Wi-Fi drops can be absorbed.
                        val targetOffsetMs = when (networkMode) {
                            "weak" -> 12_000L
                            "balanced" -> 8_000L
                            "data" -> 9_000L
                            else -> 6_000L
                        }
                        setLiveConfiguration(
                            MediaItem.LiveConfiguration.Builder()
                                .setTargetOffsetMs(targetOffsetMs)
                                .setMinOffsetMs(4_000L)
                                .setMaxOffsetMs(25_000L)
                                .setMinPlaybackSpeed(0.97f)
                                .setMaxPlaybackSpeed(1.03f)
                                .build()
                        )
                    }
                }.build()
                val framesBeforePlayback = decodedVideoFrameCount.get()
                isPlaying = false
                isLiveStream = isChannelPlayback || player.isCurrentMediaItemLive
                val mediaSource = if (inferredMimeType == MimeTypes.APPLICATION_M3U8) {
                    HlsMediaSource.Factory(
                        DefaultHttpDataSource.Factory()
                            .setUserAgent(requestHeaders["User-Agent"] ?: "CINEMORA-Android/0.9.9")
                            .setDefaultRequestProperties(
                                buildMap {
                                    put("Accept", "*/*")
                                    putAll(IptvM3uSupport.sanitizeHeaders(requestHeaders)
                                        .filterKeys { it != "User-Agent" })
                                }
                            )
                            .setAllowCrossProtocolRedirects(true)
                            .setConnectTimeoutMs(15_000)
                            .setReadTimeoutMs(30_000)
                    )
                        .setExtractorFactory(DefaultHlsExtractorFactory(tsExtractorFlags, true))
                        .createMediaSource(mediaItem)
                } else {
                    DefaultMediaSourceFactory(
                        DefaultHttpDataSource.Factory()
                            .setUserAgent(requestHeaders["User-Agent"] ?: "CINEMORA-Android/0.9.9")
                            .setDefaultRequestProperties(
                                buildMap {
                                    put("Accept", "*/*")
                                    putAll(IptvM3uSupport.sanitizeHeaders(requestHeaders)
                                        .filterKeys { it != "User-Agent" })
                                }
                            )
                            .setAllowCrossProtocolRedirects(true)
                            .setConnectTimeoutMs(15_000)
                            .setReadTimeoutMs(30_000),
                        DefaultExtractorsFactory().setTsExtractorFlags(tsExtractorFlags)
                    ).createMediaSource(mediaItem)
                }
                player.setMediaSource(mediaSource)
                pendingResumePositionMs?.let { resumePosition ->
                    if (!isChannelPlayback) {
                        runCatching { player.seekTo(resumePosition.coerceAtLeast(0L)) }
                    }
                }
                player.prepare()
                player.playWhenReady = true

                val outcome = withTimeoutOrNull(if (isChannelPlayback) 30_000L else 20_000L) {
                    snapshotFlow { hasRenderedFirstFrame to errorMessage }
                        .first { it.first || it.second != null }
                }
                if (outcome?.first == true) {
                    val startPosition = player.currentPosition
                    val livePlayback = isChannelPlayback || isLiveStream
                    val progressed = if (livePlayback) {
                        // Require a real sequence of decoded frames. STATE_ENDED is a failure
                        // for live TV, never proof that a live channel started successfully.
                        withTimeoutOrNull(30_000L) {
                            while (true) {
                                val additionalFrames = decodedVideoFrameCount.get() - framesBeforePlayback
                                if (player.playbackState == Player.STATE_ENDED) {
                                    return@withTimeoutOrNull false
                                }
                                if (additionalFrames >= 100L &&
                                    player.isPlaying &&
                                    player.playbackState == Player.STATE_READY
                                ) {
                                    return@withTimeoutOrNull true
                                }
                                kotlinx.coroutines.delay(250L)
                            }
                            @Suppress("UNREACHABLE_CODE")
                            false
                        } == true
                    } else {
                        withTimeoutOrNull(8_000L) {
                            while (player.currentPosition <= startPosition + 250L &&
                                player.playbackState != Player.STATE_ENDED
                            ) {
                                kotlinx.coroutines.delay(250L)
                            }
                            player.currentPosition > startPosition + 250L ||
                                player.playbackState == Player.STATE_ENDED
                        } == true
                    }
                    if (progressed) {
                        errorMessage = null
                        isBuffering = false
                        startupValidationComplete = true
                        if (!livePlayback) pendingResumePositionMs = null
                        statusMessage = if (livePlayback) {
                            "تأكد استمرار تدفق الإطارات؛ القناة تعمل داخل CINEMORA."
                        } else {
                            "ظهرت الصورة وتقدم وقت الفيديو داخل CINEMORA."
                        }
                        onPlaybackResult(true)
                        return@LaunchedEffect
                    }
                    lastFailure = if (livePlayback) {
                        "ظهرت صورة أولية، لكن لم يصل تدفق مستمر من الإطارات أو انتهى اتصال البث الحي."
                    } else {
                        "ظهرت صورة أولية لكن وقت الفيديو لم يتقدم."
                    }
                } else {
                    lastFailure = outcome?.second
                        ?: "لم تصل الصورة الأولى خلال 20 ثانية."
                }

                if (index < orderedCandidates.lastIndex) {
                    player.stop()
                    hasRenderedFirstFrame = false
                    errorMessage = null
                    isBuffering = true
                    statusMessage = "تعذّر الرابط الحالي؛ نجرب رابطاً بديلاً…"
                }
            }
            errorMessage = "فشلت تجربة " + candidates.size + " روابط تشغيل. " + lastFailure +
                (sourceDiagnostic?.let { " تشخيص المصدر: " + it } ?: "")
            statusMessage = if (isChannelPlayback) {
                "لم يستمر بث القناة؛ ستبدأ محاولة استعادة تلقائية."
            } else {
                "لم يبدأ عرض الفيديو."
            }
            isBuffering = false
            // Keep a live item attached so the watchdog can reopen it after an EOF/stall.
            if (!isChannelPlayback) player.stop()
            startupValidationComplete = true
            onPlaybackResult(false)
        }
    }

    BackHandler(enabled = true) {
        when {
            showSubtitleLanguageDialog -> {
                showSubtitleLanguageDialog = false
                pendingSubtitleUri = null
                pendingSubtitleMime = null
            }
            showSubtitleDialog -> showSubtitleDialog = false
            expandedVideo || (isChannelPlayback && isLandscape) -> {
                if (isChannelPlayback) {
                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    channelQueueVisible = false
                }
                expandedVideo = false
            }
            else -> onBack()
        }
    }

    if (showSubtitleDialog) {
        val refreshTracks = tracksVersion
        val textGroups = player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
        AlertDialog(
            onDismissRequest = { showSubtitleDialog = false },
            title = { Text("الترجمة والشرح CC", color = Color(0xFFC49AFF)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    if (textGroups.isEmpty()) {
                        Text("لا توجد مسارات ترجمة مضمّنة في هذا الفيديو حالياً.", color = Color(0xFFE4E0D8))
                    } else {
                        textGroups.forEach { group ->
                            for (trackIndex in 0 until group.length) {
                                val format = group.getTrackFormat(trackIndex)
                                val language = format.language
                                val label = format.label?.takeIf { it.isNotBlank() }
                                    ?: subtitleLanguageName(language)
                                val selected = group.isTrackSelected(trackIndex)
                                TextButton(
                                    onClick = {
                                        val override = TrackSelectionOverride(group.mediaTrackGroup, listOf(trackIndex))
                                        player.trackSelectionParameters =
                                            player.trackSelectionParameters.buildUpon()
                                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                                                .addOverride(override)
                                                .build()
                                        language?.takeIf { it.isNotBlank() }?.let {
                                            preferredSubtitleLanguage = it
                                            context.getSharedPreferences("cinemora_player_settings", android.content.Context.MODE_PRIVATE)
                                                .edit().putString("subtitle_language", it).apply()
                                        }
                                        subtitleNotice = "تم اختيار: " + label
                                        showSubtitleDialog = false
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text((if (selected) "✓ " else "") + label + " • " + subtitleLanguageName(language),
                                        color = if (selected) Color(0xFFC49AFF) else Color(0xFFE4E0D8))
                                }
                            }
                        }
                    }
                    TextButton(
                        onClick = {
                            player.trackSelectionParameters =
                                player.trackSelectionParameters.buildUpon()
                                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                    .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                                    .build()
                            subtitleNotice = "تم إيقاف الترجمة."
                            showSubtitleDialog = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("إيقاف الترجمة", color = Color(0xFFFFB7A8)) }
                    Text(subtitleNotice, color = Color(0xFFA99FBD), fontSize = 10.sp)
                }
            },
            confirmButton = { TextButton(onClick = { showSubtitleDialog = false }) { Text("إغلاق") } },
            containerColor = Color(0xFF151021),
            titleContentColor = Color(0xFFF0EAF8),
            textContentColor = Color(0xFFE4E0D8)
        )
    }

    if (showSubtitleLanguageDialog) {
        AlertDialog(
            onDismissRequest = {
                showSubtitleLanguageDialog = false
                pendingSubtitleUri = null
                pendingSubtitleMime = null
            },
            title = { Text("لغة ملف الترجمة", color = Color(0xFFC49AFF)) },
            text = { Text("اختر لغة ملف الترجمة المرفق. سيُربط بالفيديو الحالي فقط.", color = Color(0xFFE4E0D8)) },
            confirmButton = {
                Row {
                    TextButton(onClick = {
                        val uri = pendingSubtitleUri
                        val mime = pendingSubtitleMime
                        if (uri != null && mime != null) {
                            val attached = attachExternalSubtitle(player, uri, mime, "ar")
                            subtitleNotice = if (attached) "أُرفق ملف الترجمة العربية. يجري تجهيز الفيديو." else "شغّل الفيديو أولاً ثم أرفق ملف الترجمة."
                            if (attached) {
                                preferredSubtitleLanguage = "ar"
                                context.getSharedPreferences("cinemora_player_settings", android.content.Context.MODE_PRIVATE)
                                    .edit().putString("subtitle_language", "ar").apply()
                            }
                        }
                        pendingSubtitleUri = null
                        pendingSubtitleMime = null
                        showSubtitleLanguageDialog = false
                    }) { Text("العربية") }
                    TextButton(onClick = {
                        val uri = pendingSubtitleUri
                        val mime = pendingSubtitleMime
                        if (uri != null && mime != null) {
                            val attached = attachExternalSubtitle(player, uri, mime, "en")
                            subtitleNotice = if (attached) "تم إرفاق ترجمة English ويجري تجهيز الفيديو." else "شغّل الفيديو أولاً ثم أرفق ملف الترجمة."
                            if (attached) {
                                preferredSubtitleLanguage = "en"
                                context.getSharedPreferences("cinemora_player_settings", android.content.Context.MODE_PRIVATE)
                                    .edit().putString("subtitle_language", "en").apply()
                            }
                        }
                        pendingSubtitleUri = null
                        pendingSubtitleMime = null
                        showSubtitleLanguageDialog = false
                    }) { Text("English") }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showSubtitleLanguageDialog = false
                    pendingSubtitleUri = null
                    pendingSubtitleMime = null
                }) { Text("إلغاء") }
            },
            containerColor = Color(0xFF151021),
            titleContentColor = Color(0xFFF0EAF8)
        )
    }

    if (showQualityDialog) {
        val videoGroups = player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
        AlertDialog(
            onDismissRequest = { showQualityDialog = false },
            title = { Text("جودة الفيديو", color = Color(0xFFC49AFF)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
                            .build()
                        showQualityDialog = false
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text("تلقائية (اختيار المشغل)", color = Color(0xFFC49AFF))
                    }
                    videoGroups.forEach { group ->
                        for (index in 0 until group.length) {
                            val format = group.getTrackFormat(index)
                            val label = if (format.height > 0) {
                                "${format.height}p" + if (format.bitrate > 0) " • ${format.bitrate / 1000} kbps" else ""
                            } else {
                                format.label?.takeIf { it.isNotBlank() } ?: "مسار فيديو ${index + 1}"
                            }
                            TextButton(onClick = {
                                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
                                    .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                                    .addOverride(TrackSelectionOverride(group.mediaTrackGroup, listOf(index)))
                                    .build()
                                showQualityDialog = false
                            }, modifier = Modifier.fillMaxWidth()) {
                                Text(label, color = Color(0xFFE4E0D8))
                            }
                        }
                    }
                    if (videoGroups.isEmpty() || videoGroups.all { it.length == 0 }) {
                        Text("هذا المصدر لا يعرض مسارات جودة يمكن اختيارها يدوياً.", color = Color(0xFFA99FBD))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showQualityDialog = false }) { Text("إغلاق") } },
            containerColor = Color(0xFF151021)
        )
    }

    if (showAdvancedPlayerDialog) {
        AlertDialog(
            onDismissRequest = { showAdvancedPlayerDialog = false },
            title = { Text("أدوات المشغل الاحترافية", color = Color(0xFFC49AFF)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!isChannelPlayback) {
                        Text("سرعة التشغيل", color = Color(0xFFE4E0D8), fontWeight = FontWeight.Bold)
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { speed ->
                                val label = if (speed == 1f) "1×" else speed.toString() + "×"
                                FilterChip(
                                    selected = playbackSpeed == speed,
                                    onClick = {
                                        playbackSpeed = speed
                                        playerSettings.edit().putFloat("playback_speed", speed).apply()
                                        runCatching { player.setPlaybackParameters(PlaybackParameters(speed)) }
                                    },
                                    label = { Text(label, fontSize = 10.sp) }
                                )
                            }
                        }
                    } else {
                        Text(
                            "سرعة البث المباشر تُدار تلقائياً للحفاظ على مزامنة القناة.",
                            color = Color(0xFFA99FBD),
                            fontSize = 11.sp
                        )
                    }
                    Divider(color = Color(0xFF38264F))
                    Text("مؤقت النوم", color = Color(0xFFE4E0D8), fontWeight = FontWeight.Bold)
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(15, 30, 45, 60, 90).forEach { minutes ->
                            FilterChip(
                                selected = sleepTimerMinutes == minutes,
                                onClick = { sleepTimerMinutes = minutes },
                                label = { Text(minutes.toString() + " د", fontSize = 10.sp) }
                            )
                        }
                    }
                    TextButton(
                        onClick = { sleepTimerMinutes = 0 },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("إلغاء مؤقت النوم", color = Color(0xFFC49AFF)) }
                    if (sleepTimerRemainingSeconds > 0L) {
                        Text(
                            "الوقت المتبقي: " + (sleepTimerRemainingSeconds / 60L).toString() + ":" +
                                (sleepTimerRemainingSeconds % 60L).toString().padStart(2, '0'),
                            color = Color(0xFF8AD0A5),
                            fontSize = 12.sp
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            showAdvancedPlayerDialog = false
                            showPlayerStatsDialog = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("إحصائيات البث والتشخيص") }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAdvancedPlayerDialog = false }) { Text("تم") }
            },
            containerColor = Color(0xFF151021)
        )
    }

    if (showPlayerStatsDialog) {
        val selectedVideoGroup = player.currentTracks.groups.firstOrNull { group ->
            group.type == C.TRACK_TYPE_VIDEO &&
                (0 until group.length).any { trackIndex -> group.isTrackSelected(trackIndex) }
        }
        val selectedVideoFormat = selectedVideoGroup?.let { group ->
            val selectedIndex = (0 until group.length).firstOrNull { group.isTrackSelected(it) } ?: 0
            group.getTrackFormat(selectedIndex)
        }
        val selectedAudioGroup = player.currentTracks.groups.firstOrNull { group ->
            group.type == C.TRACK_TYPE_AUDIO &&
                (0 until group.length).any { trackIndex -> group.isTrackSelected(trackIndex) }
        }
        val selectedAudioFormat = selectedAudioGroup?.let { group ->
            val selectedIndex = (0 until group.length).firstOrNull { group.isTrackSelected(it) } ?: 0
            group.getTrackFormat(selectedIndex)
        }
        val bufferAheadSeconds = ((player.bufferedPosition - player.currentPosition).coerceAtLeast(0L)) / 1_000f
        val stateLabel = when (player.playbackState) {
            Player.STATE_IDLE -> "انتظار"
            Player.STATE_BUFFERING -> "تحميل"
            Player.STATE_READY -> if (player.isPlaying) "يعمل" else "جاهز/متوقف مؤقتاً"
            Player.STATE_ENDED -> "انتهى"
            else -> "غير معروف"
        }
        AlertDialog(
            onDismissRequest = { showPlayerStatsDialog = false },
            title = { Text("إحصائيات المشغل", color = Color(0xFFC49AFF)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    key(statsRefreshTick) {
                        Text("التشخيص المباشر • يتحدث تلقائياً", color = Color(0xFF8AD0A5), fontSize = 10.sp)
                    }
                    Text("الحالة: " + stateLabel, color = Color(0xFFE4E0D8))
                    Text(
                        "الصورة: " + (selectedVideoFormat?.let { format ->
                            val dimensions = if (format.width > 0 && format.height > 0) {
                                format.width.toString() + "×" + format.height.toString()
                            } else "الدقة غير معلومة"
                            val bitrate = if (format.bitrate > 0) " • " + (format.bitrate / 1_000) + " kbps" else ""
                            dimensions + bitrate
                        } ?: "لم يتم اختيار مسار فيديو بعد"),
                        color = Color(0xFFE4E0D8)
                    )
                    Text(
                        "الترميز: " + (selectedVideoFormat?.codecs ?: selectedVideoFormat?.sampleMimeType ?: "غير متاح"),
                        color = Color(0xFFE4E0D8)
                    )
                    Text(
                        "الصوت: " + (selectedAudioFormat?.label ?: selectedAudioFormat?.language ?: selectedAudioFormat?.sampleMimeType ?: "غير متاح"),
                        color = Color(0xFFE4E0D8)
                    )
                    Text(
                        "المخزن المؤقت أمام التشغيل: " + String.format(Locale.ROOT, "%.1f", bufferAheadSeconds) + " ثانية",
                        color = Color(0xFFE4E0D8)
                    )
                    Text("سرعة التشغيل: " + player.playbackParameters.speed + "×", color = Color(0xFFE4E0D8))
                    Text("نمط الشبكة: " + networkMode, color = Color(0xFFE4E0D8))
                    Text("محاولات الاستعادة التلقائية: " + automaticRecoveryCount, color = Color(0xFFE4E0D8))
                    Text(
                        "الإطارات المفكوكة: " + decodedVideoFrameCount.get(),
                        color = Color(0xFFA99FBD),
                        fontSize = 11.sp
                    )
                    Text(
                        "رقم المصدر الحالي: " + (currentSourceIndex + 1),
                        color = Color(0xFFA99FBD),
                        fontSize = 11.sp
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showPlayerStatsDialog = false }) { Text("إغلاق") }
            },
            containerColor = Color(0xFF151021)
        )
    }

    if (showAudioDialog) {
        val audioGroups = player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
        AlertDialog(
            onDismissRequest = { showAudioDialog = false },
            title = { Text("مسار الصوت", color = Color(0xFFC49AFF)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    audioGroups.forEach { group ->
                        for (index in 0 until group.length) {
                            val format = group.getTrackFormat(index)
                            val label = format.label?.takeIf { it.isNotBlank() }
                                ?: subtitleLanguageName(format.language)
                            TextButton(onClick = {
                                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                                    .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                                    .addOverride(TrackSelectionOverride(group.mediaTrackGroup, listOf(index)))
                                    .build()
                                showAudioDialog = false
                            }, modifier = Modifier.fillMaxWidth()) {
                                Text(label, color = Color(0xFFE4E0D8))
                            }
                        }
                    }
                    if (audioGroups.isEmpty()) {
                        Text("لا توجد مسارات صوت إضافية يتيحها المصدر.", color = Color(0xFFA99FBD))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAudioDialog = false }) { Text("إغلاق") } },
            containerColor = Color(0xFF151021)
        )
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        if (expandedVideo) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                CinemoraPlaybackSurface(
                    player = player,
                    youtubeVideoId = youtubeVideoId,
                    providerPageUrl = providerPageUrl,
                    retryToken = retryToken,
                    modifier = Modifier.fillMaxSize().pointerInteropFilter { event ->
                        val displayWidth = context.resources.displayMetrics.widthPixels.toFloat().coerceAtLeast(1f)
                        val displayHeight = context.resources.displayMetrics.heightPixels.toFloat().coerceAtLeast(1f)
                        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
                        when (event.actionMasked) {
                            MotionEvent.ACTION_DOWN -> {
                                gestureStartX = event.x
                                gestureStartY = event.y
                                gestureLastY = event.y
                                gestureMode = 0
                                gestureMoved = false
                                longPressTriggered = false
                                fastForwardActive = false
                                longPressTask?.let(gestureHandler::removeCallbacks)
                                val task = Runnable {
                                    if (gestureMode == 0 && !gestureMoved) {
                                        longPressTriggered = true
                                        val canFastForward = youtubeVideoId == null &&
                                            providerPageUrl == null &&
                                            player.isCurrentMediaItemSeekable &&
                                            player.duration > 0L
                                        if (canFastForward) {
                                            runCatching {
                                                player.setPlaybackParameters(PlaybackParameters(2f))
                                                fastForwardActive = true
                                                gestureFeedbackText = "تقديم سريع ×2"
                                            }.onFailure {
                                                gestureFeedbackText = "التقديم السريع غير متاح لهذا المصدر"
                                            }
                                        } else {
                                            gestureFeedbackText = if (isChannelPlayback) {
                                                "البث المباشر لا يدعم التقديم"
                                            } else {
                                                "هذا المصدر لا يدعم التقديم"
                                            }
                                        }
                                        overlayControlsVisible = true
                                    }
                                }
                                longPressTask = task
                                gestureHandler.postDelayed(task, ViewConfiguration.getLongPressTimeout().toLong())
                                true
                            }
                            MotionEvent.ACTION_MOVE -> {
                                val dx = event.x - gestureStartX
                                val dyFromStart = event.y - gestureStartY
                                if (gestureMode == 0 &&
                                    kotlin.math.hypot(dx.toDouble(), dyFromStart.toDouble()) > touchSlop
                                ) {
                                    longPressTask?.let(gestureHandler::removeCallbacks)
                                    gestureMoved = true
                                    gestureMode = if (kotlin.math.abs(dx) > kotlin.math.abs(dyFromStart)) {
                                        3
                                    } else if (gestureStartX < displayWidth / 2f) {
                                        1
                                    } else {
                                        2
                                    }
                                    overlayControlsVisible = true
                                }

                                if (gestureMode == 1 || gestureMode == 2) {
                                    val deltaY = event.y - gestureLastY
                                    if (kotlin.math.abs(deltaY) > 0.1f) {
                                        if (gestureMode == 1) {
                                            val next = (currentWindowBrightness - deltaY / displayHeight).coerceIn(0.05f, 1f)
                                            currentWindowBrightness = next
                                            activity?.window?.let { window ->
                                                val params = window.attributes
                                                params.screenBrightness = next
                                                window.attributes = params
                                            }
                                            gestureFeedbackText = "السطوع " + (next * 100f).toInt() + "%"
                                        } else {
                                            val nextFraction = (volumeFraction - deltaY / displayHeight).coerceIn(0f, 1f)
                                            volumeFraction = nextFraction
                                            val nextVolume = (nextFraction * maxMusicVolume).toInt().coerceIn(0, maxMusicVolume)
                                            if (audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) != nextVolume) {
                                                runCatching {
                                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, nextVolume, 0)
                                                }
                                            }
                                            gestureFeedbackText = "الصوت " + (nextFraction * 100f).toInt() + "%"
                                        }
                                    }
                                    gestureLastY = event.y
                                }
                                true
                            }
                            MotionEvent.ACTION_UP -> {
                                longPressTask?.let(gestureHandler::removeCallbacks)
                                if (fastForwardActive) {
                                    runCatching { player.setPlaybackParameters(PlaybackParameters(1f)) }
                                    fastForwardActive = false
                                }
                                if (gestureMode == 0 && !longPressTriggered && !gestureMoved) {
                                    overlayControlsVisible = !overlayControlsVisible
                                    if (isChannelPlayback) channelQueueVisible = !channelQueueVisible
                                } else if (gestureMode == 3 && !longPressTriggered) {
                                    val totalDx = event.x - gestureStartX
                                    if (isChannelPlayback) {
                                        val threshold = 70f * context.resources.displayMetrics.density
                                        if (totalDx <= -threshold && (channelPosition ?: 0) < channelCount - 1) {
                                            onChannelStep(1)
                                            gestureFeedbackText = "القناة التالية"
                                            channelQueueVisible = true
                                        } else if (totalDx >= threshold && (channelPosition ?: 0) > 0) {
                                            onChannelStep(-1)
                                            gestureFeedbackText = "القناة السابقة"
                                            channelQueueVisible = true
                                        } else if (kotlin.math.abs(totalDx) >= threshold) {
                                            gestureFeedbackText = "لا توجد قناة أخرى بهذا الاتجاه"
                                        }
                                    } else if (player.isCurrentMediaItemSeekable && player.duration > 0L) {
                                        val deltaMs = ((-totalDx / displayWidth) * 90_000f).toLong()
                                        val target = (player.currentPosition + deltaMs).coerceIn(0L, player.duration)
                                        player.seekTo(target)
                                        gestureFeedbackText = if (deltaMs >= 0L) {
                                            "تقديم " + (kotlin.math.abs(deltaMs) / 1000L) + " ثانية"
                                        } else {
                                            "ترجيع " + (kotlin.math.abs(deltaMs) / 1000L) + " ثانية"
                                        }
                                    }
                                }
                                gestureMode = 0
                                gestureMoved = false
                                longPressTriggered = false
                                true
                            }
                            MotionEvent.ACTION_CANCEL -> {
                                longPressTask?.let(gestureHandler::removeCallbacks)
                                if (fastForwardActive) {
                                    runCatching { player.setPlaybackParameters(PlaybackParameters(1f)) }
                                    fastForwardActive = false
                                }
                                gestureMode = 0
                                gestureMoved = false
                                longPressTriggered = false
                                true
                            }
                            else -> true
                        }
                    },
                    resizeMode = videoResizeMode,
                    onYouTubePlaying = {
                        hasRenderedFirstFrame = true
                        isBuffering = false
                        errorMessage = null
                        statusMessage = "بدأ تشغيل الفيلم من قناة YouTube الرسمية."
                        onPlaybackResult(true)
                    },
                    onYouTubeError = { code ->
                        hasRenderedFirstFrame = false
                        isBuffering = false
                        errorMessage = when (code) {
                            "152" -> "أبلغ YouTube عن خطأ 152 أثناء التضمين. لا يثبت هذا وحده أن الفيديو محذوف أو أن مالكه منع التضمين؛ افتح المصدر الرسمي أو جرّب عنواناً آخر."
                            "153" -> "لم تصل بيانات HTTP Referer التي يتطلبها مشغل YouTube. افتح المصدر الرسمي أو أعد المحاولة بعد تحديث التطبيق."
                            "101", "150" -> "مالك الفيديو منع تشغيله داخل المشغلات المضمنة. افتحه من YouTube الرسمي."
                            "100" -> "الفيديو محذوف أو خاص أو غير متاح."
                            "AUTOPLAY_BLOCKED" -> "المتصفح منع التشغيل التلقائي؛ اضغط زر التشغيل داخل الفيديو."
                            else -> "تعذّر التضمين داخل التطبيق (YouTube $code). قد يتطلب الفيديو التحقق من العمر أو تسجيل الدخول؛ افتحه من YouTube الرسمي."
                        }
                        statusMessage = "تعذر تشغيل مصدر YouTube المضمن."
                        onPlaybackResult(false)
                    },
                    onProviderPageReady = {
                        isBuffering = false
                        errorMessage = null
                        statusMessage = "فتحت صفحة " + providerName + " الرسمية. اضغط تشغيل داخل مشغل الموقع؛ لم يُسجَّل التشغيل كاختبار ناجح تلقائياً."
                    },
                    onProviderError = { detail ->
                        isBuffering = false
                        errorMessage = "تعذّر فتح صفحة " + providerName + ": " + detail
                        statusMessage = "قد تحتاج الصفحة إلى المتصفح الرسمي أو تكون مقيدة جغرافياً."
                    }
                )
                if (gestureFeedbackText != null) {
                    Surface(
                        modifier = Modifier.align(Alignment.Center),
                        color = Color(0xE61B1724),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            gestureFeedbackText.orEmpty(),
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                if ((overlayControlsVisible || !isPlaying) && youtubeVideoId == null && providerPageUrl == null) {
                    Surface(
                        modifier = Modifier.align(Alignment.Center),
                        color = Color(0xB8171A22),
                        shape = RoundedCornerShape(50.dp)
                    ) {
                        TextButton(
                            onClick = {
                                if (isPlaying) player.pause() else player.play()
                                overlayControlsVisible = true
                            },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                if (isPlaying) "Ⅱ" else "▶",
                                color = Color(0xFFC49AFF),
                                fontSize = 25.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (isLiveStream && hasRenderedFirstFrame) {
                        Surface(
                            modifier = Modifier.align(Alignment.TopStart).padding(14.dp),
                            color = Color(0xE61D3329),
                            shape = RoundedCornerShape(50.dp)
                        ) {
                            Text("● LIVE", modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                color = Color(0xFF8AD0A5), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                if (speechSubtitlesEnabled && displayedSpeechCaption.isNotBlank()) {
                    Surface(
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(0.92f)
                            .padding(bottom = if (isChannelPlayback && channelQueueVisible) 94.dp else 26.dp),
                        color = Color(0xD9000000),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            displayedSpeechCaption,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 24.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                if (overlayControlsVisible && youtubeVideoId == null && providerPageUrl == null) {
                    Surface(
                        modifier = Modifier.align(Alignment.TopEnd).padding(14.dp),
                        color = Color(0xE6111A26),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(
                            Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            TextButton(onClick = { showSubtitleDialog = true }) {
                                Text("CC", color = Color(0xFFC49AFF))
                            }
                            TextButton(onClick = { showAudioDialog = true }) {
                                Text("الصوت", color = Color(0xFFC49AFF))
                            }
                            TextButton(onClick = { showQualityDialog = true }) {
                                Text("الجودة", color = Color(0xFFC49AFF))
                            }
                            TextButton(onClick = { showAdvancedPlayerDialog = true }) {
                                Text("PRO", color = Color(0xFFC49AFF))
                            }
                        }
                    }
                }
                if (isChannelPlayback && (channelQueueVisible || overlayControlsVisible)) {
                    Surface(
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 14.dp),
                        color = Color(0xE6111A26),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            channelTitles.forEachIndexed { index, channelName ->
                                Surface(
                                    color = if (index == selectedChannelIndex) Color(0xFFC49AFF) else Color(0xFF241833),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.clickable {
                                        onSelectChannel(index)
                                        channelQueueVisible = isLandscape
                                    }
                                ) {
                                    Text(
                                        channelName,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                        color = if (index == selectedChannelIndex) Color(0xFF090610) else Color(0xFFF0EAF8),
                                        fontSize = 12.sp,
                                        fontWeight = if (index == selectedChannelIndex) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
                Button(
                    onClick = {
                        if (isChannelPlayback) {
                            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                            expandedVideo = false
                        } else expandedVideo = false
                    },
                    modifier = Modifier.align(Alignment.TopStart).padding(14.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xDD171920),
                        contentColor = Color(0xFFF0EAF8)
                    )
                ) {
                    Text(if (isChannelPlayback) "العودة للوضع العمودي" else "العودة إلى التفاصيل")
                }
            }
        } else {
            Column(
                Modifier.fillMaxSize()
                    .background(Color(0xFF090610))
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
                            color = Color(0xFFC49AFF),
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            "مشغل العرض السينمائي",
                            color = Color(0xFFA99FBD),
                            fontSize = 11.sp
                        )
                    }
                    OutlinedButton(
                        onClick = onBack,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = Color(0xFFF0EAF8)
                        )
                    ) {
                        Text("رجوع")
                    }
                }

                Card(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF151021))
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            "الآن تشاهد",
                            color = Color(0xFFC49AFF),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            title,
                            color = Color(0xFFF0EAF8),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 25.sp
                        )
                        Text(
                            when {
                                youtubeVideoId != null -> "مشغل YouTube الرسمي مضمّن داخل CINEMORA"
                                providerPageUrl != null -> "صفحة " + providerName + " داخل CINEMORA"
                                else -> "تشغيل مباشر داخل تطبيق CINEMORA"
                            },
                            color = Color(0xFFA99FBD),
                            fontSize = 11.sp
                        )
                        if (isChannelPlayback) {
                            OutlinedButton(
                                onClick = {
                                    activity?.requestedOrientation = if (isLandscape)
                                        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                    else ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                                    expandedVideo = !isLandscape
                                    channelQueueVisible = true
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFC49AFF))
                            ) { Text(if (isLandscape) "العودة للوضع العمودي" else "تدوير الشاشة إلى الوضع الأفقي") }
                        }
                        if (channelPosition != null && channelCount > 0) {
                            Row(
                                Modifier.fillMaxWidth().padding(top = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onChannelStep(-1) },
                                    enabled = channelPosition > 0,
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 7.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFC49AFF))
                                ) { Text("القناة السابقة", fontSize = 11.sp) }
                                Text(
                                    "القناة ${channelPosition + 1} / $channelCount",
                                    color = Color(0xFFF0EAF8),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                OutlinedButton(
                                    onClick = { onChannelStep(1) },
                                    enabled = channelPosition < channelCount - 1,
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 7.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFC49AFF))
                                ) { Text("القناة التالية", fontSize = 11.sp) }
                            }
                        }
                        if (queuePosition != null && queueTitles.size > 1) {
                            val queueStart = (queuePosition - 3).coerceIn(
                                0, (queueTitles.size - 7).coerceAtLeast(0)
                            )
                            val queueEnd = minOf(queueStart + 7, queueTitles.size)
                            Column(
                                Modifier.fillMaxWidth().padding(top = 9.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(queueContentType, color = Color(0xFFC49AFF),
                                        fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Text("${queuePosition + 1} / ${queueTitles.size}",
                                        color = Color(0xFFA99FBD), fontSize = 10.sp)
                                }
                                Row(
                                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    (queueStart until queueEnd).forEach { index ->
                                        Surface(
                                            color = if (index == queuePosition) Color(0xFF392451) else Color(0xFF241833),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.clickable { onQueueSelect(index) }
                                        ) {
                                            Text(
                                                queueTitles[index],
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                color = if (index == queuePosition) Color(0xFFF0EAF8) else Color(0xFFA99FBD),
                                                fontSize = 10.sp,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Box(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black)
                        .pointerInteropFilter { event ->
                            if (event.actionMasked == MotionEvent.ACTION_UP) {
                                overlayControlsVisible = !overlayControlsVisible
                                if (isChannelPlayback) channelQueueVisible = !channelQueueVisible
                            }
                            false
                        }
                ) {
                    CinemoraPlaybackSurface(
                        player = player,
                        youtubeVideoId = youtubeVideoId,
                        providerPageUrl = providerPageUrl,
                        retryToken = retryToken,
                        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                        resizeMode = videoResizeMode,
                        onYouTubePlaying = {
                            hasRenderedFirstFrame = true
                            isBuffering = false
                            errorMessage = null
                            statusMessage = "بدأ تشغيل الفيلم من قناة YouTube الرسمية."
                            onPlaybackResult(true)
                        },
                        onYouTubeError = { code ->
                            hasRenderedFirstFrame = false
                            isBuffering = false
                            errorMessage = when (code) {
                            "152" -> "أبلغ YouTube عن خطأ 152 أثناء التضمين. لا يثبت هذا وحده أن الفيديو محذوف أو أن مالكه منع التضمين؛ افتح المصدر الرسمي أو جرّب عنواناً آخر."
                            "153" -> "لم تصل بيانات HTTP Referer التي يتطلبها مشغل YouTube. افتح المصدر الرسمي أو أعد المحاولة بعد تحديث التطبيق."
                            "101", "150" -> "مالك الفيديو منع تشغيله داخل المشغلات المضمنة. افتحه من YouTube الرسمي."
                            "100" -> "الفيديو محذوف أو خاص أو غير متاح."
                            "AUTOPLAY_BLOCKED" -> "المتصفح منع التشغيل التلقائي؛ اضغط زر التشغيل داخل الفيديو."
                            else -> "تعذّر التضمين داخل التطبيق (YouTube $code). قد يتطلب الفيديو التحقق من العمر أو تسجيل الدخول؛ افتحه من YouTube الرسمي."
                        }
                            statusMessage = "تعذر تشغيل مصدر YouTube المضمن."
                            onPlaybackResult(false)
                        },
                        onProviderPageReady = {
                            isBuffering = false
                            errorMessage = null
                            statusMessage = "فتحت صفحة " + providerName + " الرسمية. اضغط تشغيل داخل مشغل الموقع؛ لم يُسجَّل التشغيل كاختبار ناجح تلقائياً."
                        },
                        onProviderError = { detail ->
                            isBuffering = false
                            errorMessage = "تعذّر فتح صفحة " + providerName + ": " + detail
                            statusMessage = "قد تحتاج الصفحة إلى المتصفح الرسمي أو تكون مقيدة جغرافياً."
                        }
                    )
                    if ((overlayControlsVisible || !isPlaying) &&
                        youtubeVideoId == null && providerPageUrl == null && !isBuffering
                    ) {
                        Surface(
                            modifier = Modifier.align(Alignment.Center),
                            color = Color(0xB8171A22),
                            shape = RoundedCornerShape(50.dp)
                        ) {
                            TextButton(
                                onClick = {
                                    if (isPlaying) player.pause() else player.play()
                                    overlayControlsVisible = true
                                },
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    if (isPlaying) "Ⅱ" else "▶",
                                    color = Color(0xFFC49AFF),
                                    fontSize = 25.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    if (overlayControlsVisible && isLiveStream && isChannelPlayback) {
                        Surface(
                            modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
                            color = Color(0xE61D3329),
                            shape = RoundedCornerShape(50.dp)
                        ) {
                            Text(
                                "● LIVE",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                color = Color(0xFF8AD0A5),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (isChannelPlayback && channelQueueVisible) {
                        Surface(
                            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                                .padding(horizontal = 7.dp, vertical = 7.dp),
                            color = Color(0xE6111A26),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 7.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                channelTitles.forEachIndexed { index, channelName ->
                                    Surface(
                                        color = if (index == selectedChannelIndex) Color(0xFFC49AFF) else Color(0xFF241833),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.clickable {
                                            onSelectChannel(index)
                                            channelQueueVisible = false
                                        }
                                    ) {
                                        Text(
                                            channelName,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                            color = if (index == selectedChannelIndex) Color(0xFF090610) else Color(0xFFF0EAF8),
                                            fontSize = 11.sp,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (speechSubtitlesEnabled && displayedSpeechCaption.isNotBlank()) {
                        Surface(
                            modifier = Modifier.align(Alignment.BottomCenter)
                                .fillMaxWidth(0.94f).padding(bottom = if (isChannelPlayback && channelQueueVisible) 76.dp else 8.dp),
                            color = Color(0xD9000000),
                            shape = RoundedCornerShape(9.dp)
                        ) {
                            Text(
                                displayedSpeechCaption,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 21.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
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
                                    color = Color(0xFFC49AFF),
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    "جارٍ الاتصال بالمصدر…",
                                    color = Color(0xFFF0EAF8),
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                if (youtubeVideoId == null && providerPageUrl == null) {
                    Column(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF151021))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val seekableLiveWindow = (isChannelPlayback || isLiveStream) &&
                            player.isCurrentMediaItemSeekable && player.duration >= 1_000L
                        val durationMs = when {
                            player.duration < 1_000L -> 0L
                            (isChannelPlayback || isLiveStream) && !seekableLiveWindow -> 0L
                            else -> player.duration.coerceAtLeast(0L)
                        }
                        if (durationMs > 0L) {
                        Slider(
                            value = if (durationMs > 0L) playbackPositionMs.coerceIn(0L, durationMs).toFloat() else 0f,
                            onValueChange = { playbackPositionMs = it.toLong() },
                            onValueChangeFinished = {
                                if (durationMs > 0L) player.seekTo(playbackPositionMs.coerceIn(0L, durationMs))
                            },
                            valueRange = 0f..(durationMs.coerceAtLeast(1L).toFloat()),
                            enabled = durationMs > 0L,
                            colors = SliderDefaults.colors(
                                thumbColor = Color(0xFFC49AFF),
                                activeTrackColor = Color(0xFFC49AFF),
                                inactiveTrackColor = Color(0xFF454650)
                            )
                        )
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                String.format(Locale.ROOT, "%02d:%02d", playbackPositionMs / 60000L, (playbackPositionMs / 1000L) % 60L),
                                color = Color(0xFFA99FBD), fontSize = 10.sp
                            )
                            Text(
                                String.format(Locale.ROOT, "%02d:%02d", durationMs / 60000L, (durationMs / 1000L) % 60L),
                                color = Color(0xFFA99FBD), fontSize = 10.sp
                            )
                        }
                        } else if (hasRenderedFirstFrame) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = Color(0xFF1D3329),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("● LIVE", color = Color(0xFF8AD0A5), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text("بث مباشر • المصدر لا يتيح الإرجاع", color = Color(0xFFB9C9BE), fontSize = 10.sp)
                                }
                            }
                        } else {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = Color(0xFF241833),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    if (isBuffering) "جارٍ الاتصال بالمصدر وتحميل الفيديو..." else "في انتظار أول إطار فيديو...",
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    color = Color(0xFFC49AFF),
                                    fontSize = 11.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                        if (overlayControlsVisible || !isPlaying) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            if (durationMs > 0L) TextButton(onClick = {
                                player.seekTo((player.currentPosition - 10_000L).coerceAtLeast(0L))
                            }) { Text("−10 ث", color = Color(0xFFC49AFF)) }

                            if (durationMs > 0L) TextButton(onClick = {
                                player.seekTo((player.currentPosition + 10_000L).coerceAtMost(durationMs))
                            }) { Text("+10 ث", color = Color(0xFFC49AFF)) }
                        }
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showQualityDialog = true },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFC49AFF))
                                ) { Text("الجودة", maxLines = 1, softWrap = false) }
                                OutlinedButton(
                                    onClick = { showAudioDialog = true },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFC49AFF))
                                ) { Text("الصوت", maxLines = 1, softWrap = false) }
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { expandedVideo = true },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFC49AFF))
                                ) { Text("ملء الشاشة", maxLines = 1, softWrap = false) }
                                OutlinedButton(
                                    onClick = {
                                        videoResizeMode = when (videoResizeMode) {
                                            AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                                        }
                                    },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFC49AFF))
                                ) {
                                    Text(
                                        when (videoResizeMode) {
                                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "تكبير"
                                            AspectRatioFrameLayout.RESIZE_MODE_FILL -> "ملء"
                                            else -> "ملاءمة"
                                        },
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = { showAdvancedPlayerDialog = true },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFC49AFF))
                            ) { Text("أدوات المشغل الاحترافية", maxLines = 1) }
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
                            else -> Color(0xFF241833)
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
                                isBuffering -> Color(0xFFC49AFF)
                                hasRenderedFirstFrame -> Color(0xFF8AD0A5)
                                else -> Color(0xFFB9B5AC)
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                    Text(
                        when {
                            youtubeVideoId != null -> "مصدر YouTube الرسمي"
                            providerPageUrl != null -> "صفحة " + providerName
                            else -> "المصدر ${(currentSourceIndex + 1).coerceAtMost(urls.filter { it.startsWith("https://") || it.startsWith("http://") }.distinct().size.coerceAtLeast(1))} / ${urls.filter { it.startsWith("https://") || it.startsWith("http://") }.distinct().size.coerceAtLeast(1)}"
                        },
                        color = Color(0xFFA99FBD),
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
                            if (youtubeVideoId != null || providerPageUrl != null) {
                                OutlinedButton(
                                    onClick = {
                                        val target = if (youtubeVideoId != null)
                                            "https://www.youtube.com/watch?v=" + youtubeVideoId
                                        else providerPageUrl.orEmpty()
                                        runCatching {
                                            openOfficialProvider(
                                                context,
                                                target,
                                                if (youtubeVideoId != null) "YouTube" else providerName
                                            )
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = Color(0xFFC49AFF)
                                    )
                                ) {
                                    Text(
                                        when {
                                            youtubeVideoId != null -> "فتح الفيلم في تطبيق YouTube"
                                            providerName == "Plex" -> "فتح الفيلم في تطبيق Plex"
                                            else -> "فتح صفحة " + providerName + " في المتصفح"
                                        }
                                    )
                                }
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
                                        containerColor = Color(0xFFC49AFF),
                                        contentColor = Color(0xFF090610)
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
                                        contentColor = Color(0xFFC49AFF)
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

                if (youtubeVideoId == null && providerPageUrl == null) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                    OutlinedButton(
                        onClick = { showSubtitleDialog = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFC49AFF))
                    ) { Text("الترجمة CC") }
                    OutlinedButton(
                        onClick = { subtitleFilePicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFC49AFF))
                    ) { Text("إرفاق SRT / VTT") }
                    }
                    OutlinedButton(
                        onClick = {
                            speechModelPicker.launch(
                                arrayOf("application/octet-stream", "application/x-binary", "*/*")
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFC49AFF))
                    ) { Text("استيراد نموذج التعرف الصوتي من الجهاز") }
                    Text(
                        selectedSpeechModelName,
                        color = Color(0xFFA99FBD),
                        fontSize = 9.sp,
                        maxLines = 1
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = smartSubtitleMode == "off",
                            onClick = {
                                smartSubtitleMode = "off"
                                playerSettings.edit().putString(speechModePreferenceKey, "off").apply()
                            },
                            label = { Text("إيقاف", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = smartSubtitleMode == "original",
                            onClick = {
                                smartSubtitleMode = "original"
                                playerSettings.edit().putString(speechModePreferenceKey, "original").apply()
                            },
                            label = { Text("النص الأصلي", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = smartSubtitleMode == "ar",
                            onClick = {
                                smartSubtitleMode = "ar"
                                playerSettings.edit().putString(speechModePreferenceKey, "ar").apply()
                            },
                            label = { Text("العربية", fontSize = 11.sp) }
                        )
                    }
                    if (speechSubtitlesEnabled && speechModelProgress in 0f..0.999f && speechModelProgress > 0f) {
                        LinearProgressIndicator(
                            progress = { speechModelProgress },
                            modifier = Modifier.fillMaxWidth(),
                            color = Color(0xFFC49AFF),
                            trackColor = Color(0xFF293647)
                        )
                    }
                    Text(
                        speechSubtitleStatus,
                        color = Color(0xFFA99FBD),
                        fontSize = 10.sp,
                        lineHeight = 15.sp
                    )
                    Text(subtitleNotice, color = Color(0xFFA99FBD), fontSize = 10.sp, lineHeight = 15.sp)
                } else if (youtubeVideoId != null) {
                    Text(
                        "الترجمة المتاحة لهذا المصدر تتحكم بها خيارات CC داخل مشغل YouTube نفسه.",
                        color = Color(0xFFA99FBD), fontSize = 10.sp, lineHeight = 15.sp
                    )
                } else {
                    Text(
                        "خيارات الترجمة، إن توفرت، تظهر داخل مشغل المنصة.",
                        color = Color(0xFFA99FBD), fontSize = 10.sp, lineHeight = 15.sp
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
                            contentColor = Color(0xFFC49AFF)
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
                            contentColor = Color(0xFFC49AFF)
                        )
                    ) { Text("تبديل المصدر") }
                }

                if (errorMessage == null && (youtubeVideoId != null || providerPageUrl != null)) {
                    OutlinedButton(
                        onClick = {
                            val target = if (youtubeVideoId != null) {
                                "https://www.youtube.com/watch?v=" + youtubeVideoId
                            } else providerPageUrl.orEmpty()
                            runCatching {
                                openOfficialProvider(
                                    context,
                                    target,
                                    if (youtubeVideoId != null) "YouTube" else providerName
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = Color(0xFFC49AFF)
                        )
                    ) {
                        Text(
                            when {
                                youtubeVideoId != null -> "فتح في تطبيق YouTube"
                                providerName == "Plex" -> "فتح في تطبيق Plex"
                                else -> "فتح في " + providerName + " عبر المتصفح"
                            }
                        )
                    }
                }

                Card(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF151021))
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(13.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            "إعدادات المشاهدة والشبكة",
                            color = Color(0xFFC49AFF),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = networkMode == "auto",
                                onClick = {
                                    networkMode = "auto"
                                    playerSettings.edit().putString("iptv_network_mode", "auto").apply()
                                },
                                label = { Text("تلقائي", fontSize = 11.sp) }
                            )
                            FilterChip(
                                selected = networkMode == "balanced",
                                onClick = {
                                    networkMode = "balanced"
                                    playerSettings.edit().putString("iptv_network_mode", "balanced").apply()
                                },
                                label = { Text("متوازن", fontSize = 11.sp) }
                            )
                            FilterChip(
                                selected = networkMode == "weak",
                                onClick = {
                                    networkMode = "weak"
                                    playerSettings.edit().putString("iptv_network_mode", "weak").apply()
                                },
                                label = { Text("إنترنت ضعيف", fontSize = 11.sp) }
                            )
                            FilterChip(
                                selected = networkMode == "data",
                                onClick = {
                                    networkMode = "data"
                                    playerSettings.edit().putString("iptv_network_mode", "data").apply()
                                },
                                label = { Text("توفير البيانات", fontSize = 11.sp) }
                            )
                        }
                        Text(
                            when (networkMode) {
                                "weak" -> "إنترنت ضعيف: يرفع عمق التخزين المؤقت لتقليل التوقفات، وقد يتأخر بدء العرض."
                                "balanced" -> "متوازن: موازنة بين سرعة بدء الفيديو ومقاومة تقطع الاتصال."
                                "data" -> "توفير البيانات: يطلب جودة لا تتجاوز 480p و1.2 Mbps عند توفر مسارات تكيفية."
                                else -> "تلقائي: يستخدم إعدادات مناسبة للقنوات الحية والأفلام دون تقييد الجودة."
                            },
                            color = Color(0xFFA99FBD),
                            fontSize = 11.sp,
                            lineHeight = 17.sp
                        )
                        Text(
                            "تعمل خيارات الجودة والصوت والترجمة بحسب المسارات التي يوفّرها المصدر. تم تفعيل تجربة مفكّك ترميز بديل عند فشل المفكّك الأساسي.",
                            color = Color(0xFFA99FBD),
                            fontSize = 10.sp,
                            lineHeight = 16.sp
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
private fun CinemoraVideoSurface(player: ExoPlayer, modifier: Modifier, resizeMode: Int) {
    AndroidView(
        factory = { viewContext ->
            (LayoutInflater.from(viewContext)
                .inflate(R.layout.cinemora_texture_player_view, null, false) as PlayerView).apply {
                useController = false
                controllerShowTimeoutMs = 3500
                this.resizeMode = resizeMode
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