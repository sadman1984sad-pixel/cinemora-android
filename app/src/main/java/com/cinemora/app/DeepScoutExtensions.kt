package com.cinemora.app

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

private data class CommunityScoutHit(
    val title: String,
    val url: String,
    val platform: String
)

@Composable
internal fun DeepScoutExtensionsPanel(
    query: String,
    descriptionMode: Boolean,
    onDescriptionModeChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedImages by remember { mutableStateOf(emptyList<Uri>()) }
    var communityLink by remember { mutableStateOf("") }
    var socialResults by remember { mutableStateOf(emptyList<CommunityScoutHit>()) }
    var socialLoading by remember { mutableStateOf(false) }
    var socialMessage by remember { mutableStateOf<String?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris -> selectedImages = uris.take(5) }

    fun searchCommunities() {
        val term = query.trim()
        if (term.length < 2 || socialLoading) return
        socialLoading = true
        socialMessage = "يجري البحث في الصفحات العامة المفهرسة فقط…"
        scope.launch {
            try {
                val hits = kotlinx.coroutines.withTimeout(30000L) {
                    searchPublicCommunityPages(term)
                }
                socialResults = hits
                socialMessage = if (hits.isEmpty()) {
                    "لم تُرجع محركات الفهرسة صفحات عامة مطابقة. هذا لا يعني عدم وجود منشورات أو مجموعات."
                } else {
                    "عُثر على ${hits.size} صفحة عامة مفهرسة. لم تتم قراءة محتوى مجموعات خاصة أو مجموعات تتطلب الانضمام."
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                socialMessage = "تعذر البحث في الصفحات الاجتماعية حالياً. يمكنك فتح بحث المنصة مباشرة."
            } finally {
                socialLoading = false
            }
        }
    }

    fun openCommunityUrl() {
        val uri = runCatching { Uri.parse(communityLink.trim()) }.getOrNull() ?: return
        if (!isApprovedCommunityUrl(uri)) {
            socialMessage = "أدخل رابط HTTPS لقناة/مجموعة Telegram أو مجتمع Reddit أو Discord أو Mastodon أو Lemmy."
            return
        }
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
        }.onFailure {
            socialMessage = "تعذر فتح الرابط. تحقق من تثبيت التطبيق أو افتحه في المتصفح."
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF151021))
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(13.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Text(
                    "NATURAL LANGUAGE MOVIE FINDER",
                    color = Color(0xFFC49AFF),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp
                )
                Text(
                    "ابحث بوصف القصة أو مشهد تتذكره",
                    color = Color(0xFFF0EAF8),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    FilterChip(
                        selected = !descriptionMode,
                        onClick = { onDescriptionModeChange(false) },
                        label = { Text("اسم / ممثل", fontSize = 10.sp) }
                    )
                    FilterChip(
                        selected = descriptionMode,
                        onClick = { onDescriptionModeChange(true) },
                        label = { Text("وصف قصة / مشهد", fontSize = 10.sp) }
                    )
                }
                Text(
                    "يمكن وصف الفيلم كاملاً أو مشهد واحد أو شخصية أو النهاية. البحث يقارن الكلمات مع بيانات الأفلام وفهارس الويب؛ النتائج احتمالات وليست تحديداً مؤكداً.",
                    color = Color(0xFFA99FBD),
                    fontSize = 10.sp,
                    lineHeight = 15.sp
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF151021))
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(13.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("VISUAL MOVIE SEARCH", color = Color(0xFFC49AFF), fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                Text("ابحث عن الفيلم من لقطة شاشة أو صورة", color = Color(0xFFF0EAF8),
                    fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = { imagePicker.launch("image/*") },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFC49AFF))
                    ) { Text("اختيار لقطات (حتى 5)", fontSize = 11.sp) }
                    if (selectedImages.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { selectedImages = emptyList() },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFA99FBD))
                        ) { Text("إزالة الكل", fontSize = 10.sp) }
                    }
                }
                if (selectedImages.isNotEmpty()) {
                    Text("اللقطات المختارة: ${selectedImages.size} / 5", color = Color(0xFFC49AFF),
                        fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        selectedImages.forEachIndexed { index, uri ->
                            AsyncImage(
                                model = uri,
                                contentDescription = "لقطة ${index + 1} للبحث البصري",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(width = 112.dp, height = 88.dp)
                                    .clip(RoundedCornerShape(9.dp)).background(Color(0xFF090610))
                            )
                        }
                    }
                    Button(
                        onClick = {
                            val first = selectedImages.first()
                            val clip = ClipData.newUri(context.contentResolver, "CINEMORA visual search", first)
                            selectedImages.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
                            val shareIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                                type = "image/*"
                                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(selectedImages))
                                clipData = clip
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(shareIntent, "اختر Google Lens أو تطبيق بحث بصري"))
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFC49AFF),
                            contentColor = Color(0xFF090610)
                        )
                    ) { Text("مشاركة اللقطات إلى البحث البصري", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                } else Text(
                    "اختر من لقطة واحدة إلى خمس لقطات من الفيلم نفسه، ثم شاركها مع Google Lens أو تطبيق بحث صور متوافق. بعد معرفة اسم محتمل، أعد البحث عنه داخل Deep Scout.",
                    color = Color(0xFFA99FBD), fontSize = 10.sp, lineHeight = 15.sp
                )
                Text(
                    "ملاحظة: المطابقة البصرية تتم في تطبيق البحث الذي تختاره، وليست تعرّفاً آلياً داخلياً من CINEMORA في هذه النسخة.",
                    color = Color(0xFFA99FBD), fontSize = 9.sp, lineHeight = 14.sp
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF151021))
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(13.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Text("SOCIAL & TELEGRAM SCOUT", color = Color(0xFFC49AFF), fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                Text("البحث في المجتمعات والقنوات العامة", color = Color(0xFFF0EAF8),
                    fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(
                    "يفحص البحث صفحات عامة مفهرسة من Telegram وReddit وDiscord وMastodon وLemmy. لا يقرأ رسائل المجموعات الخاصة أو المدفوعة تلقائياً.",
                    color = Color(0xFFA99FBD), fontSize = 10.sp, lineHeight = 15.sp
                )
                Button(
                    onClick = { searchCommunities() },
                    enabled = query.trim().length >= 2 && !socialLoading,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFC49AFF),
                        contentColor = Color(0xFF090610)
                    )
                ) {
                    if (socialLoading) {
                        CircularProgressIndicator(Modifier.size(15.dp), color = Color(0xFF090610), strokeWidth = 2.dp)
                        Spacer(Modifier.size(7.dp))
                    }
                    Text(if (socialLoading) "جارٍ فحص الفهارس العامة…" else "ابحث في Telegram والمنصات الاجتماعية",
                        fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedTextField(
                    value = communityLink,
                    onValueChange = { communityLink = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("رابط قناة أو مجموعة أو مجتمع") },
                    placeholder = { Text("https://t.me/...") }
                )
                OutlinedButton(
                    onClick = { openCommunityUrl() },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFC49AFF))
                ) { Text("افتح الرابط في التطبيق الرسمي", fontSize = 10.sp) }
                socialMessage?.let {
                    Text(it, color = Color(0xFFA99FBD), fontSize = 10.sp, lineHeight = 15.sp)
                }
                socialResults.forEach { hit ->
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(hit.platform, color = Color(0xFFC49AFF), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Text(hit.title, color = Color(0xFFF0EAF8), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        OutlinedButton(
                            onClick = {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(hit.url))) }
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFC49AFF))
                        ) { Text("افتح النتيجة العامة", fontSize = 9.sp) }
                    }
                }
                Text(
                    "المجموعات التي تتطلب الانضمام: افتحها بحسابك بعد الحصول على دعوة أو اشتراك مشروع. يمكن للتطبيق عرض رابطها فقط؛ ولا يتجاوز الدعوات أو الدفع أو صلاحيات Telegram. لا توجد فهرسة شاملة للمجموعات الخاصة أو محتوى Dark Web.",
                    color = Color(0xFFA99FBD), fontSize = 9.sp, lineHeight = 14.sp
                )
            }
        }
        AdultSourceScoutPanel(query = query)
    }
}

private fun isApprovedCommunityUrl(uri: Uri): Boolean {
    val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
    if (uri.scheme != "https" || host.isBlank()) return false
    return host == "t.me" || host == "telegram.me" ||
        host == "reddit.com" || host.endsWith(".reddit.com") ||
        host == "discord.com" || host.endsWith(".discord.com") ||
        host == "mastodon.social" || host.endsWith(".mastodon.social") ||
        host == "lemmy.world" || host.endsWith(".lemmy.world")
}

private suspend fun searchPublicCommunityPages(rawQuery: String): List<CommunityScoutHit> =
    withContext(Dispatchers.IO) {
        val clean = rawQuery.trim()
            .replace(Regex("""[^\u0600-\u06FF\p{L}\p{N}\s'-]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .take(90)
        if (clean.length < 2) return@withContext emptyList()
        val searches = listOf(
            "site:t.me/s \"$clean\" (film OR movie OR series)",
            "site:reddit.com \"$clean\" (film OR movie OR series)",
            "site:discord.com/invite \"$clean\" movie",
            "(site:lemmy.world OR site:mastodon.social) \"$clean\" film"
        )
        searches.map { term ->
            async { fetchCommunitySearchResults(term) }
        }.awaitAll().flatten().distinctBy { it.url }.take(25)
    }

private fun fetchCommunitySearchResults(term: String): List<CommunityScoutHit> {
    val endpoint = "https://html.duckduckgo.com/html/?q=" +
        java.net.URLEncoder.encode(term, "UTF-8")
    val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
        connectTimeout = 4500
        readTimeout = 5500
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
        setRequestProperty("Accept", "text/html")
    }
    try {
        if (connection.responseCode !in 200..299) return emptyList()
        val html = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText().take(900_000) }
        val pattern = Regex("""(?is)<a[^>]+class=["'][^"']*result__a[^"']*["'][^>]+href=["']([^"']+)["'][^>]*>(.*?)</a>""")
        return pattern.findAll(html).mapNotNull { match ->
            var href = match.groupValues[1]
            if (href.startsWith("//")) href = "https:$href"
            if (href.contains("uddg=")) {
                href = runCatching {
                    Uri.parse("https://duckduckgo.com$href").getQueryParameter("uddg") ?: href
                }.getOrDefault(href)
            }
            val uri = runCatching { Uri.parse(href) }.getOrNull() ?: return@mapNotNull null
            if (!isApprovedCommunityUrl(uri)) return@mapNotNull null
            val title = android.text.Html.fromHtml(
                match.groupValues[2], android.text.Html.FROM_HTML_MODE_COMPACT
            ).toString().replace(Regex("""\s+"""), " ").trim().take(160)
            if (title.isBlank()) return@mapNotNull null
            val host = uri.host.orEmpty().lowercase(Locale.ROOT)
            val platform = when {
                host == "t.me" || host == "telegram.me" -> "Telegram • صفحة عامة مفهرسة"
                host == "reddit.com" || host.endsWith(".reddit.com") -> "Reddit • منشور/مجتمع عام"
                host == "discord.com" || host.endsWith(".discord.com") -> "Discord • رابط دعوة عام"
                host.contains("lemmy") -> "Lemmy • مجتمع عام"
                else -> "Mastodon • صفحة عامة"
            }
            CommunityScoutHit(title, uri.toString(), platform)
        }.toList()
    } finally {
        connection.disconnect()
    }
}
