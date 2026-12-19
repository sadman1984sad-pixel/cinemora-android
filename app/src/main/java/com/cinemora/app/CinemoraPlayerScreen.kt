package com.cinemora.app

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import kotlinx.coroutines.flow.first
import java.util.Locale
import kotlinx.coroutines.withTimeoutOrNull


private fun extractSupportedProviderPage(rawUrl: String?): String? {
    val value = rawUrl?.takeIf { it.startsWith("https://") } ?: return null
    val uri = runCatching { Uri.parse(value) }.getOrNull() ?: return null
    val host = uri.host.orEmpty().lowercase(Locale.ROOT)
    return value.takeIf {
        host == "rtve.es" || host.endsWith(".rtve.es") ||
            host == "watch.plex.tv" ||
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
            host == "revry.tv" || host.endsWith(".revry.tv")
    }
}
private fun providerDisplayName(rawUrl: String?): String {
    val host = runCatching { Uri.parse(rawUrl.orEmpty()).host.orEmpty().lowercase(Locale.ROOT) }
        .getOrDefault("")
    return when {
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
        else -> "المنصة الأصلية"
    }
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
        else -> CinemoraVideoSurface(player, modifier)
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
    val latestOnPageReady by rememberUpdatedState(onPageReady)
    val latestOnError by rememberUpdatedState(onError)
    val webViewRef = remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef.value?.let { webView ->
                runCatching {
                    webView.stopLoading()
                    webView.loadUrl("about:blank")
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
                settings.databaseEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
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
                    webView.loadUrl("about:blank")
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
                webViewClient = WebViewClient()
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
                    // Identify the embedding Android app using its actual package ID.
                    // The preview build has a distinct applicationId suffix.
                    "https://" + viewContext.packageName + "/",
                    youtubeEmbedHtml(videoId, "https://" + viewContext.packageName),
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

private val SMART_TRANSLATION_LANGUAGES = listOf(
    "en" to "English", "ar" to "العربية", "fr" to "Français",
    "de" to "Deutsch", "es" to "Español", "tr" to "Türkçe",
    "ru" to "Русский", "it" to "Italiano", "pl" to "Polski"
)

private fun mlKitLanguage(code: String): String = when (code) {
    "en" -> TranslateLanguage.ENGLISH
    "ar" -> TranslateLanguage.ARABIC
    "fr" -> TranslateLanguage.FRENCH
    "de" -> TranslateLanguage.GERMAN
    "es" -> TranslateLanguage.SPANISH
    "tr" -> TranslateLanguage.TURKISH
    "ru" -> TranslateLanguage.RUSSIAN
    "it" -> TranslateLanguage.ITALIAN
    "pl" -> TranslateLanguage.POLISH
    else -> throw IllegalArgumentException("لغة الترجمة غير مدعومة.")
}

private fun smartSubtitlePreferenceKey(title: String, source: String, target: String): String =
    "smart_subtitle_" + title.hashCode().toUInt().toString(16) + "_" + source + "_" + target

private data class TimedSubtitleCue(val startMs: Long, val endMs: Long, val text: String)

private fun parseTimedSubtitleCues(content: String): List<TimedSubtitleCue> {
    val timestampPattern = Regex("""^\s*((?:\d{2}:)?\d{2}:\d{2}[,.]\d{3})\s+-->\s+((?:\d{2}:)?\d{2}:\d{2}[,.]\d{3})""")
    fun timeToMillis(value: String): Long {
        val parts = value.replace(',', '.').split(':')
        val hour = if (parts.size == 3) parts[0].toLongOrNull() ?: 0L else 0L
        val minute = parts[parts.lastIndex - 1].toLongOrNull() ?: 0L
        val secondsPart = parts.last().split('.')
        val seconds = secondsPart.firstOrNull()?.toLongOrNull() ?: 0L
        val millis = secondsPart.getOrNull(1)?.padEnd(3, '0')?.take(3)?.toLongOrNull() ?: 0L
        return (((hour * 60L + minute) * 60L) + seconds) * 1000L + millis
    }
    return content.removePrefix("\uFEFF").replace("\r\n", "\n").replace("\r", "\n")
        .split(Regex("\n[\t ]*\n"))
        .mapNotNull { block ->
            val lines = block.lines()
            val index = lines.indexOfFirst { timestampPattern.containsMatchIn(it) }
            if (index < 0) return@mapNotNull null
            val match = timestampPattern.find(lines[index]) ?: return@mapNotNull null
            val text = lines.drop(index + 1).joinToString(" ")
                .replace(Regex("<[^>]+>"), "").trim()
            if (text.isBlank()) return@mapNotNull null
            TimedSubtitleCue(
                startMs = timeToMillis(match.groupValues[1]),
                endMs = timeToMillis(match.groupValues[2]),
                text = text
            )
        }
}

private suspend fun translateSubtitleFile(
    context: android.content.Context,
    sourceUri: Uri,
    title: String,
    sourceLanguage: String,
    targetLanguage: String
): File = withContext(Dispatchers.IO) {
    require(sourceLanguage != targetLanguage) { "اختر لغتين مختلفتين للترجمة." }
    val raw = context.contentResolver.openInputStream(sourceUri)?.bufferedReader(Charsets.UTF_8)?.use {
        it.readText()
    } ?: error("تعذر قراءة ملف الترجمة.")
    require(raw.isNotBlank()) { "ملف الترجمة فارغ." }
    val blocks = raw.removePrefix("\uFEFF").replace("\r\n", "\n").replace("\r", "\n")
        .split(Regex("\\n[\\t ]*\\n"))
    val timestampPattern = Regex("""^\s*(?:\d{2}:)?\d{2}:\d{2}[,.]\d{3}\s+-->\s+""")
    require(blocks.any { block -> block.lineSequence().any { timestampPattern.containsMatchIn(it) } }) {
        "لم أجد توقيتات SRT أو VTT صالحة في الملف."
    }

    val options = TranslatorOptions.Builder()
        .setSourceLanguage(mlKitLanguage(sourceLanguage))
        .setTargetLanguage(mlKitLanguage(targetLanguage))
        .build()
    val translator = Translation.getClient(options)
    try {
        // ML Kit downloads each language model only when first required; later translations can run offline.
        Tasks.await(translator.downloadModelIfNeeded(DownloadConditions.Builder().build()))
        val translatedBlocks = blocks.map { block ->
            val lines = block.split("\n").toMutableList()
            val timestampIndex = lines.indexOfFirst { timestampPattern.containsMatchIn(it) }
            if (timestampIndex >= 0) {
                for (lineIndex in timestampIndex + 1 until lines.size) {
                    val line = lines[lineIndex]
                    if (line.isNotBlank()) {
                        lines[lineIndex] = Tasks.await(translator.translate(line))
                    }
                }
            }
            lines.joinToString("\n")
        }
        val outputDir = File(context.filesDir, "smart-subtitles")
        if (!outputDir.exists() && !outputDir.mkdirs()) error("تعذر إنشاء مجلد الترجمة.")
        val extension = sourceUri.lastPathSegment.orEmpty().substringAfterLast('.', "srt")
            .lowercase(Locale.ROOT).takeIf { it == "vtt" } ?: "srt"
        val output = File(outputDir, smartSubtitlePreferenceKey(title, sourceLanguage, targetLanguage) + "." + extension)
        output.writeText(translatedBlocks.joinToString("\n\n"), Charsets.UTF_8)
        output
    } finally {
        translator.close()
    }
}

@Composable
private fun SmartLanguageDropdown(
    label: String,
    selectedCode: String,
    onSelected: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = SMART_TRANSLATION_LANGUAGES.firstOrNull { it.first == selectedCode }?.second
        ?: selectedCode
    Box {
        OutlinedButton(
            onClick = { expanded = true },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFD8B77A))
        ) { Text("$label: $selectedLabel") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            SMART_TRANSLATION_LANGUAGES.forEach { (code, name) ->
                DropdownMenuItem(
                    text = { Text(name) },
                    onClick = { onSelected(code); expanded = false }
                )
            }
        }
    }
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
            .setUserAgent("CINEMORA-Android/0.6.5")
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
    var showSubtitleDialog by remember { mutableStateOf(false) }
    var showSubtitleLanguageDialog by remember { mutableStateOf(false) }
    var pendingSubtitleUri by remember { mutableStateOf<Uri?>(null) }
    var pendingSubtitleMime by remember { mutableStateOf<String?>(null) }
    var subtitleNotice by remember { mutableStateOf("اختر مساراً مضمناً أو أرفق ملف SRT/VTT من هاتفك.") }
    var tracksVersion by remember { mutableStateOf(0) }
    var preferredSubtitleLanguage by remember(context) {
        mutableStateOf(
            context.getSharedPreferences("cinemora_player_settings", android.content.Context.MODE_PRIVATE)
                .getString("subtitle_language", "ar") ?: "ar"
        )
    }
    var showSmartTranslationDialog by rememberSaveable { mutableStateOf(false) }
    var pendingSmartSubtitleUri by remember { mutableStateOf<Uri?>(null) }
    var smartSourceLanguage by rememberSaveable { mutableStateOf("en") }
    var smartTargetLanguage by rememberSaveable { mutableStateOf("ar") }
    var smartTranslationBusy by remember { mutableStateOf(false) }
    var smartTranslationNotice by remember { mutableStateOf("اختر ملف SRT أو VTT ثم حدد لغة المصدر واللغة المطلوبة.") }
    val smartTranslationScope = rememberCoroutineScope()
    val playerSettings = remember(context) {
        context.getSharedPreferences("cinemora_player_settings", android.content.Context.MODE_PRIVATE)
    }
    val smartSubtitleCurrentKey = remember(title) {
        "smart_subtitle_current_" + title.hashCode().toUInt().toString(16)
    }
    var translatedSubtitlePath by remember(title, context) {
        mutableStateOf(playerSettings.getString(smartSubtitleCurrentKey + "_path", null))
    }
    var translatedSubtitleLanguage by remember(title, context) {
        mutableStateOf(playerSettings.getString(smartSubtitleCurrentKey + "_language", "ar") ?: "ar")
    }
    var smartVoiceEnabled by rememberSaveable(title) { mutableStateOf(false) }
    var smartVoiceReady by remember { mutableStateOf(false) }
    var smartVoiceStatus by remember { mutableStateOf("الصوت الذكي يقرأ الترجمة المحفوظة بصوت جهازك.") }
    val smartVoiceEngine = remember(context) {
        TextToSpeech(context) { status ->
            smartVoiceReady = status == TextToSpeech.SUCCESS
            if (status != TextToSpeech.SUCCESS) smartVoiceStatus = "محرك تحويل النص إلى كلام غير متاح على هذا الجهاز."
        }
    }

    val youtubeVideoId = remember(urls) {
        extractYouTubeVideoId(urls.firstOrNull())
    }
    val providerPageUrl = remember(urls) {
        urls.firstNotNullOfOrNull(::extractSupportedProviderPage)
    }
    val providerName = remember(providerPageUrl) {
        providerDisplayName(providerPageUrl)
    }

    val smartSubtitleFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val name = uri.lastPathSegment.orEmpty().substringAfterLast('/', uri.lastPathSegment.orEmpty())
            val extension = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
            if (extension !in setOf("srt", "vtt")) {
                smartTranslationNotice = "اختر ملف ترجمة بامتداد SRT أو VTT."
            } else {
                pendingSmartSubtitleUri = uri
                showSmartTranslationDialog = true
            }
        }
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
                else -> null
            }
            if (subtitleMime == null) {
                subtitleNotice = "صيغة الملف غير مدعومة. اختر ملفاً بامتداد SRT أو VTT."
            } else {
                pendingSubtitleUri = uri
                pendingSubtitleMime = subtitleMime
                showSubtitleLanguageDialog = true
            }
        }
    }

    DisposableEffect(smartVoiceEngine, player) {
        val mainHandler = Handler(Looper.getMainLooper())
        smartVoiceEngine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                mainHandler.post { player.volume = 0.22f }
            }
            override fun onDone(utteranceId: String?) {
                mainHandler.post { player.volume = 1.0f }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                mainHandler.post { player.volume = 1.0f }
            }
            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                mainHandler.post { player.volume = 1.0f }
            }
        })
        onDispose {
            smartVoiceEngine.stop()
            player.volume = 1.0f
            smartVoiceEngine.shutdown()
        }
    }

    LaunchedEffect(smartVoiceReady, smartTargetLanguage) {
        if (smartVoiceReady) {
            val result = smartVoiceEngine.setLanguage(Locale.forLanguageTag(smartTargetLanguage))
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                smartVoiceStatus = "صوت اللغة المختارة غير مثبت في جهازك. نزّل بيانات النطق من إعدادات Android."
            }
        }
    }

    LaunchedEffect(smartVoiceEnabled, translatedSubtitlePath, translatedSubtitleLanguage, smartVoiceReady) {
        if (!smartVoiceEnabled) {
            smartVoiceEngine.stop()
            player.volume = 1.0f
            return@LaunchedEffect
        }
        if (!smartVoiceReady || translatedSubtitlePath.isNullOrBlank()) {
            smartVoiceEnabled = false
            smartVoiceStatus = "أنشئ ترجمة ذكية أولاً وتأكد من توفر صوت اللغة في الجهاز."
            return@LaunchedEffect
        }
        val subtitleFile = File(translatedSubtitlePath!!)
        if (!subtitleFile.exists()) {
            smartVoiceEnabled = false
            smartVoiceStatus = "ملف الترجمة المحفوظ غير موجود؛ أعد إنشاء الترجمة."
            return@LaunchedEffect
        }
        val cues = withContext(Dispatchers.IO) {
            parseTimedSubtitleCues(subtitleFile.readText(Charsets.UTF_8))
        }
        if (cues.isEmpty()) {
            smartVoiceEnabled = false
            smartVoiceStatus = "لم أجد جملاً مؤقتة قابلة للنطق في ملف الترجمة."
            return@LaunchedEffect
        }
        val languageResult = smartVoiceEngine.setLanguage(Locale.forLanguageTag(translatedSubtitleLanguage))
        if (languageResult == TextToSpeech.LANG_MISSING_DATA || languageResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            smartVoiceEnabled = false
            smartVoiceStatus = "صوت اللغة غير مثبت. نزّل بيانات النطق من إعدادات تحويل النص إلى كلام."
            return@LaunchedEffect
        }
        smartVoiceStatus = "الصوت الذكي يعمل؛ يخفض صوت الفيلم أثناء قراءة الجمل المترجمة."
        val spoken = mutableSetOf<Int>()
        var previousPosition = player.currentPosition
        while (isActive && smartVoiceEnabled) {
            if (player.isPlaying) {
                val position = player.currentPosition
                if (position + 1200L < previousPosition) spoken.clear()
                val cueIndex = cues.indexOfFirst { position >= it.startMs && position <= it.endMs }
                if (cueIndex >= 0 && cueIndex !in spoken && !smartVoiceEngine.isSpeaking) {
                    spoken += cueIndex
                    smartVoiceEngine.speak(
                        cues[cueIndex].text,
                        TextToSpeech.QUEUE_FLUSH,
                        android.os.Bundle(),
                        "cinemora-smart-voice-$cueIndex"
                    )
                }
                previousPosition = position
            } else if (smartVoiceEngine.isSpeaking) {
                smartVoiceEngine.stop()
                player.volume = 1.0f
            }
            delay(100L)
        }
        smartVoiceEngine.stop()
        player.volume = 1.0f
    }

    LaunchedEffect(player, urls, title) {
        if (youtubeVideoId != null || providerPageUrl != null) return@LaunchedEffect
        val savedPath = playerSettings.getString(smartSubtitleCurrentKey + "_path", null)
        val savedLanguage = playerSettings.getString(smartSubtitleCurrentKey + "_language", "ar") ?: "ar"
        val file = savedPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        if (file != null) {
            val ready = withTimeoutOrNull(30000L) {
                snapshotFlow { player.currentMediaItem != null && player.playbackState == Player.STATE_READY }
                    .first { it }
            } == true
            if (ready && player.currentMediaItem != null) {
                val mime = if (file.extension.equals("vtt", true)) MimeTypes.TEXT_VTT
                    else MimeTypes.APPLICATION_SUBRIP
                attachExternalSubtitle(player, Uri.fromFile(file), mime, savedLanguage)
            }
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
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                tracksVersion++
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener); player.release() }
    }

    LaunchedEffect(urls, sourceDiagnostic, retryToken, preferredSourceIndex) {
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

    BackHandler(enabled = true) {
        when {
            showSubtitleLanguageDialog -> {
                showSubtitleLanguageDialog = false
                pendingSubtitleUri = null
                pendingSubtitleMime = null
            }
            showSubtitleDialog -> showSubtitleDialog = false
            expandedVideo -> expandedVideo = false
            else -> onBack()
        }
    }

    if (showSubtitleDialog) {
        val refreshTracks = tracksVersion
        val textGroups = player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
        AlertDialog(
            onDismissRequest = { showSubtitleDialog = false },
            title = { Text("الترجمة والشرح CC", color = Color(0xFFD8B77A)) },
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
                                        color = if (selected) Color(0xFFD8B77A) else Color(0xFFE4E0D8))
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
                    Text(subtitleNotice, color = Color(0xFFAAA7A0), fontSize = 10.sp)
                }
            },
            confirmButton = { TextButton(onClick = { showSubtitleDialog = false }) { Text("إغلاق") } },
            containerColor = Color(0xFF171920),
            titleContentColor = Color(0xFFF3F0E9),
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
            title = { Text("لغة ملف الترجمة", color = Color(0xFFD8B77A)) },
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
            containerColor = Color(0xFF171920),
            titleContentColor = Color(0xFFF3F0E9)
        )
    }

    if (showSmartTranslationDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!smartTranslationBusy) {
                    showSmartTranslationDialog = false
                    pendingSmartSubtitleUri = null
                }
            },
            title = { Text("الترجمة الذكية", color = Color(0xFFD8B77A), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "ترجم ملف الترجمة الموجود مع الحفاظ على توقيت كل جملة، ثم أرفقه بالفيلم. تُحفظ النتيجة لهذا الفيلم على الجهاز.",
                        color = Color(0xFFE4E0D8), fontSize = 12.sp, lineHeight = 18.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        SmartLanguageDropdown("من", smartSourceLanguage) { smartSourceLanguage = it }
                        SmartLanguageDropdown("إلى", smartTargetLanguage) { smartTargetLanguage = it }
                    }
                    if (smartTranslationBusy) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = Color(0xFFD8B77A),
                            trackColor = Color(0xFF34343B)
                        )
                    }
                    Text(
                        smartTranslationNotice,
                        color = Color(0xFFAAA7A0), fontSize = 11.sp, lineHeight = 16.sp
                    )
                    Text(
                        "يُحمّل نموذج اللغة أول مرة عبر الإنترنت؛ بعد تنزيله يمكن استخدام الترجمة دون اتصال. هذه المرحلة تترجم ملفات SRT/VTT ولا تستخرج الكلام مباشرة من صوت الفيلم.",
                        color = Color(0xFF8F8B84), fontSize = 10.sp, lineHeight = 15.sp
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !smartTranslationBusy && pendingSmartSubtitleUri != null &&
                        smartSourceLanguage != smartTargetLanguage,
                    onClick = {
                        val inputUri = pendingSmartSubtitleUri ?: return@Button
                        smartTranslationScope.launch {
                            smartTranslationBusy = true
                            smartTranslationNotice = "جارٍ تنزيل نموذج اللغة وترجمة الجمل..."
                            try {
                                val translatedFile = translateSubtitleFile(
                                    context, inputUri, title, smartSourceLanguage, smartTargetLanguage
                                )
                                val mime = if (translatedFile.extension.equals("vtt", true)) {
                                    MimeTypes.TEXT_VTT
                                } else MimeTypes.APPLICATION_SUBRIP
                                val attached = attachExternalSubtitle(
                                    player, Uri.fromFile(translatedFile), mime, smartTargetLanguage
                                )
                                if (!attached) {
                                    smartTranslationNotice = "اكتملت الترجمة وحُفظت، لكن شغّل فيديو مباشراً أولاً لإرفاقها."
                                } else {
                                    playerSettings.edit()
                                        .putString(smartSubtitleCurrentKey + "_path", translatedFile.absolutePath)
                                        .putString(smartSubtitleCurrentKey + "_language", smartTargetLanguage)
                                        .putString("subtitle_language", smartTargetLanguage)
                                        .apply()
                                    preferredSubtitleLanguage = smartTargetLanguage
                                    translatedSubtitlePath = translatedFile.absolutePath
                                    translatedSubtitleLanguage = smartTargetLanguage
                                    smartVoiceStatus = "يمكنك تشغيل الصوت الذكي لقراءة هذه الترجمة أثناء الفيلم."
                                    subtitleNotice = "تم إنشاء الترجمة الذكية وإرفاقها بهذا الفيلم."
                                    smartTranslationNotice = "اكتملت الترجمة وحُفظت لهذا الفيلم. يمكنك الآن اختيارها من CC."
                                    showSmartTranslationDialog = false
                                    pendingSmartSubtitleUri = null
                                }
                            } catch (error: Exception) {
                                smartTranslationNotice = "تعذرت الترجمة: " +
                                    (error.message ?: "تحقق من الملف والاتصال بالإنترنت.")
                            } finally {
                                smartTranslationBusy = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFD8B77A),
                        contentColor = Color(0xFF090A0E)
                    )
                ) { Text("ترجمة وإرفاق") }
            },
            dismissButton = {
                TextButton(
                    enabled = !smartTranslationBusy,
                    onClick = {
                        showSmartTranslationDialog = false
                        pendingSmartSubtitleUri = null
                    }
                ) { Text("إلغاء", color = Color(0xFFE4E0D8)) }
            },
            containerColor = Color(0xFF171920),
            titleContentColor = Color(0xFFF3F0E9)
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
                    modifier = Modifier.fillMaxSize(),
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
                            when {
                                youtubeVideoId != null -> "مشغل YouTube الرسمي مضمّن داخل CINEMORA"
                                providerPageUrl != null -> "صفحة " + providerName + " داخل CINEMORA"
                                else -> "تشغيل مباشر داخل تطبيق CINEMORA"
                            },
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
                    CinemoraPlaybackSurface(
                        player = player,
                        youtubeVideoId = youtubeVideoId,
                        providerPageUrl = providerPageUrl,
                        retryToken = retryToken,
                        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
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
                        when {
                            youtubeVideoId != null -> "مصدر YouTube الرسمي"
                            providerPageUrl != null -> "صفحة " + providerName
                            else -> "المصدر ${(currentSourceIndex + 1).coerceAtMost(urls.filter { it.startsWith("https://") || it.startsWith("http://") }.distinct().size.coerceAtLeast(1))} / ${urls.filter { it.startsWith("https://") || it.startsWith("http://") }.distinct().size.coerceAtLeast(1)}"
                        },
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
                            if (youtubeVideoId != null || providerPageUrl != null) {
                                OutlinedButton(
                                    onClick = {
                                        val intent = Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse(
                                                if (youtubeVideoId != null)
                                                    "https://www.youtube.com/watch?v=" + youtubeVideoId
                                                else providerPageUrl.orEmpty()
                                            )
                                        )
                                        runCatching { context.startActivity(intent) }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = Color(0xFFD8B77A)
                                    )
                                ) {
                                    Text(
                                        if (youtubeVideoId != null) "فتح الفيلم في YouTube الرسمي"
                                        else "فتح صفحة " + providerName + " في المتصفح"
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

                if (youtubeVideoId == null && providerPageUrl == null) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                    OutlinedButton(
                        onClick = { showSubtitleDialog = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFD8B77A))
                    ) { Text("الترجمة CC") }
                    OutlinedButton(
                        onClick = { subtitleFilePicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFD8B77A))
                    ) { Text("إرفاق SRT / VTT") }
                    }
                    OutlinedButton(
                        onClick = { smartSubtitleFilePicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFD8B77A))
                    ) { Text("الترجمة الذكية • ترجمة SRT / VTT") }
                    OutlinedButton(
                        enabled = smartVoiceReady && !translatedSubtitlePath.isNullOrBlank() &&
                            File(translatedSubtitlePath!!).exists(),
                        onClick = { smartVoiceEnabled = !smartVoiceEnabled },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = if (smartVoiceEnabled) Color(0xFF8AD0A5) else Color(0xFFD8B77A)
                        )
                    ) { Text(if (smartVoiceEnabled) "إيقاف الصوت الذكي" else "الصوت الذكي • قراءة الترجمة بصوت الجهاز") }
                    Text(smartVoiceStatus, color = Color(0xFFAAA7A0), fontSize = 10.sp, lineHeight = 15.sp)
                    Text(subtitleNotice, color = Color(0xFFAAA7A0), fontSize = 10.sp, lineHeight = 15.sp)
                } else if (youtubeVideoId != null) {
                    Text(
                        "الترجمة المتاحة لهذا المصدر تتحكم بها خيارات CC داخل مشغل YouTube نفسه.",
                        color = Color(0xFFAAA7A0), fontSize = 10.sp, lineHeight = 15.sp
                    )
                } else {
                    Text(
                        "خيارات الترجمة، إن توفرت، تظهر داخل مشغل المنصة.",
                        color = Color(0xFFAAA7A0), fontSize = 10.sp, lineHeight = 15.sp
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

                if (errorMessage == null && (youtubeVideoId != null || providerPageUrl != null)) {
                    OutlinedButton(
                        onClick = {
                            val target = if (youtubeVideoId != null) {
                                "https://www.youtube.com/watch?v=" + youtubeVideoId
                            } else providerPageUrl.orEmpty()
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = Color(0xFFD8B77A)
                        )
                    ) {
                        Text(
                            if (youtubeVideoId != null) "فتح في YouTube الرسمي"
                            else "فتح في " + providerName + " عبر المتصفح"
                        )
                    }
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
