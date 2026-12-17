package com.cinemora.app

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

private val Ink = Color(0xFF090A0E)
private val Panel = Color(0xFF171920)
private val Gold = Color(0xFFD8B77A)
private val Ivory = Color(0xFFF3F0E9)
private val Muted = Color(0xFFAAA7A0)
private val Border = Color(0xFF34343B)

private data class CatalogEntry(
    val title: String, val category: String, val contentType: String,
    val language: String?, val year: String?, val logoUrl: String?,
    val streamUrls: List<String>, val source: String, val license: String? = null
)
private data class PlaylistSource(val name: String, val url: String, val defaultType: String)

private val PLAYLIST_SOURCES = listOf(
    PlaylistSource("Nexonic • قوائم أفلام", "https://raw.githubusercontent.com/nexonic-technologies/nexonic-iptv/main/playlists/vod/movies.m3u", "فيلم"),
    PlaylistSource("Nexonic • قوائم مسلسلات", "https://raw.githubusercontent.com/nexonic-technologies/nexonic-iptv/main/playlists/vod/series.m3u", "مسلسل"),
    PlaylistSource("Public Domain • قائمة كلاسيكيات", "https://raw.githubusercontent.com/onlinem3u/publicdomainm3u/main/movies.m3u", "فيلم")
)

private fun isBlockedArchiveUrl(value: String): Boolean {
    val host = runCatching { Uri.parse(value).host.orEmpty().lowercase(Locale.ROOT) }.getOrDefault("")
    val blockedDomain = "archive." + "org"
    return host == blockedDomain || host.endsWith(".$blockedDomain")
}

private fun openFilm(
    title: String, url: String, year: String, category: String, license: String
) = CatalogEntry(
    title = title, category = category, contentType = "فيلم", language = null,
    year = year, logoUrl = null, streamUrls = listOf(url), source = "Open Film • مصدر مباشر",
    license = license
)

private val OPEN_FILM_CATALOG = listOf(
    openFilm("Steamboat Willie", "https://upload.wikimedia.org/wikipedia/commons/5/5f/Steamboat_Willie_%281928%29_by_Walt_Disney.webm", "1928", "أنيميشن وأنمي", "Public Domain"),
    openFilm("Elephants Dream", "https://download.blender.org/ED/elephantsdream-720-h264-st-aac.mov", "2006", "خيال علمي وفانتازيا", "CC BY 3.0"),
    openFilm("Big Buck Bunny", "https://video.blender.org/download/web-videos/bf1f3fb5-b119-4f9f-9930-8e20e892b898-720.mp4", "2008", "كوميديا", "CC BY 3.0"),
    openFilm("Sintel", "https://video.blender.org/download/web-videos/0eb052d0-fd51-43e6-aa33-ecdbf77a5d40-720.mp4", "2010", "خيال علمي وفانتازيا", "CC BY 3.0"),
    openFilm("Tears of Steel", "https://video.blender.org/download/web-videos/8533ea43-4271-4a57-9694-e9d0b35e1aa1-720.mp4", "2012", "ذكاء اصطناعي وروبوتات", "CC BY 3.0"),
    openFilm("Cosmos Laundromat", "https://video.blender.org/download/web-videos/f507dfdc-e73e-45a4-9778-d758cbe1ce96-720.mp4", "2015", "خيال علمي وفانتازيا", "CC BY 3.0"),
    openFilm("Caminandes: Llama Drama", "https://upload.wikimedia.org/wikipedia/commons/transcoded/d/d0/Caminandes-_Llama_Drama_-_Short_Movie.ogv/Caminandes-_Llama_Drama_-_Short_Movie.ogv.1080p.vp9.webm", "2013", "كوميديا", "CC BY 3.0"),
    openFilm("Caminandes: Gran Dillama", "https://upload.wikimedia.org/wikipedia/commons/7/7c/Caminandes_-_Gran_Dillama_-_Blender_Foundation%27s_new_Open_Movie.webm", "2013", "كوميديا", "CC BY-SA 3.0"),
    openFilm("Caminandes 3: Llamigos", "https://video.blender.org/download/web-videos/23f3ef79-15dc-44c5-aa45-cf92e78a4509-1080.mp4", "2016", "كوميديا", "CC BY 3.0"),
    openFilm("Glass Half", "https://video.blender.org/download/web-videos/64222c8a-c4c7-4b3b-9850-7fb2078edcf6-1080.mp4", "2015", "كوميديا", "CC BY 3.0"),
    openFilm("Agent 327: Operation Barbershop", "https://video.blender.org/download/web-videos/264ff760-803e-430e-8d81-15648e904183-804.mp4", "2017", "أكشن ومغامرات", "CC BY 3.0"),
    openFilm("Hero", "https://video.blender.org/download/web-videos/3eb93cab-79a2-4fd5-a636-d42e5c59ddea-536.mp4", "2018", "دراما", "CC BY 3.0"),
    openFilm("The Daily Dweebs", "https://video.blender.org/download/web-videos/7b2eff2a-35f2-4403-9d88-d0dd6e4b5ba1-1080.mp4", "2018", "كوميديا", "CC BY 3.0"),
    openFilm("Spring", "https://video.blender.org/download/web-videos/3d95fb3d-c866-42c8-9db1-fe82f48ccb95-720.mp4", "2019", "خيال علمي وفانتازيا", "CC BY 3.0"),
    openFilm("Coffee Run", "https://video.blender.org/download/web-videos/ff8fe61b-026f-4f07-b66b-2a790d6f6ab1-720.mp4", "2020", "دراما", "CC BY 3.0"),
    openFilm("Sprite Fright", "https://video.blender.org/download/web-videos/a69d68a5-a0e0-4a80-9d66-49f093c97aaf-720.mp4", "2021", "رعب وتشويق", "CC BY 3.0"),
    openFilm("Charge", "https://video.blender.org/download/web-videos/04da454b-9893-4184-98f3-248d00625efe-1080.mp4", "2022", "خيال علمي وفانتازيا", "CC BY 3.0"),
    openFilm("Wing It!", "https://video.blender.org/download/web-videos/bd0084a5-1d26-4816-ab5e-1bad9e2fb990-1080.mp4", "2023", "أنيميشن وأنمي", "CC BY 3.0"),
    openFilm("Biscuit: From Stray Dog to Superhero", "https://cdn.jsdelivr.net/gh/dlaneycreative-design/studio-open%40main/biscuit/biscuit-from-stray-dog-to-superhero.mp4", "2026", "عائلي", "CC BY 4.0")
)

private fun loadWikimediaPublicDomainFilms(): List<CatalogEntry> {
    val categories = listOf(
        "Category:Videos of films in the public domain",
        "Category:Videos of films from the United States government"
    )
    val found = mutableListOf<CatalogEntry>()
    categories.forEach { category ->
        val uri = Uri.parse("https://commons.wikimedia.org/w/api.php").buildUpon()
            .appendQueryParameter("action", "query")
            .appendQueryParameter("generator", "categorymembers")
            .appendQueryParameter("gcmtitle", category)
            .appendQueryParameter("gcmtype", "file")
            .appendQueryParameter("gcmlimit", "200")
            .appendQueryParameter("prop", "imageinfo")
            .appendQueryParameter("iiprop", "url|extmetadata")
            .appendQueryParameter("format", "json")
            .build()
        val connection = (URL(uri.toString()).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12000
            readTimeout = 20000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "CINEMORA-Android/0.4.5 (open-film-catalog)")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) return@forEach
            val root = connection.inputStream.bufferedReader(Charsets.UTF_8).use {
                org.json.JSONObject(it.readText())
            }
            val pages = root.optJSONObject("query")?.optJSONObject("pages") ?: return@forEach
            val keys = pages.keys()
            while (keys.hasNext()) {
                val page = pages.optJSONObject(keys.next()) ?: continue
                val imageInfo = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
                val url = imageInfo.optString("url")
                val mime = imageInfo.optString("mime").lowercase(Locale.ROOT)
                if (!url.startsWith("https://upload.wikimedia.org/") ||
                    mime != "video/webm" || !url.substringBefore('?').endsWith(".webm", true) ||
                    isBlockedArchiveUrl(url)) continue
                val metadata = imageInfo.optJSONObject("extmetadata")
                val rawLicense = metadata?.optJSONObject("LicenseShortName")?.optString("value").orEmpty()
                val license = rawLicense.replace(Regex("<[^>]*>"), "").trim()
                    .ifBlank { if (category.contains("public domain", true)) "Public Domain" else "" }
                val allowed = license.contains("public domain", true) ||
                    license.equals("CC0", true) || license.startsWith("CC BY", true) ||
                    license.startsWith("Creative Commons Attribution", true)
                if (!allowed) continue
                val fileTitle = page.optString("title").removePrefix("File:")
                    .substringBeforeLast('.').replace('_', ' ').trim()
                if (fileTitle.isBlank()) continue
                val year = Regex("""\b(?:18|19|20)\d{2}\b""").find(fileTitle)?.value
                found += CatalogEntry(
                    title = fileTitle,
                    category = classifyCategory(null, null, fileTitle),
                    contentType = "فيلم", language = null, year = year, logoUrl = null,
                    streamUrls = listOf(url), source = "Wikimedia Commons • ملكية عامة/ترخيص مفتوح",
                    license = license
                )
            }
        } catch (_: Exception) {
            // A temporarily unavailable Commons category must not hide results from the other source.
        } finally {
            connection.disconnect()
        }
    }
    return found.distinctBy { it.streamUrls.firstOrNull() }
}

private fun readAttribute(line: String, key: String): String? {
    val match = Regex(
        """(?:^|\s)$key\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s,]*))""",
        RegexOption.IGNORE_CASE
    ).find(line) ?: return null
    return match.groupValues.drop(1).firstOrNull { it.isNotEmpty() }
}

private fun firstCommaOutsideQuotes(value: String): Int {
    var inQuotes = false
    for (index in value.indices) {
        if (value[index] == '"' && (index == 0 || value[index - 1] != '\\')) {
            inQuotes = !inQuotes
        } else if (value[index] == ',' && !inQuotes) {
            return index
        }
    }
    return -1
}

private fun extractExtInfTitle(line: String): String {
    val delimiter = firstCommaOutsideQuotes(line)
    val displayTitle = if (delimiter >= 0) line.substring(delimiter + 1).trim() else ""
    return displayTitle.ifBlank { readAttribute(line, "tvg-name").orEmpty() }
        .trim()
        .removeSurrounding("\"")
        .trim()
}

private fun readVariantUrls(line: String): List<String> {
    val keys = listOf("variants", "sources")
    val urls = mutableListOf<String>()
    keys.forEach { key ->
        val marker = Regex("""\b$key\s*=\s*""", RegexOption.IGNORE_CASE).find(line) ?: return@forEach
        val start = marker.range.last + 1
        val first = line.getOrNull(start)
        val end = when (first) {
            '[' -> line.indexOf(']', start).takeIf { it >= 0 } ?: line.length
            '"' -> {
                var i = start + 1
                while (i < line.length && (line[i] != '"' || line[i - 1] == '\\')) i++
                (i + 1).coerceAtMost(line.length)
            }
            '\'' -> {
                val i = line.indexOf('\'', start + 1)
                if (i >= 0) i + 1 else line.length
            }
            else -> line.indexOfFirstFrom(start) { it.isWhitespace() }.let { if (it < 0) line.length else it }
        }
        val value = line.substring(start, end)
        Regex("""https?://[^\s"'\],|]+""", RegexOption.IGNORE_CASE)
            .findAll(value).forEach { urls += it.value.trimEnd('.', ';') }
    }
    return urls.distinct()
}

private fun String.indexOfFirstFrom(start: Int, predicate: (Char) -> Boolean): Int {
    for (index in start until length) if (predicate(this[index])) return index
    return -1
}

private fun includes(value: String, vararg words: String): Boolean =
    words.any { value.contains(it, ignoreCase = true) }

private fun classifyCategory(group: String?, genre: String?, title: String): String {
    val cleanedGroup = group.orEmpty().replace(
        Regex("""(?i)^(movies?|series?|vod)\s*[:|•/\-]*\s*"""), ""
    )
    val value = listOf(genre.orEmpty(), cleanedGroup, title).joinToString(" ").lowercase(Locale.ROOT)
    return when {
        includes(value, "artificial intelligence", "artificial-intelligence", "robot", "robots", "android", "cyborg", "machine intelligence", "ذكاء اصطناعي", "روبوت", "روبوتات", "أندرويد") -> "ذكاء اصطناعي وروبوتات"
        includes(value, "horror", "thriller", "رعب", "إثارة", "تشويق") -> "رعب وتشويق"
        includes(value, "action", "martial arts", "war", "western", "أكشن", "قتال", "حروب", "مغامرات") -> "أكشن ومغامرات"
        includes(value, "science fiction", "sci-fi", "scifi", "fantasy", "خيال علمي", "فانتازيا") -> "خيال علمي وفانتازيا"
        includes(value, "documentary", "documentaries", "وثائقي", "وثائقية") -> "وثائقي"
        includes(value, "animation", "animated", "anime", "cartoon", "أنمي", "كرتون", "رسوم متحركة") -> "أنيميشن وأنمي"
        includes(value, "crime", "mystery", "detective", "جريمة", "غموض", "تحقيق") -> "جريمة وغموض"
        includes(value, "comedy", "كوميدي", "كوميديا") -> "كوميديا"
        includes(value, "romance", "romantic", "رومانسي", "رومانسية") -> "رومانسي"
        includes(value, "drama", "دراما") -> "دراما"
        includes(value, "family", "kids", "children", "عائلي", "أطفال") -> "عائلي"
        cleanedGroup.isNotBlank() && !includes(cleanedGroup, "movie", "film", "series", "مسلسل", "فيلم") ->
            cleanedGroup.replace('_', ' ').trim().take(36)
        else -> "متنوع"
    }
}

private fun parseM3u(text: String, source: String, defaultType: String): List<CatalogEntry> {
    val entries = mutableListOf<CatalogEntry>()
    var metadata = ""
    var title = ""
    val currentUrls = mutableListOf<String>()

    fun finishEntry() {
        if (title.isBlank()) {
            currentUrls.clear()
            return
        }
        val urls = (currentUrls + readVariantUrls(metadata)).distinct().filterNot(::isBlockedArchiveUrl)
        if (urls.isNotEmpty()) {
            val group = readAttribute(metadata, "group-title")
            val declared = (readAttribute(metadata, "x-type")
                ?: readAttribute(metadata, "tvg-type")).orEmpty()
            val type = when {
                declared.equals("series", true) || declared.equals("tvshow", true) -> "مسلسل"
                declared.equals("movie", true) || declared.equals("film", true) -> "فيلم"
                group.orEmpty().contains("series", true) || group.orEmpty().contains("مسلسلات", true) -> "مسلسل"
                group.orEmpty().contains("movie", true) || group.orEmpty().contains("أفلام", true) -> "فيلم"
                else -> defaultType
            }
            val year = readAttribute(metadata, "x-year")
                ?: readAttribute(metadata, "year")
                ?: Regex("""\b(?:19|20)\d{2}\b""").find(title)?.value
            entries += CatalogEntry(
                title = title,
                category = classifyCategory(group,
                    readAttribute(metadata, "genre") ?: readAttribute(metadata, "tvg-genre"), title),
                contentType = type,
                language = readAttribute(metadata, "tvg-language"),
                year = year,
                logoUrl = readAttribute(metadata, "tvg-logo"),
                streamUrls = urls,
                source = source,
                license = readAttribute(metadata, "x-licence") ?: readAttribute(metadata, "license")
            )
        }
        currentUrls.clear()
    }

    text.lineSequence().forEach { raw ->
        val line = raw.trim().removePrefix("\uFEFF").trim()
        when {
            line.startsWith("#EXTINF", true) -> {
                finishEntry()
                metadata = line
                title = extractExtInfTitle(line)
            }
            (line.startsWith("http://", true) || line.startsWith("https://", true)) && title.isNotBlank() ->
                currentUrls += line
        }
    }
    finishEntry()
    return entries
}



@Composable
fun CinemoraRoot() {
    var streamUrl by rememberSaveable { mutableStateOf("") }
    var selectedTitle by rememberSaveable { mutableStateOf("مصدر مباشر") }
    var selectedUrls by remember { mutableStateOf(emptyList<String>()) }
    var selectedDiagnostic by rememberSaveable { mutableStateOf<String?>(null) }
    var resolvingCatalogItem by remember { mutableStateOf(false) }
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    var validationMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var catalog by remember { mutableStateOf(emptyList<CatalogEntry>()) }
    var loading by remember { mutableStateOf(false) }
    var catalogError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val loadCatalog: () -> Unit = {
        scope.launch {
            loading = true
            catalogError = null
            val results = withContext(Dispatchers.IO) {
                PLAYLIST_SOURCES.map { source ->
                    val parsed = runCatching {
                        val connection = URL(source.url).openConnection() as HttpURLConnection
                        connection.connectTimeout = 15000
                        connection.readTimeout = 45000
                        connection.instanceFollowRedirects = true
                        connection.setRequestProperty("User-Agent", "CINEMORA-Android/0.4.5")
                        connection.setRequestProperty("Accept", "application/x-mpegURL, audio/x-mpegurl, text/plain, */*")
                        try {
                            val response = connection.responseCode
                            if (response !in 200..299) error("HTTP $response")
                            connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        } finally { connection.disconnect() }
                    }.map { parseM3u(it, source.name, source.defaultType) }
                    source.name to parsed
                }
            }
            val successful = results.filter { it.second.isSuccess }
            val m3uEntries = successful.flatMap { it.second.getOrDefault(emptyList()) }
            val commonsEntries = runCatching { loadWikimediaPublicDomainFilms() }.getOrDefault(emptyList())
            val merged = (OPEN_FILM_CATALOG + commonsEntries + m3uEntries)
                .filter { entry -> entry.streamUrls.isNotEmpty() && entry.streamUrls.none(::isBlockedArchiveUrl) }
                .distinctBy { it.streamUrls.firstOrNull() ?: it.title.lowercase(Locale.ROOT) }
            catalog = merged
            val failed = results.size - successful.size
            catalogError = when {
                merged.isEmpty() ->
                    "لم تصل مكتبة فيديو قابلة للقراءة. تحقق من الاتصال ثم أعد المحاولة."
                failed > 0 ->
                    "تم تحميل مصادر الأفلام المفتوحة؛ تعذر تحديث " + failed + " من قوائم M3U."
                commonsEntries.isEmpty() ->
                    "تم تحميل القوائم والأفلام المفتوحة؛ تعذر تحديث دليل Wikimedia حالياً."
                else -> null
            }
            loading = false
        }
    }

    if (showPlayer) {
        CinemoraPlayerScreen(
            selectedUrls.ifEmpty { listOf(streamUrl.trim()) },
            selectedTitle,
            selectedDiagnostic
        ) { showPlayer = false }
    } else {
        CinemoraHomeScreen(
            streamUrl = streamUrl,
            onStreamUrlChange = { streamUrl = it; validationMessage = null },
            validationMessage = validationMessage,
            onPlay = {
                val scheme = runCatching { Uri.parse(streamUrl.trim()).scheme }.getOrNull()
                if (streamUrl.isBlank() || scheme !in setOf("http", "https")) {
                    validationMessage = "أدخل رابطاً كاملاً يبدأ بـ https:// أو http://"
                } else if (isBlockedArchiveUrl(streamUrl.trim())) {
                    validationMessage = "هذا المصدر غير مدعوم داخل CINEMORA. استخدم رابط فيديو مباشراً من مصدر آخر."
                } else {
                    selectedTitle = "مصدر مباشر"
                    selectedUrls = listOf(streamUrl.trim())
                    selectedDiagnostic = null
                    validationMessage = null
                    showPlayer = true
                }
            },
            catalogItems = catalog,
            catalogLoading = loading,
            catalogError = catalogError,
            catalogResolving = resolvingCatalogItem,
            onLoadCatalog = loadCatalog,
            onPlayCatalog = { entry ->
                scope.launch {
                    resolvingCatalogItem = true
                    val candidates = entry.streamUrls
                        .filter { it.startsWith("https://") || it.startsWith("http://") }
                        .filterNot(::isBlockedArchiveUrl)
                        .distinct()
                    selectedUrls = candidates
                    selectedDiagnostic = if (candidates.isEmpty()) {
                        "لا يتوفر رابط مباشر لهذا العنوان."
                    } else null
                    streamUrl = candidates.firstOrNull().orEmpty()
                    selectedTitle = entry.title
                    resolvingCatalogItem = false
                    showPlayer = true
                }
            }
        )
    }
}

@Composable
private fun CinemoraHomeScreen(
    streamUrl: String,
    onStreamUrlChange: (String) -> Unit,
    validationMessage: String?,
    onPlay: () -> Unit,
    catalogItems: List<CatalogEntry>,
    catalogLoading: Boolean,
    catalogError: String?,
    catalogResolving: Boolean,
    onLoadCatalog: () -> Unit,
    onPlayCatalog: (CatalogEntry) -> Unit
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Column(
            Modifier.fillMaxSize().background(Ink).verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp).padding(top = 24.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("CINEMORA", color = Gold, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.2.sp)
                    Text("عالمك السينمائي بلا حدود", color = Muted, fontSize = 12.sp)
                }
                Spacer(Modifier.weight(1f))
                Text("الإصدار 0.4.5 تجريبي", color = Muted, fontSize = 11.sp)
            }
            Box(
                Modifier.fillMaxWidth().height(218.dp).clip(RoundedCornerShape(26.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF30271D), Color(0xFF191923), Color(0xFF101117))))
                    .padding(23.dp)
            ) {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                    Surface(color = Color(0x33D8B77A), shape = RoundedCornerShape(50.dp)) {
                        Text("تجربة سينمائية جديدة", color = Gold, fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("كل حكاية تبدأ\nبمشهد.", color = Ivory, fontSize = 31.sp, lineHeight = 39.sp, fontWeight = FontWeight.Bold)
                        Text("YOUR SCREEN. YOUR STORIES.", color = Gold, fontSize = 10.sp, letterSpacing = 1.6.sp)
                    }
                }
            }
            CatalogSection(catalogItems, catalogLoading, catalogError, catalogResolving, onLoadCatalog, onPlayCatalog)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("اختبر المشغّل برابط تملكه", color = Ivory, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("أدخل رابط فيديو مباشر أو بث تملك حق الوصول إليه، وسيعمل داخل مشغّل سينيمورا.",
                    color = Muted, fontSize = 13.sp, lineHeight = 20.sp)
                OutlinedTextField(
                    value = streamUrl, onValueChange = onStreamUrlChange,
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("رابط الفيديو أو البث") },
                    placeholder = { Text("https://example.com/video.mp4") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Ivory, unfocusedTextColor = Ivory,
                        focusedBorderColor = Gold, unfocusedBorderColor = Border,
                        focusedLabelColor = Gold, cursorColor = Gold
                    ),
                    shape = RoundedCornerShape(15.dp)
                )
                if (validationMessage != null) Text(validationMessage, color = Color(0xFFFF8F86), fontSize = 12.sp)
                Button(onClick = onPlay, modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(15.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) {
                    Text("فتح المشغّل", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }

            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("صيغ التشغيل", color = Ivory, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FormatPill("MP4"); FormatPill("HLS"); FormatPill("DASH")
                    }
                    Text("ظهور العنوان في القائمة لا يعني أن رابط الفيديو ما زال متاحاً. سيعرض المشغّل سبب الفشل بدلاً من البقاء على شاشة التحميل دون تفسير.",
                        color = Muted, fontSize = 11.sp, lineHeight = 18.sp)
                }
            }
            Text("CINEMORA  •  MADE FOR THE BIG MOMENTS", color = Color(0xFF77746E),
                fontSize = 9.sp, letterSpacing = 1.1.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun CatalogSection(
    items: List<CatalogEntry>, isLoading: Boolean, error: String?, isResolving: Boolean,
    onLoad: () -> Unit, onPlay: (CatalogEntry) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    var typeFilter by rememberSaveable { mutableStateOf("الكل") }
    var categoryFilter by rememberSaveable { mutableStateOf("كل التصنيفات") }
    var page by rememberSaveable { mutableIntStateOf(0) }
    val pageSize = 24
    val categories = remember(items) {
        items.map { it.category }.filter { it.isNotBlank() && it != "متنوع" }.distinct().sorted()
    }
    val filtered = remember(items, query, typeFilter, categoryFilter) {
        items.filter { item ->
            val typeOk = typeFilter == "الكل" ||
                (typeFilter == "أفلام" && item.contentType == "فيلم") ||
                (typeFilter == "مسلسلات" && item.contentType == "مسلسل")
            val categoryOk = categoryFilter == "كل التصنيفات" || item.category == categoryFilter
            val q = query.trim()
            val queryOk = q.isBlank() || item.title.contains(q, true) ||
                item.category.contains(q, true) || item.year.orEmpty().contains(q, true) ||
                item.language.orEmpty().contains(q, true)
            typeOk && categoryOk && queryOk
        }
    }
    val pages = ((filtered.size + pageSize - 1) / pageSize).coerceAtLeast(1)
    val currentPage = page.coerceIn(0, pages - 1)
    val pageItems = filtered.drop(currentPage * pageSize).take(pageSize)
    LaunchedEffect(items.size) { page = 0 }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("مكتبة الأفلام والمسلسلات", color = Ivory, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("تظهر النتائج على صفحات، ويمكنك البحث والتصفية حسب نوع المحتوى والتصنيف.",
            color = Muted, fontSize = 12.sp, lineHeight = 19.sp)
        Button(onClick = onLoad, enabled = !isLoading, modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) {
            Text(if (isLoading) "جارٍ تحديث القوائم…" else if (items.isEmpty()) "تحميل مكتبة الأفلام والمسلسلات" else "تحديث المكتبة")
        }
        if (error != null) Text(error, color = Color(0xFFFFA19A), fontSize = 12.sp, lineHeight = 18.sp)
        if (isResolving) Text("جارٍ جمع روابط التشغيل البديلة من بيانات المصدر…", color = Gold, fontSize = 12.sp)
        if (items.isEmpty()) {
            Text("حمّل القوائم لعرض الأفلام والمسلسلات المتاحة.", color = Muted, fontSize = 12.sp)
        } else {
            Text("إجمالي المكتبة: " + items.size + " مادة • أفلام " +
                items.count { it.contentType == "فيلم" } + " • مسلسلات " +
                items.count { it.contentType == "مسلسل" },
                color = Gold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = query, onValueChange = { query = it; page = 0 },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("ابحث باسم الفيلم أو السنة أو اللغة") },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Ivory, unfocusedTextColor = Ivory,
                    focusedBorderColor = Gold, unfocusedBorderColor = Border,
                    focusedLabelColor = Gold, cursorColor = Gold
                ),
                shape = RoundedCornerShape(14.dp)
            )
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("الكل", "أفلام", "مسلسلات").forEach { option ->
                    FilterChip(selected = typeFilter == option,
                        onClick = { typeFilter = option; page = 0 }, label = { Text(option) })
                }
            }
            if (categories.isNotEmpty()) {
                Text("التصنيف", color = Ivory, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = categoryFilter == "كل التصنيفات",
                        onClick = { categoryFilter = "كل التصنيفات"; page = 0 },
                        label = { Text("كل التصنيفات") })
                    categories.forEach { cat ->
                        FilterChip(selected = categoryFilter == cat,
                            onClick = { categoryFilter = cat; page = 0 }, label = { Text(cat) })
                    }
                }
            }
            Text("النتائج: " + filtered.size + " • الصفحة " + (currentPage + 1) + " من " + pages,
                color = Muted, fontSize = 11.sp)
            if (pageItems.isEmpty()) {
                Text("لا توجد نتائج تطابق البحث أو التصنيف المحدد.", color = Muted, fontSize = 13.sp)
            } else {
                pageItems.forEach { entry ->
                    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp),
                        colors = CardDefaults.cardColors(containerColor = Panel)) {
                        Row(Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(entry.title, color = Ivory, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text(entry.contentType + " • " + entry.category +
                                    (entry.year?.let { " • " + it } ?: ""), color = Muted, fontSize = 11.sp)
                                entry.language?.takeIf { it.isNotBlank() }?.let {
                                    Text("اللغة: " + it, color = Muted, fontSize = 10.sp)
                                }
                                Text(entry.source, color = Color(0xFF8C897F), fontSize = 10.sp)
                                entry.license?.takeIf { it.isNotBlank() }?.let {
                                    Text("الترخيص: " + it, color = Color(0xFF8C897F), fontSize = 9.sp)
                                }
                            }
                            Button(onClick = { onPlay(entry) }, shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) {
                                Text("تشغيل", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { page = (currentPage - 1).coerceAtLeast(0) },
                    enabled = currentPage > 0, modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Panel, contentColor = Gold,
                        disabledContainerColor = Color(0xFF202127), disabledContentColor = Muted)) {
                    Text("السابق")
                }
                Button(onClick = { page = (currentPage + 1).coerceAtMost(pages - 1) },
                    enabled = currentPage < pages - 1, modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Panel, contentColor = Gold,
                        disabledContainerColor = Color(0xFF202127), disabledContentColor = Muted)) {
                    Text("التالي")
                }
            }
        }
    }
}

@Composable
private fun FormatPill(label: String) {
    Surface(color = Color(0xFF292A31), shape = RoundedCornerShape(12.dp)) {
        Text(label, color = Gold, textAlign = TextAlign.Center, fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
    }
}
