package com.cinemora.app

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.SslErrorHandler
import android.net.http.SslError
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.net.URLEncoder
import java.util.Locale

internal data class CuratedFilmLibrary(
    val id: String,
    val name: String,
    val url: String,
    val rootHost: String,
    val access: String,
    val kind: String,
    val description: String,
    val is18Plus: Boolean,
    val hasFeatureFilms: Boolean = true,
    val format: String = "أفلام طويلة",
    val note: String = ""
)

internal val curatedFilmLibraries = listOf(
    CuratedFilmLibrary(
        "bfi", "BFI Player Classics", "https://www.bfiplayerclassics.com/",
        "bfiplayerclassics.com", "بعض الأفلام مجانية؛ اشتراك أو إيجار بحسب العرض", "مجاني/مدفوع حسب العرض",
        "مكتبة BFI منتقاة للأفلام الكلاسيكية والمستقلة وأعمال الدراما والكوميديا والسينما النوعية.",
        false, note = "خدمة BFI Player Classics موجهة أساساً للولايات المتحدة؛ بعض العناوين مجانية والبقية تتطلب اشتراكاً أو استئجاراً، وهذا ليس موقعاً متخصصاً بالإيروتيك."
    ),
    CuratedFilmLibrary(
        "tubi", "Tubi", "https://tubitv.com/category/erotic_thrillers",
        "tubitv.com", "مجاني مع الإعلانات", "مجاني",
        "أفلام إثارة ودراما ورومانسية كاملة، وتعرض صفحة التصنيف السنة والمدة والتصنيف.",
        false, note = "التوفر الجغرافي يختلف وقد لا تعمل الخدمة في بعض البلدان."
    ),
    CuratedFilmLibrary(
        "cultpix", "Cultpix", "https://www.cultpix.com/",
        "cultpix.com", "اشتراك شهري أو سنوي", "مدفوع",
        "سينما كلاسيكية وCult واستغلالية وأفلام نوعية قديمة، مع كتالوج مختار.",
        false, note = "تتضمن بعض الأعمال عرياً أو موضوعات ناضجة؛ راجع تصنيف كل فيلم."
    ),
    CuratedFilmLibrary(
        "filmclips", "Film&Clips", "https://www.youtube.com/@FilmandClips",
        "youtube.com", "مجاني مع الإعلانات", "مجاني",
        "قناة أفلام رسمية تنشر أفلاماً كاملة بلغات متعددة، إلى جانب المقاطع والإعلانات.",
        false, note = "اختر النتائج الموسومة Full Movie وتحقق من المدة؛ نتائج المقاطع القصيرة لا تدخل المكتبة."
    ),
    CuratedFilmLibrary(
        "redemption", "Redemption TV", "https://redemptiontv.net/",
        "redemptiontv.net", "اشتراك أو مشاهدة حسب الطلب", "مدفوع",
        "أفلام استغلالية وSexploitation وسينما Pink يابانية، إضافة إلى أفلام رعب وسينما مستقلة.",
        true, note = "يوجد في الموقع أيضاً قسم للأفلام القصيرة؛ نعاملها كأفلام طويلة فقط بعد تحقق المدة."
    ),
    CuratedFilmLibrary(
        "pinkeiga", "Pink Eiga TV", "https://www.pinkeiga.tv/",
        "pinkeiga.tv", "اشتراك، مع تنزيلات لبعض المشتريات", "مدفوع",
        "سينما Pink اليابانية: كوميديا ودراما رومانسية ورعب وأعمال إيروتيكية ذات حبكة.",
        true, note = "قد تكون بعض الأعمال أقصر من الفيلم التجاري المعتاد؛ يلزم فحص مدة كل عنوان."
    ),
    CuratedFilmLibrary(
        "lust", "Lust Cinema", "https://lustcinema.com/",
        "lustcinema.com", "اشتراك", "مدفوع",
        "سينما إيروتيكية سردية بعناوين ومخرجين وممثلين وصفحات أفلام.",
        true, note = "تشغيل الموقع داخل التطبيق يعتمد على دعم الموقع وقيوده التقنية."
    ),
    CuratedFilmLibrary(
        "pinklabel", "PinkLabel.TV", "https://pinklabel.tv/",
        "pinklabel.tv", "اشتراك أو استئجار عناوين", "مدفوع",
        "سينما مستقلة منتقاة، سردية وتجريبية وتاريخية، من الأعمال الناعمة إلى الصريحة.",
        true, note = "الكتالوج يتضمن أيضاً أفلاماً قصيرة وتجريبية؛ نحتاج فلترة المدة عند إدراج العناوين."
    ),
    CuratedFilmLibrary(
        "dorcel", "Dorcel Vision", "https://www.dorcelvision.com/en",
        "dorcelvision.com", "دفع مقابل كل فيلم", "مدفوع",
        "مكتبة VOD كبيرة للأفلام الكاملة من استوديوهات متعددة، مع بث وتنزيل بحسب العرض.",
        true, note = "يلزم حساب أو شراء؛ لا تُتجاوز قيود الاشتراك أو المنطقة."
    ),
    CuratedFilmLibrary(
        "adulttime", "Adult Time", "https://www.adulttime.com/",
        "adulttime.com", "اشتراك", "مدفوع",
        "إنتاجات أصلية وأفلام وسلاسل؛ يحتوي الكتالوج أيضاً على مشاهد وحلقات قصيرة.",
        true, note = "تُقبل الأعمال الطويلة فقط بعد التحقق من نوع المحتوى والمدة."
    ),
    CuratedFilmLibrary(
        "sssh", "Sssh.com", "https://sssh.com/",
        "sssh.com", "اشتراك", "مدفوع",
        "أفلام روائية للبالغين بإنتاج مستقل واهتمام بالحبكة والشخصيات.",
        true, note = "خدمة أعضاء للبالغين؛ قد تتطلب تحقق عمر وحساباً صالحاً."
    ),
    CuratedFilmLibrary(
        "txxx", "TXXX • مصدر تجريبي", "https://txxx.com/",
        "txxx.com", "مجاني/حسب الموقع", "قيد التحقق",
        "رابط سبق استخدامه للوصول إلى عنوان فيلم، لكن لم نتحقق من وجود مكتبة منظمة للأفلام الطويلة.",
        true, hasFeatureFilms = false,
        note = "الموقع يحتوي أيضاً على مقاطع قصيرة كثيرة؛ لا تُفهرس نتائجه تلقائياً ولا تُقبل كأفلام إلا بعد التحقق من القصة والمدة والحقوق."
    ),
    CuratedFilmLibrary(
        "passionflix", "Passionflix", "https://www.passionflix.com/",
        "passionflix.com", "اشتراك", "مدفوع",
        "أفلام ومسلسلات رومانسية مقتبسة من روايات، مع قصص وعلاقات ناضجة وإنتاجات أصلية.",
        false, format = "أفلام ومسلسلات",
        note = "ليست منصة للمحتوى الصريح؛ تصنيف كل عمل ومدى توافره يختلفان حسب البلد."
    ),
    CuratedFilmLibrary(
        "dekkoo", "Dekkoo", "https://dekkoo.com/",
        "dekkoo.com", "اشتراك", "مدفوع",
        "مكتبة LGBTQ+ من أفلام ومسلسلات ودراما ورومانسية من دول متعددة.",
        false, format = "أفلام ومسلسلات",
        note = "ليست منصة صريحة بالكامل؛ اختر العناوين الناضجة غير الصريحة فقط."
    ),
    CuratedFilmLibrary(
        "elsecinema", "Else Cinema", "https://elsecinema.com/",
        "elsecinema.com", "اشتراك", "مدفوع",
        "سينما إيروتيكية قصصية وإنتاجات أصلية من عالم Erika Lust، مع أفلام وسلاسل.",
        true, format = "أفلام وسلاسل",
        note = "موقع للبالغين فقط؛ قد يتطلب حساباً أو اشتراكاً وتأكيد العمر."
    ),
    CuratedFilmLibrary(
        "erikalust", "ERIKALUST", "https://erikalust.com/",
        "erikalust.com", "اشتراك/شراء بحسب العرض", "مدفوع",
        "استوديو ومنصة سينمائية للبالغين تركز على الأعمال القصصية والمخرجين والإنتاجات الأصلية.",
        true, format = "أفلام وسلاسل",
        note = "يضم أيضاً مشاريع قصيرة؛ لا تُعامل كل مادة على أنها فيلم طويل."
    ),
    CuratedFilmLibrary(
        "xconfessions", "XConfessions", "https://www.xconfessions.com/",
        "xconfessions.com", "اشتراك أو شراء بحسب العرض", "مدفوع",
        "مشروع أفلام إيروتيكية قصيرة مبنية على اعترافات وأفكار يرسلها الجمهور ويحولها مخرجون إلى أعمال سينمائية.",
        true, hasFeatureFilms = false, format = "أفلام قصيرة",
        note = "مخصص للأفلام القصيرة؛ يظهر في قسم المقاطع والمشاريع القصيرة لا في قائمة الأفلام الطويلة."
    ),
    CuratedFilmLibrary(
        "xillimite", "Xillimité by Dorcel", "https://www.xillimite.com/",
        "xillimite.com", "اشتراك SVOD", "مدفوع",
        "خدمة اشتراك من مجموعة Dorcel تضم مكتبة واسعة من أفلام البالغين مع تحديثات دورية.",
        true, format = "مكتبة أفلام",
        note = "حساب واشتراك مطلوبان غالباً؛ لا يتجاوز التطبيق قيود البلد أو الحساب."
    ),
    CuratedFilmLibrary(
        "fourchambers", "Four Chambers", "https://afourchamberedheart.com/",
        "afourchamberedheart.com", "عضوية شهرية", "مدفوع",
        "مشروع سينمائي مستقل للبالغين بأفلام كاملة الطول ورؤية فنية وتجريبية.",
        true, format = "أفلام كاملة",
        note = "الوصول إلى الأفلام الكاملة للأعضاء؛ تتوفر مواد تمهيدية وصفحات معلومات قبل الاشتراك."
    ),
    CuratedFilmLibrary(
        "fanza", "FANZA / DMM", "https://www.dmm.co.jp/digital/videoa/",
        "dmm.co.jp", "شراء أو اشتراك بحسب الخدمة", "مدفوع",
        "بوابة يابانية كبيرة لفيديوهات البالغين، تشمل كتالوجات استوديوهات وعناوين يابانية حسب الطلب.",
        true, format = "مكتبة فيديو يابانية",
        note = "واجهة يابانية وتأكيد عمر؛ قد تختلف طرق الدفع واللغة والتوفر حسب المنطقة."
    ),
    CuratedFilmLibrary(
        "aebn", "AEBN", "https://www.aebn.com/",
        "aebn.com", "الدفع حسب مدة المشاهدة/استئجار/تنزيل", "مدفوع",
        "شبكة VOD توزع آلاف العناوين من استوديوهات متعددة، تشمل أفلاماً كاملة ومشاهد وفئات متنوعة.",
        true, format = "أفلام ومشاهد",
        note = "تحقق من مدة العنوان قبل اعتباره فيلماً كاملاً؛ التسعير قد يكون بالدقيقة أو حسب العنوان."
    ),
    CuratedFilmLibrary(
        "nakedsword", "NakedSword", "https://www.nakedsword.com/",
        "nakedsword.com", "اشتراك أو شراء بحسب العنوان", "مدفوع",
        "علامة متخصصة بأفلام ومحتوى LGBTQ+ للبالغين، ضمن شبكة استوديوهات وتوزيع مرتبطة بـ AEBN.",
        true, format = "أفلام وحلقات",
        note = "قد يتطلب حساباً؛ لا يعني رابط العلامة أن التشغيل داخل WebView مضمون."
    ),
    CuratedFilmLibrary(
        "gagaafterdark", "GagaOOLala • AfterDark", "https://www.gagaoolala.com/en/afterdark",
        "gagaoolala.com", "اشتراك VIP لبعض العناوين", "مجاني/مدفوع حسب العرض",
        "قسم للبالغين داخل منصة LGBTQ+ يضم أفلاماً ومسلسلات وأعمالاً قصيرة ومجموعات BL وGL وQueer ذات تصنيف مرتفع.",
        true, format = "أفلام ومسلسلات وأعمال قصيرة",
        note = "القسم AfterDark هو المخصص للبالغين؛ المكتبة العامة للمنصة ليست كلها صريحة."
    ),
    CuratedFilmLibrary(
        "vixenplus", "Vixen Plus", "https://www.vixenplus.com/",
        "vixenplus.com", "اشتراك متعدد العلامات", "مدفوع",
        "بوابة موحدة لمكتبات علامات Vixen وBlacked وTushy وDeeper وغيرها، مع مشاهد وإصدارات يومية ومحتوى إضافي.",
        true, hasFeatureFilms = false, format = "مكتبات ومشاهد وسلاسل",
        note = "مصدره الأساسي مشاهد وسلاسل قصيرة وليس مكتبة أفلام روائية طويلة."
    ),
    CuratedFilmLibrary(
        "hardwerk", "HardWerk Studio", "https://hardwerk.studio/",
        "hardwerk.studio", "اشتراك/شراء بحسب العرض", "مدفوع",
        "استوديو سينمائي ألماني للبالغين يقدم إنتاجات ذات سيناريوهات وتصميم بصري ومحتوى إضافي.",
        true, format = "أفلام وإنتاجات استوديو",
        note = "راجع شروط العضوية والتوفر؛ تشغيل المشغل المدمج يتوقف على الموقع."
    ),
    CuratedFilmLibrary(
        "kink", "Kink.com", "https://www.kink.com/",
        "kink.com", "عضوية مدفوعة", "مدفوع",
        "مكتبة واستوديو للبالغين يركز على إنتاجاته الخاصة ومجالات Kink المتخصصة.",
        true, format = "مكتبة استوديو",
        note = "محتوى متخصص للبالغين؛ قد توجد أقسام كثيرة وأنواع مختلفة داخل الموقع."
    ),
    CuratedFilmLibrary(
        "lustery", "Lustery", "https://lustery.com/",
        "lustery.com", "اشتراك", "مدفوع",
        "منصة فيديوهات للبالغين يشارك فيها أزواج حقيقيون محتوى من إنتاجهم.",
        true, hasFeatureFilms = false, format = "مقاطع ومحتوى منشئين",
        note = "ليست مكتبة سينما روائية طويلة؛ أدرجت هنا كمنصة إضافية منفصلة عن الأفلام."
    ),
    CuratedFilmLibrary(
        "makelovenotporn", "MakeLoveNotPorn", "https://makelovenotporn.tv/",
        "makelovenotporn.tv", "عضوية/اشتراك", "مدفوع",
        "منصة فيديو اجتماعية منتقاة لمحتوى حميمي واقعي ينشئه المستخدمون البالغون، مع تركيز على التمييز بين الواقع والتمثيل.",
        true, hasFeatureFilms = false, format = "محتوى منشئين",
        note = "ليست خدمة أفلام روائية؛ المحتوى من منشئين ويخضع لقواعد المنصة والاشتراك."
    ),
    CuratedFilmLibrary(
        "beautifulagony", "Beautiful Agony", "https://beautifulagony.com/",
        "beautifulagony.com", "اشتراك", "مدفوع",
        "مشروع فيديو فني للبالغين يصور التعبير على الوجه بأسلوب تجريبي، من دون أن يكون كتالوج أفلام قصصية.",
        true, hasFeatureFilms = false, format = "فيديو فني قصير",
        note = "مصدر فني قصير ومختلف عن الأفلام الطويلة؛ الموقع يعرض تحذيراً وتأكيد عمر."
    ),
    CuratedFilmLibrary(
        "sexschool", "Sex School Hub", "https://www.sexschoolhub.com/explore/",
        "sexschoolhub.com", "اشتراك شهري/سنوي وبعض المحتوى حسب العرض", "مدفوع",
        "مكتبة أفلام تعليم جنسي للبالغين تتناول التواصل والموافقة والصحة الجنسية والموضوعات العملية، مع حلقات غير صريحة وأخرى صريحة تعليمية.",
        true, hasFeatureFilms = false, format = "تعليم مصور للبالغين",
        note = "محتوى تعليمي وليس مكتبة ترفيهية للأفلام؛ بعض الحلقات صريحة ومقيدة بالعمر."
    ),
    CuratedFilmLibrary(
        "crashpad", "CrashPadSeries", "https://crashpadseries.com/",
        "crashpadseries.com", "عضوية", "مدفوع",
        "سلاسل وأعمال Queer للبالغين من إنتاج مستقل، مع حلقات ومشاريع متتابعة.",
        true, hasFeatureFilms = false, format = "سلاسل وحلقات",
        note = "مكتبة حلقات وليست فهرس أفلام طويلة؛ تتطلب تأكيد العمر."
    ),
    CuratedFilmLibrary(
        "queerporn", "QueerPorn.tv", "https://queerporn.tv/",
        "queerporn.tv", "حسب شروط الموقع", "مدفوع",
        "بوابة متخصصة بمحتوى Queer للبالغين؛ تفاصيل الكتالوج قد لا تظهر دون دخول الموقع.",
        true, hasFeatureFilms = false, format = "مكتبة متخصصة قيد التحقق",
        note = "لم تُعتمد كفهرس أفلام طويلة؛ افحص صفحات الموقع وتوفره قبل الاشتراك."
    ),
    CuratedFilmLibrary(
        "dorceltv", "Dorcel TV / Dorcel XXX", "https://www.dorcel.com/group/en/tv-channels/",
        "dorcel.com", "قنوات تلفزيونية عبر مزودي الخدمة", "حسب المشغل والبلد",
        "صفحة القنوات الرسمية لمجموعة Dorcel، ومنها Dorcel TV وDorcel XXX؛ هذا مصدر قنوات وليس مكتبة أفلام عند الطلب.",
        true, hasFeatureFilms = false, format = "قنوات تلفزيونية",
        note = "التوافر يتوقف على البلد ومزود التلفزيون؛ لا يوفر هذا الرابط بثاً حراً أو رابط IPTV مباشراً."
    ),
    CuratedFilmLibrary(
        "onlyfans", "OnlyFans", "https://onlyfans.com/",
        "onlyfans.com", "اشتراك لكل منشئ/محتوى مدفوع", "مدفوع",
        "منصة اشتراكات للمبدعين تتيح منشورات وصوراً وفيديوهات وبثاً مباشراً؛ طبيعة المحتوى تختلف من منشئ إلى آخر.",
        true, hasFeatureFilms = false, format = "منصة منشئين",
        note = "ليست مكتبة أفلام منظمة ولا يضمن التطبيق طبيعة أي حساب؛ يتطلب حساباً وموافقة وشروط المنصة."
    ),

    CuratedFilmLibrary(
        "mubi", "MUBI", "https://mubi.com/",
        "mubi.com", "اشتراك؛ يختلف حسب البلد", "مدفوع",
        "منصة سينما دولية منتقاة تعرض أفلاماً مستقلة وكلاسيكية وحديثة، ولديها تصنيف Erotica ضمن أنواع الأفلام.",
        false, format = "سينما دولية وأفلام روائية",
        note = "تذكر MUBI أن الخدمة متاحة في أكثر من 195 منطقة، لكن قائمة الأفلام وحقوق العرض تختلف من بلد لآخر؛ تصنيف كل فيلم مستقل."
    ),
    CuratedFilmLibrary(
        "netflix", "Netflix", "https://www.netflix.com/browse/genre/35800",
        "netflix.com", "اشتراك؛ خطط وأسعار محلية", "مدفوع",
        "كتالوج دولي يضم أفلاماً رومانسية ودرامية وناضجة وإثارة، مع صفحة مخصصة للأفلام الرومانسية الجريئة.",
        false, format = "أفلام ومسلسلات طويلة",
        note = "ليس مصدراً للمحتوى الصريح؛ تتغير العناوين والتصنيفات حسب البلد والوقت."
    ),
    CuratedFilmLibrary(
        "filmdoo", "FilmDoo", "https://www.filmdoo.com/watch-now/",
        "filmdoo.com", "اكتشاف مجاني واستئجار بعض الأفلام", "مجاني/مدفوع حسب العرض",
        "سينما مستقلة ودولية من أكثر من 125 دولة، مع تصنيفات الدراما والرومانسية والجريمة والإثارة وLGBTQ والأفلام القصيرة.",
        false, format = "أفلام طويلة وأفلام قصيرة",
        note = "افصل بين Full Length Movies وShorts وTrailers؛ لا يعني وجود الفيلم في الدليل أنه مجاني."
    ),
    CuratedFilmLibrary(
        "lesflicks", "Lesflicks", "https://www.lesflicks.com/pages/welcome",
        "lesflicks.com", "اشتراك أو استئجار عنوان", "مدفوع",
        "منصة عالمية للأفلام المستقلة التي تتمحور حول شخصيات وقصص النساء المثليات وثنائيات الميول، وتشمل أفلاماً طويلة ووثائقيات وقصيراً ومسلسلات.",
        false, format = "أفلام طويلة وقصيرة ومسلسلات",
        note = "تذكر المنصة أن المشاهدة متاحة عالمياً، لكن بعض حقوق الأفلام تختلف بحسب البلد."
    ),
    CuratedFilmLibrary(
        "peccadillo", "Peccadillo Player", "https://player.peccadillo.film/page/watch-worldwide/",
        "peccadillo.film", "استئجار عناوين حسب الفيلم", "مدفوع",
        "مكتبة سينما LGBTQ مستقلة من دول متعددة، تشمل أفلاماً روائية طويلة ومجموعات أفلام قصيرة ووثائقيات.",
        false, format = "أفلام طويلة ومجموعات قصيرة",
        note = "صفحة المشاهدة العالمية تعرض أسعار الإيجار ومدد الأعمال؛ بعض المجموعات حلقات قصيرة وليست أفلاماً طويلة."
    ),
    CuratedFilmLibrary(
        "outtv", "OUTtv", "https://outtvglobal.com/",
        "outtvglobal.com", "اشتراك أو إضافة عبر مزود خدمة", "مدفوع",
        "خدمة تلفزيونية ومنصة بث لأفلام ومسلسلات ووثائقيات LGBTQ وإنتاجات أصلية.",
        false, format = "أفلام ومسلسلات ووثائقيات",
        note = "الخدمة متاحة في بلدان محددة، ومحتواها ليس صريحاً بالكامل؛ تحقق من التوفر المحلي."
    ),
    CuratedFilmLibrary(
        "heretv", "Here TV", "https://watch.here.tv/about/",
        "here.tv", "اشتراك أو قناة عبر منصة وسيطة", "مدفوع",
        "شبكة ومنصة تعرض أفلاماً ووثائقيات ومسلسلات أصلية تتناول قصص مجتمع LGBTQ، مع مكتبة أفلام روائية.",
        false, format = "أفلام ومسلسلات ووثائقيات",
        note = "تذكر الخدمة أنها تقدم محتواها عالمياً؛ طرق الاشتراك والمنصات المتاحة قد تختلف حسب البلد."
    ),
    CuratedFilmLibrary(
        "revry", "Revry", "https://www.revry.tv/",
        "revry.tv", "مجاني مع إعلانات؛ خيارات إضافية", "مجاني/مدفوع حسب العرض",
        "شبكة ترفيه LGBTQ عالمية تشمل أفلاماً ومسلسلات ومحتوى أصلياً وقنوات بث مباشر.",
        false, format = "أفلام ومسلسلات وقنوات",
        note = "الخدمة تجمع البث المباشر والفيديو حسب الطلب؛ ليس كل ما يظهر في الشبكة فيلماً روائياً."
    ),
    CuratedFilmLibrary(
        "vivamax", "Vivamax / VMX", "https://www.vivamax.net/",
        "vivamax.net", "اشتراك؛ تختلف الخطة حسب البلد", "مدفوع",
        "منصة فلبينية للأفلام والمسلسلات المحلية والعالمية، وتضم دراما ورومانسية وأعمالاً موسومة 18+ ضمن كتالوج أوسع.",
        false, format = "أفلام ومسلسلات",
        note = "ليست كل مكتبتها للبالغين؛ بعض العناوين مصنفة 18+ وتحتاج PIN. تذكر الخدمة التوفر في أكثر من 80 دولة."
    ),
    CuratedFilmLibrary(
        "duga", "DUGA", "https://duga.jp/",
        "duga.jp", "شراء كل عنوان على حدة (PPV)", "مدفوع",
        "بوابة يابانية للفيديو حسب الطلب للبالغين، تضم أعمالاً من شركات إنتاج كبرى ومستقلة ومحتوى متخصصاً.",
        true, format = "مكتبة فيديو حسب الطلب",
        note = "موقع ياباني مع تحقق عمر؛ تختلف مدة ونوع كل عنوان، لذلك يجب التأكد من مدة العمل قبل اعتباره فيلماً طويلاً."
    ),

    CuratedFilmLibrary(
        "gagaoolala", "GagaOOLala", "https://www.gagaoolala.com/en/",
        "gagaoolala.com", "مجاني لبعض المواد واشتراك GaLa+ للمحتوى المميز", "مجاني/مدفوع حسب العرض",
        "منصة آسيوية عالمية مرخصة لأفلام ومسلسلات LGBTQ وBL وGL، وتشمل الدراما والرومانسية والغموض والرعب والأفلام الطويلة والقصيرة.",
        false, format = "أفلام ومسلسلات وأعمال قصيرة",
        note = "قسم AfterDark للبالغين منفصل ويظل مخفياً خلف تأكيد العمر؛ المكتبة الرئيسية ليست كلها صريحة، والتوفر يختلف بحسب البلد."
    ),
    CuratedFilmLibrary(
        "globoplay", "Globoplay", "https://globoplay.globo.com/catalogo/",
        "globoplay.globo.com", "اشتراك وخطط محلية", "مدفوع",
        "منصة برازيلية تضم أفلاماً ومسلسلات وأعمالاً أصلية وتيلينوفيلا، بما فيها دراما رومانسية وأعمال محددة بتصنيف 18+.",
        false, format = "أفلام ومسلسلات وتيلينوفيلا",
        note = "الخدمة مرتبطة أساساً بالسوق البرازيلي وتختلف الإتاحة حسب حقوق العرض؛ بعض العناوين فقط ذات تصنيف 18+."
    ),

    CuratedFilmLibrary(
        "unext", "U-NEXT", "https://video.unext.jp/browse/genre/MNU0013136/MNU0013197",
        "unext.jp", "اشتراك ونظام نقاط لاستئجار عناوين", "مدفوع",
        "منصة يابانية عامة للأفلام والمسلسلات، مع قسم رسمي للأفلام ذات التصنيف R يضم دراما رومانسية إيروتيكية ورعباً وإثارة وأعمالاً ناضجة.",
        false, format = "أفلام ومسلسلات طويلة",
        note = "الخدمة وواجهة الموقع يابانيتان؛ تصنيف R يخص عناوين محددة ولا يعني أن كامل المنصة صريحة، كما تختلف الإتاحة حسب حقوق العرض."
    )
)

internal val curatedFilmCategoryOptions = listOf(
    "الكل",
    "رومانسي ودرامي",
    "رومانسي ناضج غير صريح",
    "إيروتيكي قصصي",
    "رعب إيروتيكي",
    "إثارة وجريمة ناضجة",
    "صريح +18",
    "أفلام قصيرة ومقاطع للبالغين"
)

internal fun filmCategoriesFor(provider: CuratedFilmLibrary): Set<String> {
    val categories = linkedSetOf<String>()
    when (provider.id) {
        "passionflix", "dekkoo", "gagaafterdark", "gagaoolala", "lesflicks",
        "peccadillo", "outtv", "heretv", "revry", "vivamax", "filmdoo",
        "netflix", "tubi", "mubi", "globoplay", "unext" -> categories += "رومانسي ودرامي"
    }
    when (provider.id) {
        "passionflix", "netflix", "tubi", "bfi", "mubi", "filmdoo",
        "dekkoo", "lesflicks", "peccadillo", "here", "heretv", "outtv", "globoplay", "unext"
        -> categories += "رومانسي ناضج غير صريح"
    }
    when (provider.id) {
        "lust", "pinklabel", "dorcel", "adulttime", "sssh", "elsecinema",
        "erikalust", "pinkeiga", "xillimite", "fourchambers", "fanza",
        "aebn", "nakedsword", "hardwerk", "redemption", "gagaafterdark",
        "vivamax", "duga", "unext"
        -> categories += "إيروتيكي قصصي"
    }
    when (provider.id) {
        "pinkeiga", "redemption", "cultpix", "unext" -> categories += "رعب إيروتيكي"
    }
    when (provider.id) {
        "bfi", "tubi", "mubi", "netflix", "filmdoo", "cultpix", "redemption", "unext"
        -> categories += "إثارة وجريمة ناضجة"
    }
    if (provider.is18Plus && provider.hasFeatureFilms) categories += "صريح +18"
    if (provider.is18Plus && !provider.hasFeatureFilms) {
        categories += "أفلام قصيرة ومقاطع للبالغين"
    }
    return categories
}

private val libraryInk = Color(0xFF090610)
private val libraryPanel = Color(0xFF151021)
private val libraryGold = Color(0xFFC49AFF)
private val libraryIvory = Color(0xFFF0EAF8)
private val libraryMuted = Color(0xFFA99FBD)

@Composable
internal fun CuratedFilmLibrariesScreen() {
    val context = LocalContext.current
    var providerSearch by rememberSaveable { mutableStateOf("") }
    var movieSearch by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf("غير صريح") }
    var selectedFilmCategory by rememberSaveable { mutableStateOf("الكل") }
    var pendingAdultCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var show18Plus by rememberSaveable { mutableStateOf(false) }
    var showAgeDialog by remember { mutableStateOf(false) }
    var browserUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var browserTitle by rememberSaveable { mutableStateOf("") }
    var browserHost by rememberSaveable { mutableStateOf("") }

    if (browserUrl != null) {
        CuratedLibraryBrowser(
            url = browserUrl.orEmpty(),
            title = browserTitle,
            rootHost = browserHost,
            onBack = { browserUrl = null }
        )
        return
    }

    val visibleLibraries = curatedFilmLibraries.filter { provider ->
        (show18Plus || !provider.is18Plus) &&
            (selectedFilmCategory == "الكل" || selectedFilmCategory in filmCategoriesFor(provider)) &&
            when (selectedFilter) {
                "غير صريح" -> !provider.is18Plus
                "مواقع +18" -> provider.is18Plus
                "أفلام طويلة" -> provider.hasFeatureFilms
                "مقاطع/منصات" -> !provider.hasFeatureFilms
                "مجاني" -> provider.kind == "مجاني" || provider.kind == "مجاني/مدفوع حسب العرض"
                "مدفوع" -> provider.kind == "مدفوع" || provider.access.contains("اشتراك") ||
                    provider.access.contains("استئجار") || provider.access.contains("دفع") ||
                    provider.access.contains("عضوية")
                else -> true
            } &&
            (providerSearch.isBlank() ||
                provider.name.contains(providerSearch.trim(), true) ||
                provider.description.contains(providerSearch.trim(), true) ||
                provider.format.contains(providerSearch.trim(), true) ||
                provider.note.contains(providerSearch.trim(), true))
    }

    fun openPage(url: String, title: String, rootHost: String) {
        val safe = runCatching { Uri.parse(url) }.getOrNull() ?: return
        if (safe.scheme != "https" || safe.host.isNullOrBlank()) return
        browserUrl = url
        browserTitle = title
        browserHost = rootHost
    }

    Column(
        modifier = Modifier.fillMaxWidth().background(libraryInk).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("مكتبات الأفلام", color = libraryIvory, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
        Text(
            "دليل عالمي لمكتبات السينما الناضجة ومواقع البالغين. اختر نوع المكتبة، اقرأ وصفها، ثم افتحها داخل CINEMORA أو في المتصفح الخارجي.",
            color = libraryMuted, fontSize = 12.sp, lineHeight = 18.sp
        )

        OutlinedTextField(
            value = providerSearch,
            onValueChange = { providerSearch = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("ابحث عن موقع أو نوع مكتبة") },
            placeholder = { Text("مثلاً: BFI أو أفلام يابانية") }
        )

        OutlinedTextField(
            value = movieSearch,
            onValueChange = { movieSearch = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("اسم الفيلم للبحث عن معلوماته") },
            placeholder = { Text("اكتب عنوان الفيلم") }
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = {
                    val term = movieSearch.trim()
                    if (term.isNotBlank()) {
                        openPage(
                            "https://www.themoviedb.org/search?query=" + URLEncoder.encode(term, "UTF-8"),
                            "بيانات الفيلم • TMDB",
                            "themoviedb.org"
                        )
                    }
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = libraryGold, contentColor = libraryInk)
            ) { Text("بحث TMDB") }
            OutlinedButton(
                onClick = {
                    val term = movieSearch.trim()
                    if (term.isNotBlank()) {
                        openPage(
                            "https://www.imdb.com/find/?q=" + URLEncoder.encode(term, "UTF-8"),
                            "بحث IMDb",
                            "imdb.com"
                        )
                    }
                },
                modifier = Modifier.weight(1f)
            ) { Text("بحث IMDb") }
        }
        Text(
            "ملاحظة: البحث يفتح صفحات قواعد البيانات الرسمية داخل التطبيق. استيراد البيانات آلياً إلى قاعدة CINEMORA يحتاج ربط API رسمي ومفتاحاً معتمداً؛ لا يتم استخراج صفحات المواقع أو تجاوز قيودها.",
            color = libraryMuted, fontSize = 10.sp, lineHeight = 15.sp
        )

        Text("تصنيف الأفلام", color = libraryIvory, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            curatedFilmCategoryOptions.forEach { category ->
                FilterChip(
                    selected = selectedFilmCategory == category,
                    onClick = {
                        if ((category == "صريح +18" || category == "أفلام قصيرة ومقاطع للبالغين") && !show18Plus) {
                            pendingAdultCategory = category
                            showAgeDialog = true
                        } else {
                            selectedFilmCategory = category
                        }
                    },
                    label = { Text(category, maxLines = 1) }
                )
            }
        }

        Text(
            "وسوم الأنواع تصف ما قد يوجد في مكتبة الموقع، ولا تعني أن كل فيلم فيه يحمل التصنيف نفسه.",
            color = libraryMuted, fontSize = 10.sp, lineHeight = 15.sp
        )
        Text("تصفية المواقع", color = libraryIvory, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            listOf("غير صريح", "مواقع +18", "أفلام طويلة", "مقاطع/منصات", "مجاني", "مدفوع", "الكل").forEach { filter ->
                FilterChip(
                    selected = selectedFilter == filter,
                    onClick = {
                        if (filter == "مواقع +18" && !show18Plus) {
                            pendingAdultCategory = null
                            showAgeDialog = true
                        } else {
                            selectedFilter = filter
                        }
                    },
                    label = { Text(filter, maxLines = 1) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("المكتبات المتاحة: ${visibleLibraries.size}", color = libraryGold, fontWeight = FontWeight.Bold)
            TextButton(onClick = {
                if (!show18Plus) {
                    pendingAdultCategory = null
                    showAgeDialog = true
                } else {
                    show18Plus = false
                    selectedFilter = "غير صريح"
                    if (selectedFilmCategory == "صريح +18" || selectedFilmCategory == "أفلام قصيرة ومقاطع للبالغين") {
                        selectedFilmCategory = "الكل"
                    }
                }
            }) {
                Text(if (show18Plus) "إخفاء +18" else "إظهار مكتبات +18 🔒", color = libraryGold)
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            visibleLibraries.forEach { provider ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = libraryPanel)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                provider.name,
                                modifier = Modifier.weight(1f),
                                color = libraryIvory,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                if (provider.is18Plus) "صريح +18" else "ناضج غير صريح",
                                color = if (provider.is18Plus) Color(0xFFFFB0B0) else libraryGold,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(provider.description, color = libraryMuted, fontSize = 12.sp, lineHeight = 18.sp)
                        val categoryLabels = filmCategoriesFor(provider).filter { it != "الكل" }
                        if (categoryLabels.isNotEmpty()) {
                            Text(
                                "أنواع قد تجدها في المكتبة: " + categoryLabels.joinToString(" • "),
                                color = libraryGold, fontSize = 10.sp, lineHeight = 15.sp
                            )
                        }
                        if (!provider.hasFeatureFilms) {
                            Text(
                                "نوع المحتوى ليس فيلماً طويلاً؛ اعرضه ضمن فئته فقط",
                                color = Color(0xFFFFC078), fontSize = 10.sp, fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            "نوع المكتبة: " + provider.format,
                            color = libraryGold, fontSize = 10.sp
                        )
                        Text(
                            "الوصول: ${provider.access}  •  ${provider.kind}",
                            color = libraryGold, fontSize = 10.sp
                        )
                        if (provider.note.isNotBlank()) {
                            Text(provider.note, color = libraryMuted, fontSize = 10.sp, lineHeight = 15.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { openPage(provider.url, provider.name, provider.rootHost) },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = libraryGold, contentColor = libraryInk)
                            ) { Text("تصفح المكتبة", maxLines = 1) }
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(provider.url)))
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("فتح خارجياً", maxLines = 1) }
                        }
                    }
                }
            }
        }

        Text(
            "روابط هذا الدليل تفتح المواقع الرسمية فقط. قد تتطلب المواقع اشتراكاً أو تحقق عمر، وقد تفرض DRM أو قيوداً إقليمية. لا يتجاوز CINEMORA الحجب أو أنظمة الحماية. لا تُعرض المنصات القصيرة أو حسابات المنشئين باعتبارها أفلاماً طويلة.",
            color = libraryMuted, fontSize = 10.sp, lineHeight = 15.sp
        )
    }

    if (showAgeDialog) {
        AlertDialog(
            onDismissRequest = {
                pendingAdultCategory = null
                showAgeDialog = false
            },
            title = { Text("مكتبات للبالغين فقط") },
            text = {
                Text(
                    "تتضمن هذه المكتبات مواد صريحة مخصصة للبالغين. تابع فقط إذا كان عمرك 18 عاماً أو أكثر وكان الوصول إلى هذا المحتوى قانونياً في بلدك. قد تطلب المواقع تحققاً إضافياً؛ لن يتجاوز التطبيق تلك القيود."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    show18Plus = true
                    selectedFilter = "مواقع +18"
                    pendingAdultCategory?.let { selectedFilmCategory = it }
                    pendingAdultCategory = null
                    showAgeDialog = false
                }) { Text("أؤكد أنني بالغ") }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingAdultCategory = null
                    showAgeDialog = false
                }) { Text("إلغاء") }
            }
        )
    }
}


@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun CuratedLibraryBrowser(
    url: String,
    title: String,
    rootHost: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var webView by remember { mutableStateOf<WebView?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var pageMessage by remember { mutableStateOf("يتم فتح صفحة المصدر…") }

    BackHandler {
        val current = webView
        if (current?.canGoBack() == true) current.goBack() else onBack()
    }

    Column(modifier = Modifier.fillMaxWidth().background(libraryInk)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text("رجوع", color = libraryGold) }
            Spacer(Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = libraryIvory, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(rootHost, color = libraryMuted, fontSize = 10.sp, maxLines = 1)
            }
            TextButton(onClick = {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            }) { Text("المتصفح", color = libraryGold) }
        }
        if (progress in 1..99) {
            LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
        }
        Text(pageMessage, color = libraryMuted, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
        AndroidView(
            modifier = Modifier.fillMaxWidth().height(620.dp),
            factory = { viewContext ->
                WebView(viewContext).apply {
                    webView = this
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    settings.javaScriptCanOpenWindowsAutomatically = false
                    settings.setSupportMultipleWindows(false)
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            progress = newProgress
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                            pageMessage = "المشاهدة داخل التطبيق تعتمد على دعم الموقع ومشغّله وحقوق الوصول."
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest
                        ): Boolean {
                            val target = request.url
                            // Allow secure embedded player frames/CDNs used by the provider's own page.
                            // Top-level navigation remains pinned to the provider and approved metadata sites.
                            if (!request.isForMainFrame) {
                                return target.scheme.equals("https", true)
                            }
                            if (target.scheme.equals("https", true)) {
                                val host = target.host.orEmpty().lowercase(Locale.ROOT)
                                val root = rootHost.lowercase(Locale.ROOT)
                                val isAllowed = host == root || host.endsWith(".$root") ||
                                    host == "themoviedb.org" || host.endsWith(".themoviedb.org") ||
                                    host == "imdb.com" || host.endsWith(".imdb.com") ||
                                    host == "youtube.com" || host.endsWith(".youtube.com") ||
                                    host == "youtu.be"
                                if (isAllowed) return false
                                if (request.hasGesture()) {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, target))
                                    }
                                }
                            }
                            return true
                        }

                        override fun onReceivedSslError(
                            view: WebView?,
                            handler: SslErrorHandler?,
                            error: SslError?
                        ) {
                            handler?.cancel()
                            pageMessage = "تم إيقاف الاتصال لأن شهادة الموقع غير موثوقة."
                        }
                    }
                    tag = url
                    loadUrl(url)
                }
            },
            update = { view ->
                if (view.tag != url) {
                    view.tag = url
                    view.loadUrl(url)
                }
            },
            onRelease = { released ->
                released.stopLoading()
                released.webChromeClient = null
                released.webViewClient = WebViewClient()
                released.destroy()
                if (webView === released) webView = null
            }
        )
    }
}
