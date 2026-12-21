package com.cinemora.app

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

private data class AdultSourceSpec(
    val name: String,
    val domain: String?,
    val access: String
)

private data class AdultSearchHit(
    val title: String,
    val url: String,
    val source: AdultSourceSpec,
    val productionYear: Int? = null,
    val durationSeconds: Long? = null
)

/*
 * Curated seed catalogue. Entries with a null domain are intentionally shown
 * as pending verification and are never searched or opened by guessed URLs.
 * The catalogue is a starting point, not a claim to enumerate the whole web.
 */
private val adultSourceCatalogue = listOf(
    AdultSourceSpec("TXXX", null, "لم يتم التحقق من النطاق الرسمي"),
    AdultSourceSpec("DesiGirl", null, "لم يتم التحقق من النطاق الرسمي"),
    AdultSourceSpec("XNXX", "xnxx.com", "محتوى مقيّد عمرياً"),
    AdultSourceSpec("XVideos", "xvideos.com", "محتوى مقيّد عمرياً"),
    AdultSourceSpec("xHamster", "xhamster.com", "محتوى مقيّد عمرياً"),
    AdultSourceSpec("PornGo", null, "لم يتم التحقق من النطاق الرسمي"),
    AdultSourceSpec("Eporner", "eporner.com", "محتوى مقيّد عمرياً"),
    AdultSourceSpec("Pornhub", "pornhub.com", "محتوى مقيّد عمرياً"),
    AdultSourceSpec("Luxe Video", null, "لم يتم التحقق من النطاق الرسمي"),
    AdultSourceSpec("Thumbzilla", "thumbzilla.com", "محتوى مقيّد عمرياً"),
    AdultSourceSpec("RedTube", "redtube.com", "محتوى مقيّد عمرياً"),
    AdultSourceSpec("YouPorn", "youporn.com", "محتوى مقيّد عمرياً"),
    AdultSourceSpec("Tube8", "tube8.com", "محتوى مقيّد عمرياً"),
    AdultSourceSpec("Noodlemagazine", "noodlemagazine.com", "تحذير: أُبلغ عن تحويلات من زر التشغيل إلى مواقع أخرى؛ لا تدخل بياناتك"),
    AdultSourceSpec("SpankBang", "spankbang.com", "محتوى مقيّد عمرياً"),
    AdultSourceSpec("Pornxxx", null, "لم يتم التحقق من النطاق الرسمي"),
    AdultSourceSpec("Brazzers", "brazzers.com", "قد يتطلب اشتراكاً"),
    AdultSourceSpec("Reality Kings", "realitykings.com", "قد يتطلب اشتراكاً"),
    AdultSourceSpec("Naughty America", "naughtyamerica.com", "قد يتطلب اشتراكاً"),
        AdultSourceSpec("ManyVids", "manyvids.com", "قد يتطلب حساباً أو شراءً"),
    AdultSourceSpec("Clips4Sale", "clips4sale.com", "قد يتطلب حساباً أو شراءً"),
    AdultSourceSpec("OnlyFans", "onlyfans.com", "محتوى منشئين؛ قد يتطلب اشتراكاً"),
    AdultSourceSpec("Fansly", "fansly.com", "محتوى منشئين؛ قد يتطلب اشتراكاً"),
    AdultSourceSpec("TNAFlix", "tnaflix.com", "محتوى مقيّد عمرياً"),
    AdultSourceSpec("Beeg", "beeg.com", "محتوى مقيّد عمرياً"),
    AdultSourceSpec("BangBros", "bangbros.com", "قد يتطلب اشتراكاً"),
    AdultSourceSpec("Digital Playground", "digitalplayground.com", "قد يتطلب اشتراكاً"),
    AdultSourceSpec("BANG!", "bang.com", "قد يتطلب اشتراكاً"),
    AdultSourceSpec("AdultEmpire", "adultempire.com", "شراء أو مشاهدة حسب العنوان"),
    AdultSourceSpec("TeamSkeet", "teamskeet.com", "قد يتطلب اشتراكاً"),
    AdultSourceSpec("Adult Time", "adulttime.xxx", "قد يتطلب اشتراكاً"),
    AdultSourceSpec("Vixen Plus", "vixenplus.com", "قد يتطلب اشتراكاً"),
    AdultSourceSpec("YouJizz", "youjizz.com", "محتوى مقيّد عمرياً"),
    AdultSourceSpec("Porn.com", "porn.com", "محتوى مقيّد عمرياً"),
    AdultSourceSpec("Motherless", "motherless.com", "محتوى مقيّد عمرياً؛ راجع شروط المنصة"),
    AdultSourceSpec("XHamster Live", "xhamsterlive.com", "بث مباشر للبالغين؛ قد يتطلب حساباً"),
    AdultSourceSpec("Chaturbate", "chaturbate.com", "بث مباشر للبالغين؛ قد يتطلب حساباً"),
    AdultSourceSpec("Stripchat", "stripchat.com", "بث مباشر للبالغين؛ قد يتطلب حساباً"),
    AdultSourceSpec("LiveJasmin", "livejasmin.com", "بث مباشر للبالغين؛ قد يتطلب حساباً"),
    AdultSourceSpec("BongaCams", "bongacams.com", "بث مباشر للبالغين؛ قد يتطلب حساباً"),
    AdultSourceSpec("CamSoda", "camsoda.com", "بث مباشر للبالغين؛ قد يتطلب حساباً"),
    AdultSourceSpec("MyFreeCams", "myfreecams.com", "بث مباشر للبالغين؛ قد يتطلب حساباً"),
    AdultSourceSpec("ManyVids", "manyvids.com", "محتوى منشئين؛ قد يتطلب حساباً أو شراءً"),
    AdultSourceSpec("FanCentro", "fancentro.com", "محتوى منشئين؛ قد يتطلب اشتراكاً"),
    AdultSourceSpec("LoyalFans", "loyalfans.com", "محتوى منشئين؛ قد يتطلب اشتراكاً"),
    AdultSourceSpec("JustForFans", "justfor.fans", "محتوى منشئين؛ قد يتطلب اشتراكاً"),
    AdultSourceSpec("Adult DVD Empire", "adultdvdempire.com", "شراء أو مشاهدة حسب العنوان"),
    AdultSourceSpec("Wicked", "wicked.com", "قد يتطلب اشتراكاً"),
    AdultSourceSpec("Digital Sin", "digitalsin.com", "قد يتطلب اشتراكاً"),
    AdultSourceSpec("Reality Kings", "realitykings.com", "قد يتطلب اشتراكاً"),
    AdultSourceSpec("Tubi", "tubitv.com", "أفلام ومسلسلات ناضجة وفق التصنيف العمري؛ التوفر حسب البلد"),
    AdultSourceSpec("Pluto TV", "pluto.tv", "قنوات وأعمال مصنفة للكبار؛ التوفر حسب البلد"),
    AdultSourceSpec("Plex", "plex.tv", "أفلام وقنوات مجانية؛ التصنيف والتوفر حسب البلد"),
    AdultSourceSpec("MUBI", "mubi.com", "سينما فنية وأعمال ذات تصنيفات عمرية"),
    AdultSourceSpec("BFI Player", "player.bfi.org.uk", "أرشيف وسينما بريطانية؛ بعض الأعمال ذات تصنيف عمري"),
    AdultSourceSpec("ARTE", "arte.tv", "سينما ووثائقيات وبرامج ناضجة"),
    AdultSourceSpec("Vimeo", "vimeo.com", "أفلام مستقلة وأعمال منشورة من أصحابها"),
    AdultSourceSpec("Dailymotion", "dailymotion.com", "مقاطع وأعمال عامة؛ يخضع المحتوى لسياسات المنصة"),
    AdultSourceSpec("Kanopy", "kanopy.com", "سينما مستقلة وكلاسيكية؛ قد يتطلب اشتراك مكتبة"),
    AdultSourceSpec("Hoopla", "hoopladigital.com", "أفلام ومكتبة رقمية؛ قد يتطلب حساب مكتبة")
)

@Composable
internal fun AdultSourceScoutPanel(query: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(true) }
    var adultConfirmed by remember { mutableStateOf(false) }
    var searchText by remember(query) { mutableStateOf(query) }
    var yearFrom by remember { mutableStateOf("1990") }
    var yearTo by remember { mutableStateOf("1999") }
    var results by remember { mutableStateOf(emptyList<AdultSearchHit>()) }
    var searching by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var pendingOpen by remember { mutableStateOf<AdultSearchHit?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF20151A))
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(13.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            "ADULT VIDEO SOURCES • 18+",
                            color = Color(0xFFE0A0A8),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.sp
                        )
                        Text(
                            "دليل مصادر الفيديو المقيّدة عمرياً",
                            color = Color(0xFFF4E9EC),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    TextButton(onClick = { expanded = !expanded }) {
                        Text(if (expanded) "إخفاء" else "إظهار", color = Color(0xFFE0A0A8))
                    }
                }

                if (expanded) {
                    if (!adultConfirmed) {
                        Text(
                            "تحتوي هذه الفئة على روابط قد تقود إلى مواد للبالغين فقط. لا تتابع إلا إذا كنت بالغاً وفق السن القانوني في بلدك. تأكيد العمر هنا إقرار ذاتي وليس خدمة تحقق رسمية، وقد تُفرض متطلبات تحقق إضافية بحسب بلدك.",
                            color = Color(0xFFD8C5CA),
                            fontSize = 11.sp,
                            lineHeight = 17.sp
                        )
                        Button(
                            onClick = { adultConfirmed = true },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFB65D70),
                                contentColor = Color.White
                            )
                        ) { Text("أؤكد أنني بلغت السن القانوني وأتابع") }
                        OutlinedButton(
                            onClick = { expanded = false },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("لا أريد عرض هذه الفئة") }
                    } else {
                        Text(
                            "ابحث عن عنوان أو اسم فيلم/مقطع ضمن فهارس الويب العامة للمصادر المعروفة. تظهر العناوين والروابط فقط؛ لا يعرض CINEMORA معاينات صريحة داخل التطبيق.",
                            color = Color(0xFFD8C5CA),
                            fontSize = 10.sp,
                            lineHeight = 15.sp
                        )
                        OutlinedTextField(
                            value = searchText,
                            onValueChange = { searchText = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("عنوان الفيلم أو كلمات البحث") },
                            placeholder = { Text("اكتب عنواناً أو كلمات مفتاحية") }
                        )
                        Text("فلتر سنة الإنتاج • افتراضياً 1990–1999",
                            color = Color(0xFFE0A0A8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = yearFrom,
                                onValueChange = { yearFrom = it.filter(Char::isDigit).take(4) },
                                modifier = Modifier.weight(1f), singleLine = true, label = { Text("من سنة") }
                            )
                            OutlinedTextField(
                                value = yearTo,
                                onValueChange = { yearTo = it.filter(Char::isDigit).take(4) },
                                modifier = Modifier.weight(1f), singleLine = true, label = { Text("إلى سنة") }
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("1980" to "1989", "1990" to "1999", "2000" to "2009").forEach { range ->
                                OutlinedButton(
                                    onClick = { yearFrom = range.first; yearTo = range.second },
                                    modifier = Modifier.weight(1f)
                                ) { Text("${range.first}–${range.second}", fontSize = 9.sp) }
                            }
                        }
                        Button(
                            onClick = {
                                val from = yearFrom.toIntOrNull()
                                val to = yearTo.toIntOrNull()
                                if (searching || searchText.trim().length < 2) return@Button
                                if (from == null || to == null || from !in 1888..2100 || to !in 1888..2100 || from > to) {
                                    status = "أدخل نطاق سنوات صحيحاً: من 1888 إلى 2100، وسنة البداية لا تتجاوز النهاية."
                                    return@Button
                                }
                                searching = true
                                status = "يجري البحث عن أعمال سنة إنتاجها بين $from و$to…"
                                scope.launch {
                                    try {
                                        results = withTimeout(35000L) {
                                            searchAdultSourcePages(searchText.trim(), from, to)
                                        }
                                        status = if (results.isEmpty()) {
                                            "لم تُعثر على نتائج عامة مفهرسة ضمن سنوات الإنتاج $from–$to. قد يمنع الموقع الفهرسة أو يتطلب الدخول."
                                        } else {
                                            val confirmed = results.count { it.productionYear != null }
                                            "عُثر على ${results.size} نتيجة؛ تم التعرف على سنة الإنتاج في $confirmed منها. النتائج التي لا تعرض سنة إنتاج تبقى بحاجة إلى تحقق يدوي."
                                        }
                                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                        throw cancelled
                                    } catch (_: Exception) {
                                        status = "تعذر الوصول إلى فهرس البحث الآن. جرّب لاحقاً أو افتح الموقع مباشرة بعد التحقق من نطاقه."
                                    } finally {
                                        searching = false
                                    }
                                }
                            },
                            enabled = !searching && searchText.trim().length >= 2,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFB65D70),
                                contentColor = Color.White
                            )
                        ) { Text(if (searching) "جارٍ البحث…" else "ابحث في مصادر الفيديو") }

                        status?.let {
                            Text(it, color = Color(0xFFE0A0A8), fontSize = 10.sp, lineHeight = 15.sp)
                        }

                        if (results.isNotEmpty()) {
                            results.forEach { hit ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF2A1C22))
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(hit.source.name, color = Color(0xFFE0A0A8), fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold)
                                        Text(hit.title, color = Color(0xFFF4E9EC), fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold)
                                        Text(
                                            hit.productionYear?.let { "سنة الإنتاج: $it" } ?: "سنة الإنتاج: غير مؤكدة — يلزم التحقق",
                                            color = Color(0xFFC9B5BB), fontSize = 9.sp
                                        )
                                        Text(
                                            hit.durationSeconds?.let { "مدة الفيديو: ${formatVideoDuration(it)}" }
                                                ?: "مدة الفيديو: غير متاحة في نتيجة الفهرسة",
                                            color = Color(0xFFC9B5BB), fontSize = 9.sp
                                        )
                                        Text(hit.source.access, color = Color(0xFFC9B5BB), fontSize = 9.sp)
                                        OutlinedButton(
                                            onClick = { pendingOpen = hit },
                                            modifier = Modifier.fillMaxWidth()
                                        ) { Text("عرض التحذير ثم الفتح في المتصفح") }
                                    }
                                }
                            }
                        }

                        Text(
                            "المصادر ضمن الدليل: ${adultSourceCatalogue.size}. المواقع التي لم يتم التحقق من نطاقها لا تدخل البحث. قد تتغير المواقع أو تتوقف، والنتيجة لا تثبت أن الفيديو متاح أو أن تشغيله يعمل.",
                            color = Color(0xFFC9B5BB),
                            fontSize = 9.sp,
                            lineHeight = 14.sp
                        )
                        TextButton(onClick = { adultConfirmed = false; results = emptyList(); status = null }) {
                            Text("إغلاق وضع 18+ وإخفاء النتائج", color = Color(0xFFE0A0A8))
                        }
                    }
                }
            }
        }
    }

    pendingOpen?.let { hit ->
        AlertDialog(
            onDismissRequest = { pendingOpen = null },
            title = { Text("تحذير محتوى عمري") },
            text = {
                Text(
                    "قد تقود هذه الصفحة إلى محتوى صريح أو يتطلب حساباً أو اشتراكاً. تابع فقط إذا كان ذلك قانونياً لك. سيتم فتح الرابط خارج CINEMORA، ولن يتم تجاوز أي قيود عمر أو دفع أو تسجيل دخول."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val chosen = pendingOpen
                    pendingOpen = null
                    if (chosen != null && isApprovedAdultSourceUrl(chosen.url)) {
                        runCatching {
                            val view = Intent(Intent.ACTION_VIEW, Uri.parse(chosen.url))
                            context.startActivity(Intent.createChooser(view, "اختر المتصفح"))
                        }.onFailure {
                            status = "تعذر فتح الرابط. تحقق من وجود متصفح مثبت."
                        }
                    } else {
                        status = "تم رفض الرابط لأنه خارج نطاقات المصادر المعتمدة."
                    }
                }) { Text("متابعة إلى المتصفح") }
            },
            dismissButton = {
                TextButton(onClick = { pendingOpen = null }) { Text("رجوع") }
            }
        )
    }
}

private suspend fun searchAdultSourcePages(
    rawQuery: String,
    productionYearFrom: Int,
    productionYearTo: Int
): List<AdultSearchHit> = coroutineScope {
    val clean = rawQuery
        .replace(Regex("""[^\u0600-\u06FF\p{L}\p{N}\s'-]"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()
        .take(90)
    if (clean.length < 2) return@coroutineScope emptyList()

    val searchable = adultSourceCatalogue.filter { !it.domain.isNullOrBlank() }
    val batches = searchable.chunked(6)
    batches.map { batch ->
        async(Dispatchers.IO) { fetchAdultSourceBatch(clean, batch, productionYearFrom, productionYearTo) }
    }.awaitAll().flatten()
        .filter { it.productionYear == null || it.productionYear in productionYearFrom..productionYearTo }
        .distinctBy { it.url }
        .sortedWith(compareBy<AdultSearchHit> { it.productionYear == null }.thenByDescending { it.productionYear ?: 0 })
        .take(50)
}

private fun fetchAdultSourceBatch(
    term: String,
    sources: List<AdultSourceSpec>,
    productionYearFrom: Int,
    productionYearTo: Int
): List<AdultSearchHit> {
    val siteQuery = sources.joinToString(" OR ") { "site:" + it.domain }
    val yearQuery = if (productionYearTo - productionYearFrom <= 30) {
        (productionYearFrom..productionYearTo).joinToString(" OR ") { "\"$it\"" }
    } else {
        "\"$productionYearFrom..$productionYearTo\""
    }
    val query = "\"" + term + "\" (" + siteQuery + ") (" + yearQuery + ")"
    val encoded = URLEncoder.encode(query, "UTF-8")
    val endpoints = listOf(
        "https://html.duckduckgo.com/html/?q=" + encoded,
        "https://lite.duckduckgo.com/lite/?q=" + encoded,
        "https://www.bing.com/search?q=" + encoded,
        "https://search.brave.com/search?q=" + encoded
    )
    fun decodeHtml(value: String): String = android.text.Html.fromHtml(
        value, android.text.Html.FROM_HTML_MODE_COMPACT
    ).toString().trim()
    fun unwrap(raw: String): String {
        val decoded = decodeHtml(raw)
        val uri = runCatching { Uri.parse(decoded) }.getOrNull() ?: return decoded
        if (uri.host.orEmpty().lowercase(Locale.ROOT).endsWith("duckduckgo.com")) {
            return uri.getQueryParameter("uddg") ?: uri.getQueryParameter("url") ?: decoded
        }
        return decoded
    }
    val queryTerms = term.lowercase(Locale.ROOT).split(Regex("[^\\p{L}\\p{N}]+"))
        .filter { it.length >= 2 }.toSet()
    for (endpoint in endpoints) {
        val attempt = runCatching {
            val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 4500
                readTimeout = 5500
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
                setRequestProperty("Accept", "text/html,application/xhtml+xml")
                setRequestProperty("Accept-Language", "en-US,en;q=0.8")
            }
            try {
                val status = connection.responseCode
                if (status !in 200..299) return@runCatching emptyList<AdultSearchHit>()
                val html = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText().take(900_000) }
                val anchors = mutableListOf<Pair<String, String>>()
                val ddg = Regex("""(?is)<a\b(?=[^>]*\bclass=["'][^"']*result__a[^"']*["'])[^>]*href=["']([^"']+)["'][^>]*>(.*?)</a>""")
                ddg.findAll(html).forEach { anchors += it.groupValues[1] to it.groupValues[2] }
                val bing = Regex("""(?is)<li\b(?=[^>]*\bclass=["'][^"']*b_algo[^"']*["'])[^>]*>.*?<h2[^>]*>\s*<a\b[^>]*href=["']([^"']+)["'][^>]*>(.*?)</a>""")
                bing.findAll(html).forEach { anchors += it.groupValues[1] to it.groupValues[2] }
                anchors.mapNotNull { (rawHref, rawTitle) ->
                    val href = unwrap(rawHref)
                    val uri = runCatching { Uri.parse(href) }.getOrNull() ?: return@mapNotNull null
                    val host = uri.host.orEmpty().lowercase(Locale.ROOT)
                    if (uri.scheme != "https" || host.isBlank()) return@mapNotNull null
                    val source = sources.firstOrNull { spec ->
                        val domain = spec.domain.orEmpty().lowercase(Locale.ROOT)
                        host == domain || host.endsWith("." + domain)
                    } ?: return@mapNotNull null
                    if (!isSpecificAdultContentUrl(href)) return@mapNotNull null
                    val title = decodeHtml(rawTitle).replace(Regex("\\s+"), " ").trim().take(180)
                    if (title.isBlank()) return@mapNotNull null
                    val overlaps = queryTerms.count { title.lowercase(Locale.ROOT).contains(it) }
                    if (queryTerms.isNotEmpty() && overlaps == 0) return@mapNotNull null
                    val yearText = title + " " + uri.path.orEmpty()
                    val productionYear = Regex("""(?<!\d)(18[89]\d|19\d{2}|20\d{2}|2100)(?!\d)""")
                        .find(yearText)?.value?.toIntOrNull()
                    if (productionYear != null && productionYear !in productionYearFrom..productionYearTo) return@mapNotNull null
                    // Search engines often expose duration in the result snippet or structured text near the link.
                    // Keep it nullable rather than guessing when the index provides no reliable duration.
                    val hrefIndex = html.indexOf(rawHref).takeIf { it >= 0 } ?: 0
                    val nearbyText = html.substring(
                        (hrefIndex - 900).coerceAtLeast(0),
                        (hrefIndex + rawHref.length + 1400).coerceAtMost(html.length)
                    )
                    val durationSeconds = parseVideoDuration(decodeHtml(nearbyText))
                    AdultSearchHit(title, uri.toString(), source, productionYear, durationSeconds)
                }.distinctBy { it.url }.toList()
            } finally { connection.disconnect() }
        }
        val results = attempt.getOrDefault(emptyList())
        if (results.isNotEmpty()) return results
    }
    return emptyList()
}


/** Parses common indexed video-duration formats; returns null when no duration is present. */
private fun parseVideoDuration(raw: String): Long? {
    val text = raw.replace(Regex("""\s+"""), " ")
    val clock = Regex("""(?<!\d)(\d{1,2}):(\d{2})(?::(\d{2}))?(?!\d)""")
        .find(text)
    if (clock != null) {
        val a = clock.groupValues[1].toLongOrNull() ?: return null
        val b = clock.groupValues[2].toLongOrNull() ?: return null
        val c = clock.groupValues[3].toLongOrNull()
        return if (c != null) a * 3600 + b * 60 + c else a * 60 + b
    }

    val hours = Regex("""(\d+)\s*(?:h|hr|hrs|hour|hours|ساعة|ساعات)""", RegexOption.IGNORE_CASE)
        .find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
    val minutes = Regex("""(\d+)\s*(?:m|min|mins|minute|minutes|دقيقة|دقائق)""", RegexOption.IGNORE_CASE)
        .find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
    val seconds = Regex("""(\d+)\s*(?:s|sec|secs|second|seconds|ثانية|ثواني)""", RegexOption.IGNORE_CASE)
        .find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
    val total = hours * 3600 + minutes * 60 + seconds
    return total.takeIf { it > 0 }
}

private fun formatVideoDuration(totalSeconds: Long): String {
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return when {
        hours > 0 && seconds > 0 -> "${hours}س ${minutes}د ${seconds}ث"
        hours > 0 -> "${hours}س ${minutes}د"
        minutes > 0 && seconds > 0 -> "${minutes}د ${seconds}ث"
        minutes > 0 -> "${minutes} دقيقة"
        else -> "${seconds} ثانية"
    }
}

private fun isSpecificAdultContentUrl(rawUrl: String): Boolean {
    val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return false
    if (uri.scheme != "https" || uri.host.isNullOrBlank()) return false
    val segments = uri.path.orEmpty().trim('/').lowercase(Locale.ROOT).split('/').filter { it.isNotBlank() }
    if (segments.isEmpty()) return false
    val generic = setOf("video", "videos", "category", "categories", "search", "tag", "tags", "channel", "channels", "user", "users", "model", "models", "pornstar", "pornstars", "latest", "popular", "new", "top", "browse", "home")
    if (segments.size == 1 && segments.first() in generic) return false
    return segments.size >= 2 || segments.first() !in generic
}
private fun isApprovedAdultSourceUrl(rawUrl: String): Boolean {
    val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return false
    if (uri.scheme != "https") return false
    val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
    if (host.isBlank()) return false
    return adultSourceCatalogue.any { spec ->
        val domain = spec.domain?.lowercase(Locale.ROOT) ?: return@any false
        host == domain || host.endsWith(".$domain")
    }
}
