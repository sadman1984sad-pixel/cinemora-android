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
    val streamUrl: String, val source: String
)
private data class PlaylistSource(val name: String, val url: String, val defaultType: String)

private val PLAYLIST_SOURCES = listOf(
    PlaylistSource("Nexonic • أفلام", "https://nexonic-technologies.github.io/nexonic-iptv/playlists/vod/movies.m3u", "فيلم"),
    PlaylistSource("Nexonic • مسلسلات", "https://nexonic-technologies.github.io/nexonic-iptv/playlists/vod/series.m3u", "مسلسل"),
    PlaylistSource("Legal Free IPTV • أفلام", "https://biskyt.github.io/legalFreeIPTVplaylist/movies.m3u", "فيلم"),
    PlaylistSource("Legal Free IPTV • مسلسلات", "https://biskyt.github.io/legalFreeIPTVplaylist/series.m3u", "مسلسل"),
    PlaylistSource("Public Domain • أفلام كلاسيكية", "https://raw.githubusercontent.com/onlinem3u/publicdomainm3u/main/movies.m3u", "فيلم")
)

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

private fun includes(value: String, vararg words: String): Boolean =
    words.any { value.contains(it, ignoreCase = true) }

private fun classifyCategory(group: String?, genre: String?, title: String): String {
    val cleanedGroup = group.orEmpty().replace(
        Regex("""(?i)^(movies?|series?|vod)\s*[:|•/\-]*\s*"""), ""
    )
    val value = listOf(genre.orEmpty(), cleanedGroup, title).joinToString(" ").lowercase(Locale.ROOT)
    return when {
        includes(value, "documentary", "documentaries", "وثائقي", "وثائقية") -> "وثائقي"
        includes(value, "animation", "animated", "anime", "cartoon", "أنمي", "كرتون", "رسوم متحركة") -> "أنيميشن وأنمي"
        includes(value, "science fiction", "sci-fi", "scifi", "fantasy", "خيال علمي", "فانتازيا") -> "خيال علمي وفانتازيا"
        includes(value, "horror", "thriller", "رعب", "إثارة", "تشويق") -> "رعب وتشويق"
        includes(value, "crime", "mystery", "detective", "جريمة", "غموض", "تحقيق") -> "جريمة وغموض"
        includes(value, "comedy", "كوميدي", "كوميديا") -> "كوميديا"
        includes(value, "romance", "romantic", "رومانسي", "رومانسية") -> "رومانسي"
        includes(value, "action", "adventure", "أكشن", "مغامرات") -> "أكشن ومغامرات"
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
    text.lineSequence().forEach { raw ->
        val line = raw.trim().removePrefix("\uFEFF").trim()
        when {
            line.startsWith("#EXTINF", true) -> {
                metadata = line
                title = extractExtInfTitle(line)
            }
            line.startsWith("http://", true) || line.startsWith("https://", true) -> {
                if (title.isNotBlank()) {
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
                        streamUrl = line,
                        source = source
                    )
                }
                metadata = ""
                title = ""
            }
        }
    }
    return entries
}

@Composable
fun CinemoraRoot() {
    var streamUrl by rememberSaveable { mutableStateOf("") }
    var selectedTitle by rememberSaveable { mutableStateOf("مصدر مباشر") }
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
                        connection.setRequestProperty("User-Agent", "CINEMORA-Android/0.4")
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
            val merged = successful.flatMap { it.second.getOrDefault(emptyList()) }.distinctBy { it.streamUrl }
            if (merged.isNotEmpty()) catalog = merged
            val failed = results.size - successful.size
            catalogError = when {
                merged.isEmpty() && catalog.isEmpty() -> "لم تصل أي قائمة قابلة للقراءة. تحقق من الاتصال أو أعد المحاولة."
                merged.isEmpty() -> "تعذر تحديث القوائم؛ احتفظنا بالنسخة السابقة من المكتبة."
                failed > 0 -> "تم تحديث " + successful.size + " من " + results.size + " مصادر. بعض المصادر لم تستجب."
                else -> null
            }
            loading = false
        }
    }

    if (showPlayer) {
        CinemoraPlayerScreen(streamUrl.trim(), selectedTitle) { showPlayer = false }
    } else {
        CinemoraHomeScreen(
            streamUrl = streamUrl,
            onStreamUrlChange = { streamUrl = it; validationMessage = null },
            validationMessage = validationMessage,
            onPlay = {
                val scheme = runCatching { Uri.parse(streamUrl.trim()).scheme }.getOrNull()
                if (streamUrl.isBlank() || scheme !in setOf("http", "https")) {
                    validationMessage = "أدخل رابطاً كاملاً يبدأ بـ https:// أو http://"
                } else {
                    selectedTitle = "مصدر مباشر"
                    validationMessage = null
                    showPlayer = true
                }
            },
            catalogItems = catalog,
            catalogLoading = loading,
            catalogError = catalogError,
            onLoadCatalog = loadCatalog,
            onPlayCatalog = { entry ->
                streamUrl = entry.streamUrl
                selectedTitle = entry.title
                showPlayer = true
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
                Text("الإصدار 0.4 تجريبي", color = Muted, fontSize = 11.sp)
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
            CatalogSection(catalogItems, catalogLoading, catalogError, onLoadCatalog, onPlayCatalog)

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
    items: List<CatalogEntry>, isLoading: Boolean, error: String?,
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
