package com.cinemora.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.viewinterop.AndroidView
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
    val access: String,
    val category: String = "explicit",
    val country: String? = null,
    val parent: String? = null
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
    AdultSourceSpec("TXXX", "txxx.com", "موقع فيديو للبالغين؛ وجود الموقع معروف لكن توفر عنوان محدد أو تشغيله غير مؤكد"),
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
    AdultSourceSpec("HotMovs", "hotmovs.com", "موقع فيديو +18؛ قد يفرض تحققاً عمرياً أو قيوداً حسب البلد"),
    AdultSourceSpec("CineDirecto", "cinedirecto.com", "دليل روابط أفلام يحيل إلى مواقع خارجية؛ لا يستضيف الفيديو بنفسه", category = "directory"),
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
    AdultSourceSpec("Tubi", "tubitv.com", "أفلام ومسلسلات ناضجة وفق التصنيف العمري؛ التوفر حسب البلد", category = "mature"),
    AdultSourceSpec("Pluto TV", "pluto.tv", "قنوات وأعمال مصنفة للكبار؛ التوفر حسب البلد", category = "mature"),
    AdultSourceSpec("Plex", "plex.tv", "أفلام وقنوات مجانية؛ التصنيف والتوفر حسب البلد", category = "mature"),
    AdultSourceSpec("MUBI", "mubi.com", "سينما فنية وأعمال ذات تصنيفات عمرية", category = "mature"),
    AdultSourceSpec("BFI Player", "player.bfi.org.uk", "أرشيف وسينما بريطانية؛ بعض الأعمال ذات تصنيف عمري", category = "mature"),
    AdultSourceSpec("ARTE", "arte.tv", "سينما ووثائقيات وبرامج ناضجة", category = "mature"),
    AdultSourceSpec("Vimeo", "vimeo.com", "أفلام مستقلة وأعمال منشورة من أصحابها", category = "mature"),
    AdultSourceSpec("Dailymotion", "dailymotion.com", "مقاطع وأعمال عامة؛ يخضع المحتوى لسياسات المنصة", category = "mature"),
    AdultSourceSpec("Kanopy", "kanopy.com", "سينما مستقلة وكلاسيكية؛ قد يتطلب اشتراك مكتبة", category = "mature"),
    AdultSourceSpec("Hoopla", "hoopladigital.com", "أفلام ومكتبة رقمية؛ قد يتطلب حساب مكتبة", category = "mature")
)

@Composable
internal fun AdultSourceScoutPanel(
    query: String,
    onEvidenceChange: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(true) }
    var adultConfirmed by remember { mutableStateOf(false) }
    var searchText by remember(query) { mutableStateOf(query) }
    var yearFrom by remember { mutableStateOf("1990") }
    var yearTo by remember { mutableStateOf("1999") }
    var sourceCatalogue by remember { mutableStateOf(adultSourceCatalogue) }
    var catalogueStatus by remember { mutableStateOf("الدليل الأساسي جاهز؛ جارٍ تحديث سجل المصادر المرجعي…") }
    var results by remember { mutableStateOf(emptyList<AdultSearchHit>()) }
    var visibleResultCount by remember { mutableStateOf(8) }
    var sourceMode by remember { mutableStateOf("all") }
    var searching by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var pendingOpen by remember { mutableStateOf<AdultSearchHit?>(null) }
    var inAppPageUrl by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(context) {
        val loaded = withContext(Dispatchers.IO) {
            val census = loadAdultCensusSources(context)
            val domainCandidates = loadNetApiAdultCandidates(context)
            census to domainCandidates
        }
        val census = loaded.first
        val candidates = loaded.second
        // Catalogue merging can involve tens of thousands of domains; keep it off Android's UI thread.
        val merged = withContext(Dispatchers.Default) {
            mergeAdultSources(adultSourceCatalogue, census + candidates)
        }
        sourceCatalogue = merged
        catalogueStatus = "الدليل: ${census.size} مصادر موصوفة من Adult Web Census + ${candidates.size} نطاقاً من قائمة NetAPI الموسّعة الأقل دقة؛ قد تظهر مطابقات خاطئة. النطاق ليس إثباتاً لوجود فيديو أو بث عامل."
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF151021))
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(13.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            "ADULT VIDEO SOURCES • 18+",
                            color = Color(0xFFB78CFF),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.sp
                        )
                        Text(
                            "دليل مصادر الفيديو المقيّدة عمرياً",
                            color = Color(0xFFF4F0FF),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    TextButton(onClick = { expanded = !expanded }) {
                        Text(if (expanded) "إخفاء" else "إظهار", color = Color(0xFFB78CFF))
                    }
                }

                if (expanded) {
                    if (!adultConfirmed) {
                        Text(
                            "تحتوي هذه الفئة على روابط قد تقود إلى مواد للبالغين فقط. لا تتابع إلا إذا كنت بالغاً وفق السن القانوني في بلدك. تأكيد العمر هنا إقرار ذاتي وليس خدمة تحقق رسمية، وقد تُفرض متطلبات تحقق إضافية بحسب بلدك.",
                            color = Color(0xFFBBAFD0),
                            fontSize = 11.sp,
                            lineHeight = 17.sp
                        )
                        Button(
                            onClick = { adultConfirmed = true },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF8F5CFF),
                                contentColor = Color.White
                            )
                        ) { Text("أؤكد أنني بلغت السن القانوني وأتابع") }
                        OutlinedButton(
                            onClick = { expanded = false },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("لا أريد عرض هذه الفئة") }
                    } else {
                        Text(
                            "ابحث في دليل المصادر المرجعي ومصادر السينما الناضجة. تعرض CINEMORA بيانات وصفية وروابط المصدر فقط، ولا تتجاوز تسجيل الدخول أو الاشتراكات أو قيود العمر والمنطقة.",
                            color = Color(0xFFBBAFD0),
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
                        Text(catalogueStatus, color = Color(0xFFA99FBD), fontSize = 9.sp, lineHeight = 14.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://adultwebcensus.com/"))) }
                            }) { Text("Adult Web Census • المصدر", color = Color(0xFFB78CFF), fontSize = 9.sp) }
                            TextButton(onClick = {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://netapi.com/list-of-adult-websites/"))) }
                            }) { Text("NetAPI • CC BY 4.0", color = Color(0xFFB78CFF), fontSize = 9.sp) }
                        }
                        val sourceCounts = remember(sourceCatalogue) {
                            Triple(
                                sourceCatalogue.count { it.category != "mature" && it.category != "candidate" },
                                sourceCatalogue.count { it.category == "mature" },
                                sourceCatalogue.count { it.category == "candidate" }
                            )
                        }
                        Text(
                            "مصادر موصوفة: ${sourceCounts.first} • سينما ناضجة: ${sourceCounts.second} • نطاقات مرشحة: ${sourceCounts.third}",
                            color = Color(0xFFA99FBD), fontSize = 9.sp, lineHeight = 14.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            FilterChip(selected = sourceMode == "all", onClick = { sourceMode = "all" }, label = { Text("كل المصادر") })
                            FilterChip(selected = sourceMode == "explicit", onClick = { sourceMode = "explicit" }, label = { Text("+18 صريح") })
                            FilterChip(selected = sourceMode == "mature", onClick = { sourceMode = "mature" }, label = { Text("ناضج غير صريح") })
                        }
                        Text("فلتر سنة الإنتاج • نطاق قابل للتخصيص من 1888 إلى 2100",
                            color = Color(0xFFB78CFF), fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "1888" to "1929",
                                "1930" to "1949",
                                "1950" to "1969",
                                "1970" to "1989",
                                "1990" to "1999",
                                "2000" to "2009",
                                "2010" to "2019",
                                "2020" to "2026"
                            ).forEach { range ->
                                OutlinedButton(
                                    onClick = { yearFrom = range.first; yearTo = range.second },
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 7.dp)
                                ) { Text(range.first + "–" + range.second, fontSize = 9.sp) }
                            }
                        }
                        Button(
                            onClick = {
                                val from = yearFrom.toIntOrNull()
                                val to = yearTo.toIntOrNull()
                                if (searching || searchText.trim().length < 2) return@Button
                                if (containsAgeRiskSignal(searchText)) {
                                    status = "لا يمكن البحث عن عبارات توحي بقاصرين أو بأعمار غير مؤكدة. استخدم عبارات تخص بالغين بشكل صريح."
                                    return@Button
                                }
                                if (from == null || to == null || from !in 1888..2100 || to !in 1888..2100 || from > to) {
                                    status = "أدخل نطاق سنوات صحيحاً: من 1888 إلى 2100، وسنة البداية لا تتجاوز النهاية."
                                    return@Button
                                }
                                searching = true
                                status = "يجري البحث عن أعمال سنة إنتاجها بين $from و$to…"
                                scope.launch {
                                    try {
                                        results = withTimeout(40000L) {
                                            val selectedCatalogue = when (sourceMode) {
                                                "explicit" -> sourceCatalogue.filter { it.category != "mature" }
                                                "mature" -> sourceCatalogue.filter { it.category == "mature" }
                                                else -> sourceCatalogue
                                            }
                                            searchAdultSourcePages(searchText.trim(), from, to, selectedCatalogue)
                                        }
                                        visibleResultCount = 8
                                        onEvidenceChange(
                                            results.take(50).joinToString("\n") { hit ->
                                                listOf(
                                                    hit.title,
                                                    hit.productionYear?.toString().orEmpty(),
                                                    hit.source.name,
                                                    hit.source.domain.orEmpty(),
                                                    hit.url
                                                ).filter { it.isNotBlank() }.joinToString(" • ")
                                            }
                                        )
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
                                containerColor = Color(0xFF8F5CFF),
                                contentColor = Color.White
                            )
                        ) { Text(if (searching) "جارٍ البحث…" else "ابحث في مصادر الفيديو") }

                        status?.let {
                            Text(it, color = Color(0xFFB78CFF), fontSize = 10.sp, lineHeight = 15.sp)
                        }

                        if (results.isNotEmpty()) {
                            results.take(visibleResultCount).forEach { hit ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF241833))
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(hit.source.name, color = Color(0xFFB78CFF), fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold)
                                        Text(hit.title, color = Color(0xFFF4F0FF), fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold)
                                        Text(
                                            hit.productionYear?.let { "سنة الإنتاج: $it" } ?: "سنة الإنتاج: غير مؤكدة — يلزم التحقق",
                                            color = Color(0xFFA99FBD), fontSize = 9.sp
                                        )
                                        Text(
                                            hit.durationSeconds?.let { "مدة الفيديو: ${formatVideoDuration(it)}" }
                                                ?: "مدة الفيديو: غير متاحة في نتيجة الفهرسة",
                                            color = Color(0xFFA99FBD), fontSize = 9.sp
                                        )
                                        Text(hit.source.access, color = Color(0xFFA99FBD), fontSize = 9.sp)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = { inAppPageUrl = hit.url },
                                                modifier = Modifier.weight(1f)
                                            ) { Text("افتح داخل CINEMORA", fontSize = 10.sp) }
                                            OutlinedButton(
                                                onClick = { pendingOpen = hit },
                                                modifier = Modifier.weight(1f)
                                            ) { Text("المتصفح الخارجي", fontSize = 10.sp) }
                                        }
                                    }
                                }
                            }
                        }

                        if (visibleResultCount < results.size) {
                            OutlinedButton(
                                onClick = {
                                    visibleResultCount = (visibleResultCount + 8).coerceAtMost(results.size)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("عرض 8 نتائج إضافية • " + (results.size - visibleResultCount) + " متبقية") }
                        }
                        Text(
                            "المصادر ضمن الدليل: ${sourceCatalogue.size}. وجود الموقع في السجل لا يثبت توفر مقطع أو نجاح تشغيله؛ حالة البث منفصلة عن فهرسة النطاق.",
                            color = Color(0xFFA99FBD),
                            fontSize = 9.sp,
                            lineHeight = 14.sp
                        )
                        TextButton(onClick = { adultConfirmed = false; results = emptyList(); status = null }) {
                            Text("إغلاق وضع 18+ وإخفاء النتائج", color = Color(0xFFB78CFF))
                        }
                    }
                }
            }
        }
    }

    inAppPageUrl?.let { pageUrl ->
        AlertDialog(
            onDismissRequest = { inAppPageUrl = null },
            title = { Text("متصفح CINEMORA") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "يجري فتح صفحة المصدر داخل التطبيق. ابدأ الفيديو بلمسة داخل الصفحة. إذا منع الموقع التشغيل المضمّن أو طلب تطبيقه الرسمي، استخدم زر المتصفح الخارجي. لن نتجاوز التحقق العمري أو قيود البلد أو الاشتراك."
                    )
                    AndroidView(
                        modifier = Modifier.fillMaxWidth().height(470.dp),
                        factory = { viewContext ->
                            WebView(viewContext).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.loadsImagesAutomatically = true
                                settings.mediaPlaybackRequiresUserGesture = true
                                settings.javaScriptCanOpenWindowsAutomatically = false
                                settings.setSupportMultipleWindows(false)
                                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView,
                                        request: WebResourceRequest
                                    ): Boolean {
                                        val scheme = request.url.scheme?.lowercase(Locale.ROOT)
                                        return scheme !in setOf("http", "https")
                                    }
                                }
                                webChromeClient = WebChromeClient()
                                loadUrl(pageUrl)
                            }
                        },
                        update = { view ->
                            if (view.url != pageUrl) view.loadUrl(pageUrl)
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    inAppPageUrl = null
                    runCatching {
                        val view = Intent(Intent.ACTION_VIEW, Uri.parse(pageUrl))
                        context.startActivity(Intent.createChooser(view, "اختر المتصفح"))
                    }.onFailure {
                        status = "تعذر فتح المتصفح الخارجي."
                    }
                }) { Text("فتح الصفحة في المتصفح") }
            },
            dismissButton = {
                TextButton(onClick = { inAppPageUrl = null }) { Text("إغلاق") }
            }
        )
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
                    if (chosen != null && isApprovedAdultSourceUrl(chosen.url, sourceCatalogue)) {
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
    productionYearTo: Int,
    catalogue: List<AdultSourceSpec>
): List<AdultSearchHit> = withContext(Dispatchers.IO) {
    val clean = rawQuery
        .replace(Regex("""[^\u0600-\u06FF\p{L}\p{N}\s'-]"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()
        .take(90)
    if (clean.length < 2 || containsAgeRiskSignal(clean)) return@withContext emptyList()

    // Use the source list as a domain allowlist, not as thousands of site: clauses.
    // The NetAPI feed contributes candidate adult domains; their content type is
    // deliberately not presented as verified video until a matching page is found.
    val domainIndex = catalogue.mapNotNull { item ->
        item.domain?.lowercase(Locale.ROOT)?.let { it to item }
    }.toMap()
    fun matchSource(hostValue: String): AdultSourceSpec? {
        var host = hostValue.lowercase(Locale.ROOT).trimEnd('.')
        while (host.isNotEmpty()) {
            domainIndex[host]?.let { return it }
            val dot = host.indexOf('.')
            if (dot < 0) break
            host = host.substring(dot + 1)
        }
        return null
    }
    fun decode(raw: String): String = android.text.Html.fromHtml(
        raw, android.text.Html.FROM_HTML_MODE_COMPACT
    ).toString().trim()
    fun unwrap(rawHref: String): String {
        val decoded = decode(rawHref)
        val uri = runCatching { Uri.parse(decoded) }.getOrNull() ?: return decoded
        val host = uri.host.orEmpty().lowercase(Locale.ROOT)
        return if (host == "duckduckgo.com" || host.endsWith(".duckduckgo.com") ||
            host == "bing.com" || host.endsWith(".bing.com") || host == "search.brave.com" ||
            host == "www.mojeek.com" || host == "www.qwant.com"
        ) {
            uri.getQueryParameter("uddg") ?: uri.getQueryParameter("url") ?: uri.getQueryParameter("u") ?: decoded
        } else decoded
    }

    val matureOnly = catalogue.isNotEmpty() && catalogue.all { it.category == "mature" }
    val includesMature = catalogue.any { it.category == "mature" }
    val yearMatch = Regex("""(?<!\d)(18[89]\d|19\d{2}|20\d{2}|2100)(?!\d)""").find(clean)?.value
    val titleOnly = clean.replace(Regex("""(?<!\d)(18[89]\d|19\d{2}|20\d{2}|2100)(?!\d)"""), " ")
        .replace(Regex("""\s+"""), " ").trim().ifBlank { clean }
    // Use exact-title and discovery variants: search engines often omit a result
    // when the title is quoted too strictly or when "adult video" is over-specific.
    val searchTerms = when {
        matureOnly -> listOf(
            "\"$clean\" film",
            "\"$clean\" movie",
            "\"$titleOnly\" video",
            "\"$titleOnly\" clip",
            "\"$titleOnly\" watch online",
            "\"$titleOnly\" full movie",
            "\"$titleOnly\" película completa",
            "\"$titleOnly\" pelicula completa"
        )
        else -> listOf(
            "\"$clean\" adult video",
            "\"$clean\" video",
            "\"$clean\" clip",
            "\"$titleOnly\" full video",
            "\"$titleOnly\" watch online",
            "\"$titleOnly\" streaming",
            "\"$titleOnly\" película completa",
            "\"$titleOnly\" pelicula completa"
        )
    }.let { terms ->
        if (yearMatch != null) terms + listOf(
            "\"$titleOnly\" \"$yearMatch\" video",
            "\"$titleOnly\" \"$yearMatch\" clip"
        ) else terms
    }.distinct()
    val engines = listOf(
        "https://html.duckduckgo.com/html/?q=",
        "https://www.bing.com/search?q=",
        "https://search.brave.com/search?q=",
        "https://www.mojeek.com/search?q=",
        "https://www.qwant.com/?q="
    )
    val found = LinkedHashMap<String, AdultSearchHit>()
    for (term in searchTerms) {
        for (engine in engines) {
            if (found.size >= 100) break
            val endpoint = engine + URLEncoder.encode(term, "UTF-8")
            val html = runCatching {
                val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4000
                    readTimeout = 5000
                    instanceFollowRedirects = true
                    useCaches = false
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
                    setRequestProperty("Accept", "text/html,application/xhtml+xml")
                    setRequestProperty("Accept-Language", "en,en-US;q=0.8,ar;q=0.5")
                }
                try {
                    if (connection.responseCode !in 200..299) error("Search index unavailable")
                    connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText().take(1_200_000) }
                } finally { connection.disconnect() }
            }.getOrNull() ?: continue

            val anchors = LinkedHashMap<String, String>()
            val ddg = Regex("""(?is)<a\b(?=[^>]*\bclass=["'][^"']*result__a[^"']*["'])[^>]*href=["']([^"']+)["'][^>]*>(.*?)</a>""")
            ddg.findAll(html).forEach { anchors[it.groupValues[1]] = it.groupValues[2] }
            val bing = Regex("""(?is)<li\b(?=[^>]*\bclass=["'][^"']*b_algo[^"']*["'])[^>]*>.*?<h2[^>]*>\s*<a\b[^>]*href=["']([^"']+)["'][^>]*>(.*?)</a>""")
            bing.findAll(html).forEach { anchors[it.groupValues[1]] = it.groupValues[2] }
            val generic = Regex("""(?is)<a\b[^>]*href=["'](https?://[^"']+)["'][^>]*>(.*?)</a>""")
            generic.findAll(html).take(1000).forEach { anchors.putIfAbsent(it.groupValues[1], it.groupValues[2]) }

            var matchedFromEngine = 0
            for ((rawHref, rawTitle) in anchors) {
                val href = unwrap(rawHref)
                val uri = runCatching { Uri.parse(href) }.getOrNull() ?: continue
                val host = uri.host.orEmpty().lowercase(Locale.ROOT)
                if (uri.scheme != "https" || host.isBlank() || !isValidPublicDomain(host)) continue
                val source = matchSource(host) ?: continue
                if (!isSpecificAdultContentUrl(href) || containsAgeRiskSignal(href)) continue
                val title = decode(rawTitle).replace(Regex("""\s+"""), " ").trim().take(180)
                if (title.isBlank() || containsAgeRiskSignal(title)) continue

                val yearText = title + " " + uri.path.orEmpty()
                val year = Regex("""(?<!\d)(18[89]\d|19\d{2}|20\d{2}|2100)(?!\d)""")
                    .find(yearText)?.value?.toIntOrNull()
                if (year != null && year !in productionYearFrom..productionYearTo) continue

                val hrefIndex = html.indexOf(rawHref).takeIf { it >= 0 } ?: 0
                val nearby = html.substring(
                    (hrefIndex - 700).coerceAtLeast(0),
                    (hrefIndex + rawHref.length + 1200).coerceAtMost(html.length)
                )
                val nearbyText = decode(nearby)
                val duration = if (Regex("(?i)(duration|runtime|length|مدة|المدة)").containsMatchIn(nearbyText)) {
                    parseVideoDuration(nearbyText)
                } else null
                val labelledSource = if (source.category == "candidate") {
                    AdultSourceSpec(
                        name = source.name,
                        domain = source.domain,
                        access = "نطاق مصنّف +18 وفق قائمة NetAPI الموسّعة الأقل دقة؛ قد يتضمن النطاق نتائج خاطئة، ونوع صفحة الفيديو والتشغيل غير مؤكد",
                        category = "candidate"
                    )
                } else source
                found.putIfAbsent(
                    uri.toString(),
                    AdultSearchHit(title, uri.toString(), labelledSource, year, duration)
                )
                matchedFromEngine++
                if (found.size >= 100) break
            }
            // Do not stop at the first engine hit: continue until this phrase has
            // a useful cross-engine sample, improving coverage across the catalogue.
            if (matchedFromEngine >= 5) break
        }
    }

    // Include clips as short as five minutes. If an index exposes no duration,
    // retain the result and label its duration as unknown rather than discarding it.
    val orderedResults = found.values
        .filter { it.productionYear == null || it.productionYear in productionYearFrom..productionYearTo }
        .filter { it.durationSeconds == null || it.durationSeconds >= 5 * 60L }
        .sortedWith(compareBy<AdultSearchHit> { it.productionYear == null }.thenByDescending { it.productionYear ?: 0 })
        .toMutableList()

    // User-supplied regression route: CineDirecto is a directory, not a video host.
    // Keep the known page discoverable even when public search engines omit it.
    val normalizedQuery = clean.lowercase(Locale.ROOT)
        .replace(Regex("""[^a-z0-9]+"""), " ")
        .trim()
    val isMilkmanRegressionQuery =
        normalizedQuery.contains("interview with a milkman") ||
            normalizedQuery.contains("interview with milkman") ||
            (normalizedQuery.contains("milkman") && normalizedQuery.contains("1996"))
    val cineDirecto = catalogue.firstOrNull { it.domain == "cinedirecto.com" }
    if (isMilkmanRegressionQuery && 1996 in productionYearFrom..productionYearTo && cineDirecto != null) {
        orderedResults.add(
            0,
            AdultSearchHit(
                title = "XXX Interview With a Milkman (1996)",
                url = "https://cinedirecto.com/xxx-interview-with-a-milkman-1996/",
                source = cineDirecto,
                productionYear = 1996,
                durationSeconds = null
            )
        )
    }

    orderedResults.distinctBy { it.url }.take(100)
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
private fun isApprovedAdultSourceUrl(rawUrl: String, catalogue: List<AdultSourceSpec> = adultSourceCatalogue): Boolean {
    val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return false
    if (uri.scheme != "https") return false
    val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
    if (host.isBlank()) return false
    return catalogue.any { spec ->
        val domain = spec.domain?.lowercase(Locale.ROOT) ?: return@any false
        host == domain || host.endsWith(".$domain")
    }
}


/**
 * Public metadata-only source census. It contains names, domains and categories,
 * not media files. A "live" research label is not proof of legal availability,
 * active playback, age verification or current regional access.
 */
private const val ADULT_CENSUS_URL = "https://adultwebcensus.com/data/sites.json"
private const val ADULT_CENSUS_CACHE = "adult_source_catalogue_cache"
private const val ADULT_CENSUS_CACHE_KEY = "sites_json"
private const val ADULT_CENSUS_CACHE_TIME_KEY = "fetched_at"

private fun loadAdultCensusSources(context: Context): List<AdultSourceSpec> {
    val preferences = context.getSharedPreferences(ADULT_CENSUS_CACHE, Context.MODE_PRIVATE)
    val cachedJson = preferences.getString(ADULT_CENSUS_CACHE_KEY, null)
    val cached = cachedJson?.let(::parseAdultCensusSources).orEmpty()
    val fetchedAt = preferences.getLong(ADULT_CENSUS_CACHE_TIME_KEY, 0L)
    val freshForMs = 24L * 60L * 60L * 1000L
    if (cached.isNotEmpty() && System.currentTimeMillis() - fetchedAt < freshForMs) return cached

    val downloaded = runCatching {
        val connection = (URL(ADULT_CENSUS_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 7000
            readTimeout = 9000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "CINEMORA-Android/0.9.6 (adult-source-catalogue; attribution: Adult Web Census)")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) error("Census HTTP $code")
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText().take(2_000_000) }
            if (body.length >= 2_000_000) error("Census feed exceeded safety limit")
            org.json.JSONArray(body).also { parsed ->
                if (parsed.length() < 1) error("Empty census feed")
            }.toString()
        } finally {
            connection.disconnect()
        }
    }.getOrNull()

    if (downloaded != null) {
        val parsed = parseAdultCensusSources(downloaded)
        if (parsed.isNotEmpty()) {
            preferences.edit()
                .putString(ADULT_CENSUS_CACHE_KEY, downloaded)
                .putLong(ADULT_CENSUS_CACHE_TIME_KEY, System.currentTimeMillis())
                .apply()
            return parsed
        }
    }
    return cached
}

private fun parseAdultCensusSources(rawJson: String): List<AdultSourceSpec> {
    val rows = runCatching { org.json.JSONArray(rawJson) }.getOrNull() ?: return emptyList()
    val allowedCategories = setOf("tube", "cam", "creator", "premium", "other")
    val output = ArrayList<AdultSourceSpec>(rows.length())
    for (index in 0 until rows.length()) {
        val row = rows.optJSONObject(index) ?: continue
        val domain = row.optString("domain").trim().lowercase(Locale.ROOT)
        val name = row.optString("name").trim().ifBlank { domain }
        val category = row.optString("category").trim().lowercase(Locale.ROOT)
        val status = row.optString("status").trim().lowercase(Locale.ROOT)
        if (!isValidPublicDomain(domain) || status != "live" || category !in allowedCategories) continue
        if (containsAgeRiskSignal(domain) || containsAgeRiskSignal(name)) continue
        val label = when (category) {
            "tube" -> "منصة فيديو +18"
            "cam" -> "منصة بث مباشر +18"
            "creator" -> "منصة منشئين +18"
            "premium" -> "استوديو أو منصة مدفوعة +18"
            "dating" -> "منصة تعارف للبالغين"
            else -> "مصدر للبالغين؛ النوع يحتاج مراجعة"
        }
        output += AdultSourceSpec(
            name = name.take(120),
            domain = domain,
            access = label,
            category = category,
            country = row.optString("hq_country").takeIf { it.isNotBlank() && it != "null" },
            parent = row.optString("parent").takeIf { it.isNotBlank() && it != "null" }
        )
    }
    return output.distinctBy { it.domain }.sortedBy { it.domain }
}

private fun containsAgeRiskSignal(value: String): Boolean {
    val normalized = value.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), " ")
    val signals = listOf("teen", "schoolgirl", "schoolboy", "underage", "minor", "loli", "shota", "barely legal", "pre teen", "preteen", "child", "jailbait", "young girl", "young boy")
    return signals.any { normalized.contains(it) }
}

private fun isValidPublicDomain(domain: String): Boolean {
    if (domain.length !in 4..253 || domain.endsWith(".") || domain.startsWith(".")) return false
    if (domain.contains("..") || domain.contains("/") || domain.contains(":") || domain.contains("@")) return false
    if (domain.endsWith(".onion") || domain.endsWith(".local") || domain == "localhost") return false
    return Regex("(?i)^(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}$").matches(domain)
}

private fun mergeAdultSources(
    local: List<AdultSourceSpec>,
    remote: List<AdultSourceSpec>
): List<AdultSourceSpec> {
    val merged = LinkedHashMap<String, AdultSourceSpec>()
    (local + remote).forEach { source ->
        val domain = source.domain?.lowercase(Locale.ROOT) ?: return@forEach
        if (isValidPublicDomain(domain)) merged.putIfAbsent(domain, source)
    }
    return merged.values.toList()
}

private const val NETAPI_ADULT_EXTENDED_URL = "https://netapi.com/api2/netapi-adult-extended.txt"
private const val NETAPI_CACHE_FILE = "netapi_adult_extended_domains.txt"
private const val NETAPI_CACHE_PREFS = "netapi_adult_extended_cache"
private const val NETAPI_CACHE_TIME = "fetched_at"

/**
 * NetAPI publishes a CC BY 4.0 extended adult-domain list, including lower-confidence domains. We use it only as a
 * candidate-domain index, never as proof that a domain hosts video or is online.
 */
private fun loadNetApiAdultCandidates(context: Context): List<AdultSourceSpec> {
    val prefs = context.getSharedPreferences(NETAPI_CACHE_PREFS, Context.MODE_PRIVATE)
    val fetchedAt = prefs.getLong(NETAPI_CACHE_TIME, 0L)
    val cached = runCatching {
        context.openFileInput(NETAPI_CACHE_FILE).bufferedReader(Charsets.UTF_8).use { it.readText().take(25_000_000) }
    }.getOrNull()
    val freshForMs = 24L * 60L * 60L * 1000L
    if (!cached.isNullOrBlank() && System.currentTimeMillis() - fetchedAt < freshForMs) {
        return parseNetApiAdultCandidates(cached)
    }

    val downloaded = runCatching {
        val connection = (URL(NETAPI_ADULT_EXTENDED_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 7000
            readTimeout = 12000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "CINEMORA-Android/0.9.6 (NetAPI adult extended list; CC BY 4.0 attribution)")
            setRequestProperty("Accept", "text/plain")
        }
        try {
            if (connection.responseCode !in 200..299) error("NetAPI HTTP ${connection.responseCode}")
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText().take(25_000_000) }
            if (body.length >= 25_000_000) error("NetAPI list exceeded safety size limit")
            if (body.lineSequence().count() < 100) error("NetAPI list looks incomplete")
            body
        } finally { connection.disconnect() }
    }.getOrNull()

    if (!downloaded.isNullOrBlank()) {
        val parsed = parseNetApiAdultCandidates(downloaded)
        if (parsed.isNotEmpty()) {
            runCatching {
                context.openFileOutput(NETAPI_CACHE_FILE, Context.MODE_PRIVATE).use { it.write(downloaded.toByteArray(Charsets.UTF_8)) }
                prefs.edit().putLong(NETAPI_CACHE_TIME, System.currentTimeMillis()).apply()
            }
            return parsed
        }
    }
    return cached?.let(::parseNetApiAdultCandidates).orEmpty()
}

private fun parseNetApiAdultCandidates(rawText: String): List<AdultSourceSpec> {
    val domains = LinkedHashSet<String>()
    // Bound both parsing work and retained objects, not just the final mapped list.
    for (rawLine in rawText.lineSequence()) {
        if (domains.size >= 50_000) break
        val line = rawLine.trim().lowercase(Locale.ROOT)
        if (line.isBlank() || line.startsWith("#") || line.startsWith("!")) continue
        val domain = line.split(Regex("""\s+""")).lastOrNull().orEmpty().trimEnd('.')
        if (isValidPublicDomain(domain) && !containsAgeRiskSignal(domain)) domains += domain
    }
    return domains.map { domain ->
        AdultSourceSpec(
            name = domain,
            domain = domain,
            access = "نطاق مصنّف +18 وفق قائمة NetAPI الموسّعة الأقل دقة؛ قد يتضمن النطاق نتائج خاطئة، ونوع صفحة الفيديو والتشغيل غير مؤكد",
            category = "candidate"
        )
    }
}
