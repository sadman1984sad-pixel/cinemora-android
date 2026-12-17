package com.cinemora.app

import android.net.Uri
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.CompositionLocalProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URL

private val Ink = Color(0xFF090A0E)
private val Panel = Color(0xFF171920)
private val Gold = Color(0xFFD8B77A)
private val Ivory = Color(0xFFF3F0E9)
private val Muted = Color(0xFFAAA7A0)
private val Border = Color(0xFF34343B)

private data class CatalogEntry(
    val title: String,
    val category: String,
    val contentType: String,
    val language: String?,
    val year: String?,
    val logoUrl: String?,
    val streamUrl: String,
    val source: String
)

private data class PlaylistSource(
    val name: String,
    val url: String
)

private val PLAYLIST_SOURCES = listOf(
    PlaylistSource(
        "Nexonic • أفلام",
        "https://nexonic-technologies.github.io/nexonic-iptv/playlists/vod/movies.m3u"
    ),
    PlaylistSource(
        "Nexonic • مسلسلات",
        "https://nexonic-technologies.github.io/nexonic-iptv/playlists/vod/series.m3u"
    ),
    PlaylistSource(
        "Legal Free IPTV • أفلام",
        "https://biskyt.github.io/legalFreeIPTVplaylist/movies.m3u"
    ),
    PlaylistSource(
        "Legal Free IPTV • مسلسلات",
        "https://biskyt.github.io/legalFreeIPTVplaylist/series.m3u"
    ),
    PlaylistSource(
        "Public Domain • أفلام كلاسيكية",
        "https://raw.githubusercontent.com/onlinem3u/publicdomainm3u/main/movies.m3u"
    )
)

private fun parseM3u(text: String, source: String, defaultType: String): List<CatalogEntry> {
    val entries = mutableListOf<CatalogEntry>()
    var metadata = ""
    var title = ""

    fun attr(line: String, key: String): String? =
        Regex("""$key="([^"]*)"""", RegexOption.IGNORE_CASE)
            .find(line)?.groupValues?.getOrNull(1)

    text.lineSequence().forEach { rawLine ->
        val line = rawLine.trim()
        when {
            line.startsWith("#EXTINF", ignoreCase = true) -> {
                metadata = line
                title = line.substringAfterLast(',', "").trim()
            }
            line.startsWith("http://") || line.startsWith("https://") -> {
                if (title.isNotBlank()) {
                    val group = attr(metadata, "group-title") ?: "غير مصنف"
                    val declaredType = attr(metadata, "tvg-type")
                    val contentType = when {
                        declaredType.equals("series", true) -> "مسلسل"
                        declaredType.equals("movie", true) -> "فيلم"
                        group.startsWith("Series", true) -> "مسلسل"
                        group.startsWith("Movies", true) -> "فيلم"
                        else -> defaultType
                    }
                    entries += CatalogEntry(
                        title = title,
                        category = group.removePrefix("Movies:").removePrefix("Series:").trim(),
                        contentType = contentType,
                        language = attr(metadata, "tvg-language"),
                        year = attr(metadata, "year"),
                        logoUrl = attr(metadata, "tvg-logo"),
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
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    var validationMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var catalogItems by remember { mutableStateOf(emptyList<CatalogEntry>()) }
    var catalogLoading by remember { mutableStateOf(false) }
    var catalogError by remember { mutableStateOf<String?>(null) }

    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val loadCatalog: () -> Unit = {
        scope.launch {
            catalogLoading = true
            catalogError = null
            val result = withContext(Dispatchers.IO) {
                PLAYLIST_SOURCES.map { source ->
                    val parsed = runCatching {
                        val body = URL(source.url).openConnection().apply {
                            connectTimeout = 12000
                            readTimeout = 30000
                            setRequestProperty("User-Agent", "CINEMORA-Android/0.3")
                        }.getInputStream().bufferedReader(Charsets.UTF_8).use { it.readText() }
                        parseM3u(
                            body,
                            source.name,
                            if (source.name.contains("مسلسلات")) "مسلسل" else "فيلم"
                        )
                    }
                    source.name to parsed
                }
            }
            val successful = result.filter { it.second.isSuccess }
            val merged = successful.flatMap { it.second.getOrDefault(emptyList()) }
                .distinctBy { it.streamUrl }
            catalogItems = merged
            val failedCount = result.size - successful.size
            if (merged.isEmpty()) {
                catalogError = "لم نتمكن من جلب أي قائمة. تحقق من الإنترنت ثم أعد المحاولة."
            } else if (failedCount > 0) {
                catalogError = "تم تحميل " + successful.size + " من " + result.size +
                    " مصادر؛ بعض القوائم لم تستجب."
            }
            catalogLoading = false
        }
    }

    val openOfficialSource: (String) -> Unit = { url ->
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            catalogError = "تعذّر فتح المصدر الرسمي على هذا الجهاز."
        }
    }

    if (showPlayer) {
        CinemoraPlayerScreen(url = streamUrl.trim(), onBack = { showPlayer = false })
    } else {
        CinemoraHomeScreen(
            streamUrl = streamUrl,
            onStreamUrlChange = {
                streamUrl = it
                validationMessage = null
            },
            validationMessage = validationMessage,
            onPlay = {
                val scheme = runCatching { Uri.parse(streamUrl.trim()).scheme }.getOrNull()
                if (streamUrl.isBlank() || scheme !in setOf("http", "https")) {
                    validationMessage = "أدخل رابطاً كاملاً يبدأ بـ https:// أو http://"
                } else {
                    validationMessage = null
                    showPlayer = true
                }
            },
            catalogItems = catalogItems,
            catalogLoading = catalogLoading,
            catalogError = catalogError,
            onLoadCatalog = loadCatalog,
            onPlayCatalog = { url ->
                streamUrl = url
                showPlayer = true
            },
            onOpenOfficialSource = openOfficialSource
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
    onPlayCatalog: (String) -> Unit,
    onOpenOfficialSource: (String) -> Unit
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Ink)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .padding(top = 24.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "CINEMORA",
                        color = Gold,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 2.2.sp
                    )
                    Text(
                        text = "عالمك السينمائي بلا حدود",
                        color = Muted,
                        fontSize = 12.sp
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "الإصدار 0.3 تجريبي",
                    color = Muted,
                    fontSize = 11.sp
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(218.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                Color(0xFF30271D),
                                Color(0xFF191923),
                                Color(0xFF101117)
                            )
                        )
                    )
                    .padding(23.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        color = Color(0x33D8B77A),
                        shape = RoundedCornerShape(50.dp)
                    ) {
                        Text(
                            text = "تجربة سينمائية جديدة",
                            color = Gold,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "كل حكاية تبدأ\nبمشهد.",
                            color = Ivory,
                            fontSize = 31.sp,
                            lineHeight = 39.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "YOUR SCREEN. YOUR STORIES.",
                            color = Gold,
                            fontSize = 10.sp,
                            letterSpacing = 1.6.sp
                        )
                    }
                }
            }

            CatalogSection(
                items = catalogItems,
                isLoading = catalogLoading,
                error = catalogError,
                onLoad = onLoadCatalog,
                onPlay = onPlayCatalog,
                onOpenOfficialSource = onOpenOfficialSource
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "اختبر المشغّل",
                    color = Ivory,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "أدخل رابط فيديو أو بث تملك حق الوصول إليه، وشغّله داخل سينيمورا.",
                    color = Muted,
                    fontSize = 13.sp,
                    lineHeight = 20.sp
                )
                OutlinedTextField(
                    value = streamUrl,
                    onValueChange = onStreamUrlChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("رابط الفيديو أو البث") },
                    placeholder = { Text("https://example.com/video.m3u8") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Ivory,
                        unfocusedTextColor = Ivory,
                        focusedBorderColor = Gold,
                        unfocusedBorderColor = Border,
                        focusedLabelColor = Gold,
                        cursorColor = Gold
                    ),
                    shape = RoundedCornerShape(15.dp)
                )
                if (validationMessage != null) {
                    Text(
                        text = validationMessage,
                        color = Color(0xFFFF8F86),
                        fontSize = 12.sp
                    )
                }
                Button(
                    onClick = onPlay,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(15.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Gold,
                        contentColor = Ink
                    )
                ) {
                    Text(
                        text = "فتح المشغّل",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Panel)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "أساس التشغيل",
                        color = Ivory,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FormatPill("MP4")
                        FormatPill("HLS")
                        FormatPill("DASH")
                    }
                    Text(
                        text = "المصادر والملفات غير المصرّح بها لن تُضاف إلى المكتبة. جودة التشغيل تعتمد أيضاً على المصدر والجهاز.",
                        color = Muted,
                        fontSize = 11.sp,
                        lineHeight = 18.sp
                    )
                }
            }

            Text(
                text = "CINEMORA  •  MADE FOR THE BIG MOMENTS",
                color = Color(0xFF77746E),
                fontSize = 9.sp,
                letterSpacing = 1.1.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}


@Composable
private fun CatalogSection(
    items: List<CatalogEntry>,
    isLoading: Boolean,
    error: String?,
    onLoad: () -> Unit,
    onPlay: (String) -> Unit,
    onOpenOfficialSource: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("مكتبة التجربة الأولى", color = Ivory, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(
            "نجلب قائمة أفلام عامة بصيغة M3U، ثم نفتح رابط الفيلم المختار داخل مشغّل CINEMORA الأصلي.",
            color = Muted, fontSize = 12.sp, lineHeight = 19.sp
        )
        Button(
            onClick = onLoad,
            enabled = !isLoading,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.width(18.dp).height(18.dp),
                    color = Ink,
                    strokeWidth = 2.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text("جارٍ تحديث القائمة…")
            } else {
                Text(if (items.isEmpty()) "تحميل عينة الأفلام" else "تحديث قائمة الأفلام")
            }
        }
        if (error != null) Text(error, color = Color(0xFFFF8F86), fontSize = 12.sp)

        if (items.isNotEmpty()) {
            Text(
                "تم جمع " + items.size + " مادة من عدة قوائم — أول 20 عنواناً للعرض",
                color = Gold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FormatPill("أفلام " + items.count { it.contentType == "فيلم" })
                FormatPill("مسلسلات " + items.count { it.contentType == "مسلسل" })
            }
            items.take(20).forEach { entry ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(15.dp),
                    colors = CardDefaults.cardColors(containerColor = Panel)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(entry.title, color = Ivory, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                entry.contentType + " • " + entry.category +
                                    (entry.year?.let { " • " + it } ?: ""),
                                color = Muted,
                                fontSize = 11.sp
                            )
                            Text(entry.source, color = Color(0xFF8C897F), fontSize = 10.sp)
                        }
                        Button(
                            onClick = { onPlay(entry.streamUrl) },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
                        ) {
                            Text("تشغيل", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        Text(
            "اكتشاف السينما التايلاندية والفلبينية والآسيوية",
            color = Ivory, fontSize = 16.sp, fontWeight = FontWeight.Bold
        )
        Text(
            "بوابات رسمية لاكتشاف المحتوى. قد تفتح تطبيقها أو موقعها، وقد يتطلب بعض المحتوى اشتراكاً أو يكون مقيداً جغرافياً؛ لا نعرضها كروابط M3U مباشرة.",
            color = Muted, fontSize = 11.sp, lineHeight = 18.sp
        )
        OfficialSourceRow(
            "GMMTV Official • تايلاند",
            "مسلسلات وأعمال تايلاندية منشورة عبر القناة الرسمية",
            "https://www.youtube.com/@gmmtv", onOpenOfficialSource
        )
        OfficialSourceRow(
            "Viu • دراما آسيوية",
            "أعمال تايلاندية وكورية وصينية ويابانية؛ التوفر يختلف حسب البلد",
            "https://www.viu.com/", onOpenOfficialSource
        )
        OfficialSourceRow(
            "Cinema One PH • الفلبين",
            "أفلام فلبينية وبرامج وأعمال سينمائية على القناة الرسمية",
            "https://www.youtube.com/@CinemaOnePH", onOpenOfficialSource
        )
        OfficialSourceRow(
            "JuanFlix • الفلبين",
            "منصة مجلس تطوير الأفلام الفلبيني؛ أفلام كلاسيكية ومستقلة ومهرجانات",
            "https://juanflix.com.ph/", onOpenOfficialSource
        )
        OfficialSourceRow(
            "iWant • الفلبين",
            "أفلام ومسلسلات فلبينية؛ بعض المشاهدة المجانية مرتبطة بالمنطقة",
            "https://iwant.ph/", onOpenOfficialSource
        )

        Text("تصنيفات المحتوى المستهدفة", color = Ivory, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FormatPill("تايلاندي")
            FormatPill("فلبيني")
            FormatPill("آسيوي")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FormatPill("ذكاء اصطناعي")
            FormatPill("خيال علمي")
            FormatPill("+18 غير صريح")
        }
        Text(
            "التصنيف +18 سيقتصر على أعمال ناضجة غير إباحية، مع إظهار التصنيف العمري والتحذيرات. لا تُضاف الأفلام التجارية الحديثة إلى التشغيل المباشر إلا من مصدر يملك حق عرضها.",
            color = Muted, fontSize = 11.sp, lineHeight = 18.sp
        )
    }
}

@Composable
private fun OfficialSourceRow(
    title: String,
    subtitle: String,
    url: String,
    onOpen: (String) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onOpen(url) },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(title, color = Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Muted, fontSize = 11.sp, lineHeight = 17.sp)
            Text("فتح المصدر الرسمي ↗", color = Ivory, fontSize = 11.sp)
        }
    }
}

@Composable
private fun FormatPill(label: String) {
    Surface(
        modifier = Modifier.width(82.dp),
        color = Color(0xFF292A31),
        shape = RoundedCornerShape(12.dp)
    ) {
        Text(
            text = label,
            color = Gold,
            textAlign = TextAlign.Center,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(vertical = 10.dp)
        )
    }
}
