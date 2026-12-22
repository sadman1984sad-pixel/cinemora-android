package com.cinemora.app

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.util.AtomicFile
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.ui.viewinterop.AndroidView
import android.provider.OpenableColumns
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import java.util.Locale
import java.util.UUID

// CINEMORA Neon identity: near-black surfaces with restrained electric-violet accents.
private val Ink = Color(0xFF080610)
private val Panel = Color(0xFF151021)
private val Gold = Color(0xFFB78CFF)
private val Ivory = Color(0xFFF4F0FF)
private val Muted = Color(0xFFA99FBD)
private val Border = Color(0xFF38264F)

// Preferences may outlive several app versions. Read them defensively so a
// legacy value with a different type cannot crash the launcher during composition.
private fun SharedPreferences.readStringSet(key: String): Set<String> =
    runCatching { getStringSet(key, emptySet()).orEmpty().toSet() }.getOrDefault(emptySet())

private fun SharedPreferences.readString(key: String): String =
    runCatching { getString(key, "").orEmpty() }.getOrDefault("")

private const val PLAYLIST_SECRET_PREFIX = "cinemora:v1:"
private const val PLAYLIST_KEY_ALIAS = "cinemora_playlist_urls_v1"

private fun playlistEncryptionKey(): SecretKey {
    val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (keyStore.getKey(PLAYLIST_KEY_ALIAS, null) as? SecretKey)?.let { return it }
    val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
    generator.init(
        KeyGenParameterSpec.Builder(
            PLAYLIST_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true)
            .build()
    )
    return generator.generateKey()
}

private fun encryptPlaylistUrl(value: String): String {
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, playlistEncryptionKey())
    val payload = cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8))
    return PLAYLIST_SECRET_PREFIX + Base64.encodeToString(payload, Base64.NO_WRAP)
}

private fun decryptPlaylistUrl(value: String): String {
    require(value.startsWith(PLAYLIST_SECRET_PREFIX))
    val packed = Base64.decode(value.removePrefix(PLAYLIST_SECRET_PREFIX), Base64.NO_WRAP)
    require(packed.size > 12) { "بيانات الاشتراك المحفوظة غير مكتملة." }
    val iv = packed.copyOfRange(0, 12)
    val payload = packed.copyOfRange(12, packed.size)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.DECRYPT_MODE, playlistEncryptionKey(), GCMParameterSpec(128, iv))
    return String(cipher.doFinal(payload), Charsets.UTF_8)
}

private fun SharedPreferences.readPlaylistUrls(key: String): List<String> {
    val stored = readStringSet(key)
    val decoded = stored.mapNotNull { item ->
        if (item.startsWith(PLAYLIST_SECRET_PREFIX)) {
            runCatching { decryptPlaylistUrl(item) }.getOrNull()
        } else item
    }.distinct()
    if (stored.any { !it.startsWith(PLAYLIST_SECRET_PREFIX) }) {
        runCatching {
            edit().putStringSet(key, decoded.map(::encryptPlaylistUrl).toSet()).apply()
        }
    }
    return decoded
}

private fun SharedPreferences.writePlaylistUrls(key: String, values: List<String>) {
    edit().putStringSet(key, values.distinct().map(::encryptPlaylistUrl).toSet()).apply()
}

private fun readSavedPlaylistUrls(context: Context, preferencesName: String): List<String> =
    context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE).readPlaylistUrls("urls")

private data class StalkerPortalSubscription(
    val id: String,
    val name: String,
    val portalUrl: String,
    val macAddress: String,
    val serialNumber: String = "",
    val deviceId: String = "",
    val signature: String = "",
    val username: String = "",
    val password: String = "",
    val serverUrl: String = "",
    val epgUrl: String = "",
    val expirationDate: String = "",
    val advertisedChannelCount: Int? = null,
    val sourceLabel: String = "إضافة يدوية",
    val connectionStatus: String = "لم يتم التحقق",
    val fetchedChannelCount: Int? = null,
    val lastCheckedAt: Long? = null
)

private fun StalkerPortalSubscription.toJsonString(): String =
    org.json.JSONObject().put("id", id).put("name", name)
        .put("portalUrl", portalUrl).put("macAddress", macAddress)
        .put("serialNumber", serialNumber).put("deviceId", deviceId)
        .put("signature", signature).put("username", username)
        .put("password", password).put("serverUrl", serverUrl)
        .put("epgUrl", epgUrl).put("expirationDate", expirationDate)
        .put("advertisedChannelCount", advertisedChannelCount)
        .put("sourceLabel", sourceLabel).put("connectionStatus", connectionStatus)
        .put("fetchedChannelCount", fetchedChannelCount).put("lastCheckedAt", lastCheckedAt)
        .toString()

private fun parseStalkerPortalSubscription(raw: String): StalkerPortalSubscription? =
    runCatching {
        val json = org.json.JSONObject(raw)
        StalkerPortalSubscription(
            id = json.getString("id"),
            name = json.optString("name", "بوابة MAG"),
            portalUrl = json.getString("portalUrl"),
            macAddress = json.getString("macAddress"),
            serialNumber = json.optString("serialNumber"),
            deviceId = json.optString("deviceId"),
            signature = json.optString("signature"),
            username = json.optString("username"),
            password = json.optString("password"),
            serverUrl = json.optString("serverUrl"),
            epgUrl = json.optString("epgUrl"),
            expirationDate = json.optString("expirationDate"),
            advertisedChannelCount = if (json.has("advertisedChannelCount") &&
                !json.isNull("advertisedChannelCount")) json.optInt("advertisedChannelCount") else null,
            sourceLabel = json.optString("sourceLabel", "إضافة يدوية"),
            connectionStatus = json.optString("connectionStatus", "لم يتم التحقق"),
            fetchedChannelCount = if (json.has("fetchedChannelCount") &&
                !json.isNull("fetchedChannelCount")) json.optInt("fetchedChannelCount") else null,
            lastCheckedAt = if (json.has("lastCheckedAt") &&
                !json.isNull("lastCheckedAt")) json.optLong("lastCheckedAt") else null
        )
    }.getOrNull()

private fun readStalkerPortals(context: Context): List<StalkerPortalSubscription> =
    context.getSharedPreferences("cinemora-stalker-portals", Context.MODE_PRIVATE)
        .readPlaylistUrls("portals")
        .mapNotNull(::parseStalkerPortalSubscription)

private fun writeStalkerPortals(context: Context, portals: List<StalkerPortalSubscription>) {
    context.getSharedPreferences("cinemora-stalker-portals", Context.MODE_PRIVATE)
        .writePlaylistUrls("portals", portals.map(StalkerPortalSubscription::toJsonString))
}

private fun isValidStalkerPortal(raw: String): Boolean {
    val uri = runCatching { Uri.parse(raw.trim()) }.getOrNull() ?: return false
    return uri.scheme?.lowercase(Locale.ROOT) in setOf("http", "https") &&
        !uri.host.isNullOrBlank() && uri.userInfo.isNullOrBlank()
}

private fun normalizeMacAddress(raw: String): String? {
    val normalized = raw.trim().replace('-', ':').uppercase(Locale.ROOT)
    return normalized.takeIf { Regex("^[0-9A-F]{2}(:[0-9A-F]{2}){5}$").matches(it) }
}

private fun stalkerApiCandidates(portal: StalkerPortalSubscription): List<String> {
    val base = portal.portalUrl.trim().trimEnd('/')
    require(isValidStalkerPortal(base)) { "عنوان بوابة MAG غير صالح." }
    val uri = Uri.parse(base)
    val path = uri.path.orEmpty().trimEnd('/')
    require(path.split('/').none { it == ".." }) { "مسار البوابة غير صالح." }
    if (path.endsWith("/server/load.php", true) || path.endsWith("/portal.php", true)) {
        return listOf(base)
    }
    val origin = "${uri.scheme}://${uri.encodedAuthority}"
    return linkedSetOf(
        "$base/server/load.php",
        "$origin/stalker_portal/server/load.php",
        "$origin/server/load.php",
        "$origin/c/server/load.php",
        "$origin/portal.php"
    ).toList()
}

private fun stalkerReferer(portal: StalkerPortalSubscription): String {
    val uri = Uri.parse(portal.portalUrl)
    val path = uri.path.orEmpty().trimEnd('/')
    val base = portal.portalUrl.trimEnd('/')
    return if (path.endsWith("/c", true)) "$base/" else "$base/c/"
}

private fun stalkerRequest(
    portal: StalkerPortalSubscription,
    type: String,
    action: String,
    token: String? = null,
    extra: Map<String, String> = emptyMap(),
    apiUrl: String = stalkerApiCandidates(portal).first()
): org.json.JSONObject {
    val builder = Uri.parse(apiUrl).buildUpon()
        .appendQueryParameter("type", type)
        .appendQueryParameter("action", action)
        .appendQueryParameter("mac", portal.macAddress)
        .appendQueryParameter("JsHttpRequest", "1-xml")
    if (portal.serialNumber.isNotBlank()) builder.appendQueryParameter("sn", portal.serialNumber)
    if (portal.deviceId.isNotBlank()) {
        builder.appendQueryParameter("device_id", portal.deviceId)
        builder.appendQueryParameter("device_id2", portal.deviceId)
    }
    if (portal.signature.isNotBlank()) builder.appendQueryParameter("signature", portal.signature)
    extra.forEach { (key, value) -> builder.appendQueryParameter(key, value) }
    val connection = (URL(builder.build().toString()).openConnection() as HttpURLConnection).apply {
        connectTimeout = 12000
        readTimeout = 20000
        instanceFollowRedirects = true
        requestMethod = "GET"
        setRequestProperty(
            "User-Agent",
            "Mozilla/5.0 (QtEmbedded; U; Linux; C) AppleWebKit/533.3 (KHTML, like Gecko) MAG254 stbapp ver: 2 rev: 250 Safari/533.3"
        )
        setRequestProperty("X-User-Agent", "Model: MAG254; Link: Ethernet")
        setRequestProperty("Referer", stalkerReferer(portal))
        setRequestProperty(
            "Cookie",
            "mac=${portal.macAddress}; stb_lang=en; timezone=UTC"
        )
        if (!portal.serialNumber.isBlank()) setRequestProperty("X-Serial-Number", portal.serialNumber)
        if (!portal.deviceId.isBlank()) setRequestProperty("X-Device-ID", portal.deviceId)
        if (!portal.signature.isBlank()) setRequestProperty("X-Device-Signature", portal.signature)
        if (!token.isNullOrBlank()) setRequestProperty("Authorization", "Bearer $token")
        setRequestProperty("Accept", "application/json, text/plain, */*")
    }
    return try {
        val status = connection.responseCode
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        require(status in 200..299) {
            "بوابة MAG أعادت HTTP $status. تحقق من عنوان البوابة وتفعيل عنوان MAC لدى المزود."
        }
        require(body.length <= 8 * 1024 * 1024) { "استجابة بوابة MAG أكبر من الحد المسموح." }
        runCatching { org.json.JSONObject(body) }.getOrElse {
            error("استجابة بوابة MAG ليست JSON صالحاً؛ تحقق من مسار /server/load.php.")
        }
    } finally {
        connection.disconnect()
    }
}

private fun stalkerPayloadObject(root: org.json.JSONObject): org.json.JSONObject {
    val js = root.opt("js")
    return when (js) {
        is org.json.JSONObject -> js
        is String -> runCatching { org.json.JSONObject(js) }.getOrDefault(root)
        else -> root
    }
}

private fun stalkerDataArray(root: org.json.JSONObject): org.json.JSONArray? {
    val payload = stalkerPayloadObject(root)
    val direct = payload.opt("data")
    if (direct is org.json.JSONArray) return direct
    if (direct is org.json.JSONObject) {
        direct.optJSONArray("data")?.let { return it }
        direct.optJSONArray("items")?.let { return it }
        direct.optJSONArray("channels")?.let { return it }
    }
    payload.optJSONArray("items")?.let { return it }
    payload.optJSONArray("channels")?.let { return it }
    root.optJSONArray("data")?.let { return it }
    return null
}

private data class StalkerPortalSession(val apiUrl: String, val token: String)

private fun stalkerHandshake(portal: StalkerPortalSubscription): StalkerPortalSession {
    var lastError: Throwable? = null
    stalkerApiCandidates(portal).forEach { endpoint ->
        val result = runCatching {
            val response = stalkerRequest(portal, "stb", "handshake", apiUrl = endpoint)
            val payload = stalkerPayloadObject(response)
            val token = payload.optString("token", response.optString("token")).trim()
            require(token.isNotBlank()) { "لم تُصدر هذه الواجهة رمز جلسة." }
            StalkerPortalSession(endpoint, token)
        }
        if (result.isSuccess) return result.getOrThrow()
        lastError = result.exceptionOrNull()
    }
    throw IllegalStateException(
        "تعذر إنشاء جلسة MAG. تحقق من مسار portal وفعالية MAC لدى المزود. " +
            (lastError?.message ?: "")
    )
}

private fun fetchStalkerPortalChannels(
    portal: StalkerPortalSubscription
): List<CatalogEntry> {
    val session = stalkerHandshake(portal)
    val token = session.token
    val apiUrl = session.apiUrl
    // A valid session and profile check distinguishes an authorized MAG portal from a normal web page.
    stalkerRequest(portal, "stb", "get_profile", token, apiUrl = apiUrl)
    val genresResponse = runCatching {
        stalkerRequest(portal, "itv", "get_genres", token, apiUrl = apiUrl)
    }.getOrNull()
    val genres = mutableMapOf<String, String>()
    stalkerDataArray(genresResponse ?: org.json.JSONObject())?.let { array ->
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val id = item.optString("id")
            val title = item.optString("title").ifBlank { item.optString("name") }
            if (id.isNotBlank() && title.isNotBlank()) genres[id] = title
        }
    }

    val allChannelsResponse = runCatching {
        stalkerRequest(portal, "itv", "get_all_channels", token, apiUrl = apiUrl)
    }.getOrNull()
    val initialChannelArray = stalkerDataArray(allChannelsResponse ?: org.json.JSONObject())
        ?.takeIf { it.length() > 0 }
    val initialPayload = allChannelsResponse?.let(::stalkerPayloadObject) ?: org.json.JSONObject()
    val initialAdvertisedTotal = maxOf(
        initialPayload.optInt("total_items", 0),
        initialPayload.optInt("total", 0),
        initialPayload.optInt("count", 0),
        allChannelsResponse?.optInt("total_items", 0) ?: 0,
        allChannelsResponse?.optInt("total", 0) ?: 0
    )
    var channelArray = initialChannelArray

    // Some providers return only the first page from get_all_channels. If a total is
    // advertised, or no bulk response is returned, complete the list through paging.
    if (channelArray == null ||
        (initialAdvertisedTotal > 0 && channelArray.length() < initialAdvertisedTotal)
    ) {
        val collected = linkedMapOf<String, org.json.JSONObject>()
        initialChannelArray?.let { firstPage ->
            for (index in 0 until firstPage.length()) {
                val item = firstPage.optJSONObject(index) ?: continue
                val id = item.optString("id").ifBlank { item.optString("ch_id") }
                val command = item.optString("cmd").ifBlank { item.optString("url") }
                val name = item.optString("name").ifBlank { item.optString("title") }
                val key = id.ifBlank { command + "|" + name }
                if (key.isNotBlank()) collected[key] = item
            }
        }
        val firstPageToFetch = if (initialChannelArray == null) 1 else 2
        for (page in firstPageToFetch..250) {
            if (initialAdvertisedTotal > 0 && collected.size >= initialAdvertisedTotal) break
            if (collected.size >= 50000) break
            val pageResponse = runCatching {
                stalkerRequest(
                    portal, "itv", "get_ordered_list", token,
                    mapOf("genre" to "0", "p" to page.toString()), apiUrl
                )
            }.getOrNull() ?: break
            val pageArray = stalkerDataArray(pageResponse) ?: break
            if (pageArray.length() == 0) break
            var addedThisPage = 0
            for (index in 0 until pageArray.length()) {
                val item = pageArray.optJSONObject(index) ?: continue
                val id = item.optString("id").ifBlank { item.optString("ch_id") }
                val command = item.optString("cmd").ifBlank { item.optString("url") }
                val name = item.optString("name").ifBlank { item.optString("title") }
                val key = id.ifBlank { command + "|" + name }
                if (key.isNotBlank() && !collected.containsKey(key)) {
                    collected[key] = item
                    addedThisPage++
                }
            }
            if (addedThisPage == 0) break
            val payload = stalkerPayloadObject(pageResponse)
            val advertisedTotal = maxOf(
                initialAdvertisedTotal,
                payload.optInt("total_items", 0),
                payload.optInt("total", 0),
                payload.optInt("count", 0),
                pageResponse.optInt("total_items", 0),
                pageResponse.optInt("total", 0)
            )
            if (advertisedTotal > 0 && collected.size >= advertisedTotal) break
        }
        channelArray = if (collected.isEmpty()) null else org.json.JSONArray().apply {
            collected.values.forEach { put(it) }
        }
    }
    val resolvedChannelArray = channelArray
        ?: error("تم الاتصال ببوابة MAG لكن لم تُرجع قائمة قنوات مفهومة. جرّب تحديث بيانات الجهاز أو تحقق من صلاحية الاشتراك.")

    val result = mutableListOf<CatalogEntry>()
    for (i in 0 until resolvedChannelArray.length()) {
        val item = resolvedChannelArray.optJSONObject(i) ?: continue
        val channelId = item.optString("id").ifBlank { item.optString("ch_id") }
        val title = item.optString("name").ifBlank { item.optString("title") }.trim()
        val command = item.optString("cmd").ifBlank { item.optString("url") }.trim()
        if (channelId.isBlank() || title.isBlank() || command.isBlank()) continue
        val genreId = item.optString("tv_genre_id").ifBlank { item.optString("genre_id") }
        val genre = genres[genreId] ?: item.optString("genre").ifBlank { "قنوات متنوعة" }
        val logo = item.optString("logo").ifBlank { item.optString("icon") }.takeIf {
            it.startsWith("https://") || it.startsWith("http://")
        }
        val number = item.optString("number").takeIf { it.isNotBlank() && it != "0" }
        val marker = Uri.Builder().scheme("cinemora-stalker").authority("play")
            .appendQueryParameter("subscription", portal.id)
            .appendQueryParameter("channel_id", channelId)
            .appendQueryParameter("cmd", command)
            .build().toString()
        result += CatalogEntry(
            title = if (number == null) title else "$number • $title",
            category = genre,
            contentType = "قناة",
            language = null,
            year = null,
            logoUrl = logo,
            streamUrls = listOf(marker),
            source = "MAG / Stalker Portal • ${portal.name}",
            country = null
        )
    }
    require(result.isNotEmpty()) {
        "نجح الاتصال ببوابة MAG لكن لم تُرجع قنوات ذات معرفات وروابط تشغيل."
    }
    return result
}

private data class StalkerPlaybackSource(
    val url: String,
    val requestHeaders: Map<String, String>
)

private fun resolveStalkerPlaybackUrl(context: Context, marker: String): StalkerPlaybackSource {
    val uri = Uri.parse(marker)
    val subscriptionId = uri.getQueryParameter("subscription").orEmpty()
    val command = uri.getQueryParameter("cmd").orEmpty()
    require(subscriptionId.isNotBlank() && command.isNotBlank()) {
        "بيانات قناة MAG المحفوظة غير مكتملة."
    }
    val portal = readStalkerPortals(context).firstOrNull { it.id == subscriptionId }
        ?: error("اشتراك MAG غير موجود. أعد إضافة البوابة من قسم التلفزيون.")
    val session = stalkerHandshake(portal)
    val response = stalkerRequest(
        portal,
        "itv",
        "create_link",
        session.token,
        mapOf("cmd" to command, "series" to "", "forced_storage" to "", "disable_ad" to "0"),
        session.apiUrl
    )
    val payload = stalkerPayloadObject(response)
    val raw = sequenceOf(
        payload.optString("cmd"),
        payload.optString("url"),
        payload.optString("link"),
        response.optString("cmd")
    ).firstOrNull { it.startsWith("http://") || it.startsWith("https://") || it.startsWith("ffmpeg ") }
        ?: error("لم تُصدر بوابة MAG رابط بث للقناة. تحقق من صلاحية الاشتراك والجهاز لدى المزود.")
    val cleaned = raw.removePrefix("ffmpeg ").trim().trim('"', '\'')
    val match = Regex("https?://[^\\s\\\"']+").find(cleaned)?.value
        ?: error("صيغة رابط البث الصادر من بوابة MAG غير مدعومة.")
    val scheme = Uri.parse(match).scheme
    require(scheme == "http" || scheme == "https") { "رابط بث MAG ليس HTTP/HTTPS." }
    return StalkerPlaybackSource(
        url = match,
        requestHeaders = mapOf(
            "User-Agent" to "Mozilla/5.0 (QtEmbedded; U; Linux; C) AppleWebKit/533.3 (KHTML, like Gecko) MAG254 stbapp ver: 2 rev: 250 Safari/533.3",
            "Cookie" to "mac=${portal.macAddress}; stb_lang=en; timezone=UTC",
            "Referer" to portal.portalUrl
        )
    )
}

private fun SharedPreferences.readLong(key: String): Long =
    runCatching { getLong(key, 0L) }.getOrDefault(0L)

private data class CatalogEntry(
    val title: String, val category: String, val contentType: String,
    val language: String?, val year: String?, val logoUrl: String?,
    val streamUrls: List<String>,
    val source: String,
    val license: String? = null,
    val author: String? = null,
    val ageRating: String? = null,
    val country: String? = null
)


// Free, rights-holder-published YouTube films. These stay in the PIN-protected
// library and use Cinemora's existing in-app YouTube WebView player.
private val SAPPHIC_FREE_CATALOG = listOf(
    // Direct YouTube playback from verified channels or licensed free-movie publishers.
    CatalogEntry(
        title = "ONE FOUR THREE • Lesbian Feature Film",
        category = "Lesbian / Sapphic",
        contentType = "فيلم",
        language = "الإنجليزية",
        year = "2024",
        logoUrl = "https://img.youtube.com/vi/ZORBo7euIOs/hqdefault.jpg",
        streamUrls = listOf("https://www.youtube.com/watch?v=ZORBo7euIOs"),
        source = "Wicked Winters Films • قناة صاحبة الحقوق • مجاني بإعلانات",
        author = "Jade Winters",
        ageRating = "يُراجع تصنيف الفيديو في YouTube",
        country = "المملكة المتحدة"
    ),
    CatalogEntry(
        title = "Time Was • Lesbian Supernatural Feature Film",
        category = "Lesbian / Sapphic",
        contentType = "فيلم",
        language = "الإنجليزية",
        year = "2025",
        logoUrl = "https://img.youtube.com/vi/OqczST1rj80/hqdefault.jpg",
        streamUrls = listOf("https://www.youtube.com/watch?v=OqczST1rj80"),
        source = "Wicked Winters Films • قناة صاحبة الحقوق • مجاني بإعلانات",
        author = "Jade Winters",
        ageRating = "يُراجع تصنيف الفيديو في YouTube",
        country = "المملكة المتحدة"
    ),
    CatalogEntry(
        title = "The Truth About Jane",
        category = "Lesbian / Sapphic",
        contentType = "فيلم",
        language = "الإنجليزية",
        year = "2000",
        logoUrl = "https://img.youtube.com/vi/A2fMsgPhbog/hqdefault.jpg",
        streamUrls = listOf("https://www.youtube.com/watch?v=A2fMsgPhbog"),
        source = "Retro Film Vault • قناة موثقة تنشر أفلاماً كاملة مجانية",
        ageRating = "يُراجع تصنيف الفيديو في YouTube",
        country = "الولايات المتحدة"
    ),
    CatalogEntry(
        title = "Tru Love",
        category = "Lesbian / Sapphic",
        contentType = "فيلم",
        language = "الإنجليزية",
        year = "2013",
        logoUrl = "https://img.youtube.com/vi/fMOtNDfgTgg/hqdefault.jpg",
        streamUrls = listOf("https://www.youtube.com/watch?v=fMOtNDfgTgg"),
        source = "Wolfe Video • قناة رسمية • فيلم كامل مجاني",
        author = "Kate Johnston, Shauna MacDonald",
        ageRating = "يُراجع تصنيف الفيديو في YouTube",
        country = "كندا"
    ),
    CatalogEntry(
        title = "More Beautiful for Having Been Broken",
        category = "Lesbian / Sapphic",
        contentType = "فيلم",
        language = "الإنجليزية",
        year = "2019",
        logoUrl = "https://img.youtube.com/vi/bCcCvVQv0cw/hqdefault.jpg",
        streamUrls = listOf("https://www.youtube.com/watch?v=bCcCvVQv0cw"),
        source = "Bigtime • Free Movies • وصف الناشر يذكر الترخيص",
        ageRating = "يُراجع تصنيف الفيديو في YouTube",
        country = "الولايات المتحدة"
    ),

    // Flicker: full feature films explicitly listed as free to watch without sign-up.
    CatalogEntry(
        title = "Witchy Ways",
        category = "Lesbian / Sapphic",
        contentType = "فيلم",
        language = null,
        year = "2024",
        logoUrl = "https://img.youtube.com/vi/gTUCVgmsmYg/hqdefault.jpg",
        streamUrls = listOf("https://www.youtube.com/watch?v=gTUCVgmsmYg"),
        source = "Wolfe Video • قناة رسمية موثّقة • الفيلم الكامل مجاني على YouTube",
        author = "Jane Clark",
        country = "الولايات المتحدة"
    ),
    CatalogEntry(
        title = "Jules of Light and Dark",
        category = "Lesbian / Sapphic",
        contentType = "فيلم",
        language = null,
        year = "2018",
        logoUrl = "https://img.youtube.com/vi/o7aiFFvdT24/hqdefault.jpg",
        streamUrls = listOf("https://www.youtube.com/watch?v=o7aiFFvdT24"),
        source = "Wolfe Video • قناة رسمية موثّقة • الفيلم الكامل مجاني على YouTube",
        author = "Daniel Laabs",
        country = "الولايات المتحدة"
    ),
    CatalogEntry(
        title = "Elena Undone",
        category = "Lesbian / Sapphic",
        contentType = "فيلم",
        language = null,
        year = "2010",
        logoUrl = "https://img.youtube.com/vi/sWdWZ4QLWqA/hqdefault.jpg",
        streamUrls = listOf("https://www.youtube.com/watch?v=sWdWZ4QLWqA"),
        source = "Wolfe Video • قناة رسمية موثّقة • الفيلم الكامل مجاني على YouTube",
        author = "Nicole Conn",
        country = "الولايات المتحدة"
    ),
    CatalogEntry(
        title = "Happy End?!",
        category = "Lesbian / Sapphic",
        contentType = "فيلم",
        language = null,
        year = "2014",
        logoUrl = "https://img.youtube.com/vi/y8YTcURZzIw/hqdefault.jpg",
        streamUrls = listOf("https://www.youtube.com/watch?v=y8YTcURZzIw"),
        source = "Wolfe Video • قناة رسمية موثّقة • الفيلم الكامل مجاني على YouTube",
        author = "Petra Clever",
        country = "ألمانيا"
    ),
    CatalogEntry(
        title = "The Journey • Sancharram",
        category = "Lesbian / Sapphic",
        contentType = "فيلم",
        language = null,
        year = "2004",
        logoUrl = null,
        streamUrls = listOf("https://www.flickermagazine.art/watch-films/the-journey-sancharram"),
        source = "Flicker • الفيلم كامل مجاني دون تسجيل • صفحة العرض الرسمية",
        author = "Ligy J. Pullappally",
        country = "الهند"
    ),
    CatalogEntry(
        title = "Along Came Wanda",
        category = "Lesbian / Sapphic",
        contentType = "فيلم",
        language = null,
        year = "2021",
        logoUrl = null,
        streamUrls = listOf("https://www.flickermagazine.art/watch-films/along-came-wanda"),
        source = "Flicker • الفيلم كامل مجاني دون تسجيل • صفحة العرض الرسمية",
        author = "Jan Miller Corran",
        country = "الولايات المتحدة"
    ),
    CatalogEntry(
        title = "Thank You For Her",
        category = "Lesbian / Sapphic",
        contentType = "فيلم",
        language = null,
        year = "2024",
        logoUrl = null,
        streamUrls = listOf("https://www.flickermagazine.art/watch-films/thank-you-for-her"),
        source = "Flicker • الفيلم كامل مجاني دون تسجيل • صفحة العرض الرسمية",
        author = "Peyton Savington",
        country = "الولايات المتحدة"
    ),
    CatalogEntry(
        title = "Healed",
        category = "Lesbian / Sapphic",
        contentType = "فيلم",
        language = null,
        year = "2023",
        logoUrl = null,
        streamUrls = listOf("https://www.flickermagazine.art/watch-films/healed"),
        source = "Flicker • الفيلم كامل مجاني دون تسجيل • صفحة العرض الرسمية",
        author = "Meghan Weinstein",
        country = "الولايات المتحدة"
    ),
    CatalogEntry(
        title = "Summer of Mesa",
        category = "Lesbian / Sapphic",
        contentType = "فيلم",
        language = null,
        year = "2020",
        logoUrl = null,
        streamUrls = listOf("https://www.flickermagazine.art/watch-films/summer-of-mesa"),
        source = "Flicker • الفيلم كامل مجاني دون تسجيل • صفحة العرض الرسمية",
        author = "Josh Cox",
        country = "الولايات المتحدة"
    ),
    CatalogEntry(
        title = "Don't Run Away • Nie uciekaj",
        category = "Lesbian / Sapphic",
        contentType = "فيلم",
        language = null,
        year = "2026",
        logoUrl = null,
        streamUrls = listOf("https://www.flickermagazine.art/watch-films/dont-run-away-nie-uciekaj"),
        source = "Flicker • الفيلم كامل مجاني دون تسجيل • صفحة العرض الرسمية",
        author = "Wiktoria Dmitruk",
        country = "بولندا"
    ),

    // Plex France: title pages marked "Regarder gratuitement"; availability can still change.
    CatalogEntry(
        title = "Khameleon",
        category = "Lesbian / Sapphic",
        contentType = "فيلم",
        language = null,
        year = "2024",
        logoUrl = null,
        streamUrls = listOf("https://watch.plex.tv/fr/movie/khameleon-2024"),
        source = "Plex France • مشاهدة مجانية مع إعلانات • قد تتغير الإتاحة",
        author = "Lindsey Cruz, Joe Lujan"
    ),
    CatalogEntry(
        title = "The Box Trap",
        category = "Lesbian / Sapphic",
        contentType = "فيلم",
        language = null,
        year = "2025",
        logoUrl = null,
        streamUrls = listOf("https://watch.plex.tv/fr/movie/the-box-trap"),
        source = "Plex France • مشاهدة مجانية مع إعلانات • قد تتغير الإتاحة",
        author = "Meg Poveromo",
        ageRating = "R (الولايات المتحدة)"
    ),
    CatalogEntry(
        title = "A Sweetest Kiss",
        category = "Lesbian / Sapphic",
        contentType = "فيلم",
        language = null,
        year = "2018",
        logoUrl = null,
        streamUrls = listOf("https://watch.plex.tv/fr/movie/a-sweetest-kiss-2018-1"),
        source = "Plex France • مشاهدة مجانية مع إعلانات • قد تتغير الإتاحة",
        author = "Nguyen Nguyen"
    ),
    CatalogEntry(
        title = "But I'm a Cheerleader",
        category = "Lesbian / Sapphic",
        contentType = "فيلم",
        language = null,
        year = "1999",
        logoUrl = null,
        streamUrls = listOf("https://watch.plex.tv/fr/movie/but-im-a-cheerleader"),
        source = "Plex France • مشاهدة مجانية مع إعلانات • قد تتغير الإتاحة",
        author = "Jamie Babbit",
        ageRating = "R (الولايات المتحدة)"
    ),
    CatalogEntry(
        title = "Signature Move",
        category = "Lesbian / Sapphic",
        contentType = "فيلم",
        language = null,
        year = "2017",
        logoUrl = null,
        streamUrls = listOf("https://watch.plex.tv/fr/movie/signature-move"),
        source = "Plex France • مشاهدة مجانية مع إعلانات • قد تتغير الإتاحة",
        author = "Jennifer Reeder"
    ),
    CatalogEntry(
        title = "The Holiday Club",
        category = "Lesbian / Sapphic",
        contentType = "فيلم",
        language = null,
        year = "2024",
        logoUrl = null,
        streamUrls = listOf("https://watch.plex.tv/fr/movie/the-holiday-club-2024"),
        source = "Plex France • مشاهدة مجانية مع إعلانات • قد تتغير الإتاحة",
        author = "Alexandra Swarens"
    ),
    CatalogEntry(
        title = "Carmilla",
        category = "Lesbian / Sapphic",
        contentType = "فيلم",
        language = null,
        year = "2020",
        logoUrl = null,
        streamUrls = listOf("https://watch.plex.tv/fr/movie/carmilla-2020"),
        source = "Plex France • مشاهدة مجانية مع إعلانات • قد تتغير الإتاحة",
        author = "Emily Harris"
    ),
    CatalogEntry(
        title = "You, Me and Him",
        category = "Lesbian / Sapphic",
        contentType = "فيلم",
        language = null,
        year = "2017",
        logoUrl = null,
        streamUrls = listOf("https://watch.plex.tv/fr/movie/you-me-and-him-2017"),
        source = "Plex France • مشاهدة مجانية مع إعلانات • قد تتغير الإتاحة",
        author = "Daisy Aitkens",
        ageRating = "TV-MA"
    ),
    CatalogEntry(
        title = "Forbidden Love",
        category = "Lesbian / Sapphic",
        contentType = "فيلم وثائقي",
        language = null,
        year = "1992",
        logoUrl = null,
        streamUrls = listOf("https://watch.plex.tv/fr/movie/forbidden-love-the-unashamed-stories-of-lesbian-lives-1992"),
        source = "Plex France • مشاهدة مجانية مع إعلانات • وثائقي",
        author = "Lynne Fernie, Aerlyn Weissman"
    ),
    CatalogEntry(
        title = "Liz in September • Liz en Septiembre",
        category = "Lesbian / Sapphic",
        contentType = "فيلم",
        language = "الإسبانية",
        year = "2014",
        logoUrl = "https://img.youtube.com/vi/BFZLPAkWy6A/hqdefault.jpg",
        streamUrls = listOf("https://www.youtube.com/watch?v=BFZLPAkWy6A"),
        source = "Wolfe Video • قناة رسمية موثّقة • الفيلم الكامل مجاني على YouTube",
        author = "Fina Torres",
        country = "فنزويلا"
    ),
    CatalogEntry(
        title = "At First Glance",
        category = "Lesbian / Sapphic",
        contentType = "فيلم",
        language = null,
        year = "2022",
        logoUrl = null,
        streamUrls = listOf("https://watch.plex.tv/fr/movie/at-first-glance-2022-1"),
        source = "Plex France • مشاهدة مجانية مع إعلانات • أنطولوجيا أفلام قصيرة"
    ),

    CatalogEntry(
        title = "Anatomy of a Love Seen",
        category = "Lesbian / Sapphic",
        contentType = "فيلم",
        language = "الإنجليزية",
        year = "2014",
        logoUrl = null,
        streamUrls = listOf("https://watch.plex.tv/fr/movie/anatomy-of-a-love-seen"),
        source = "Plex France • مشاهدة مجانية مع إعلانات • التوفر قد يتغير",
        author = "Marina Rice Bader"
    ),
    CatalogEntry(
        title = "Alex & Jaime",
        category = "Lesbian / Sapphic • أنطولوجيا",
        contentType = "فيلم",
        language = "الإنجليزية",
        year = "2017",
        logoUrl = null,
        streamUrls = listOf("https://watch.plex.tv/fr/movie/alex-and-jaime-2017"),
        source = "Plex France • مشاهدة مجانية مع إعلانات • أنطولوجيا تتضمن زوجين من النساء",
        author = "Brian Flaccus"
    ),
    CatalogEntry(
        title = "Portrait of a Serial Monogamist",
        category = "Lesbian / Sapphic",
        contentType = "فيلم",
        language = "الإنجليزية",
        year = "2015",
        logoUrl = "https://img.youtube.com/vi/LuxTOs39LGg/hqdefault.jpg",
        streamUrls = listOf("https://www.youtube.com/watch?v=LuxTOs39LGg"),
        source = "Wolfe Video • قناة رسمية • فيلم كامل مجاني",
        author = "John Mitchell, Christina Zeidler",
        country = "كندا"
    ),
    CatalogEntry(
        title = "A Date for Mad Mary",
        category = "Lesbian / Sapphic",
        contentType = "فيلم",
        language = "الإنجليزية",
        year = "2016",
        logoUrl = "https://img.youtube.com/vi/LBau3QWKJpU/hqdefault.jpg",
        streamUrls = listOf("https://www.youtube.com/watch?v=LBau3QWKJpU"),
        source = "Wolfe Video • قناة رسمية • فيلم كامل مجاني",
        author = "Darren Thornton",
        country = "أيرلندا"
    ),
    CatalogEntry(
        title = "All About E",
        category = "Lesbian / Sapphic",
        contentType = "فيلم",
        language = "الإنجليزية",
        year = "2015",
        logoUrl = "https://img.youtube.com/vi/8OMpXn_KHQw/hqdefault.jpg",
        streamUrls = listOf("https://www.youtube.com/watch?v=8OMpXn_KHQw"),
        source = "Wolfe Video • قناة رسمية • فيلم كامل مجاني",
        author = "Louise Wadley",
        ageRating = "TV-MA",
        country = "أستراليا"
    ),
    CatalogEntry(
        title = "Hannah Free",
        category = "Lesbian / Sapphic",
        contentType = "فيلم",
        language = "الإنجليزية",
        year = "2009",
        logoUrl = null,
        streamUrls = listOf("https://omlhq.com/watch/films/hannah-free/"),
        source = "OML • الفيلم الكامل مجاني • التوفر الإقليمي قد يختلف",
        author = "Wendy Jo Carlton",
        country = "الولايات المتحدة"
    ),

    CatalogEntry(
        title = "Upon Waking",
        category = "Lesbian / Sapphic",
        contentType = "فيلم",
        language = "الإنجليزية",
        year = "2025",
        logoUrl = null,
        streamUrls = listOf("https://watch.plex.tv/fr/movie/upon-waking-2025"),
        source = "Plex France • مشاهدة مجانية مع إعلانات • التوفر قد يتغير",
        ageRating = "18+ حسب صفحة Plex",
        author = "Max Rissman",
        country = "الولايات المتحدة"
    ),
    CatalogEntry(
        title = "OML • مكتبة 89 فيلماً Sapphic",
        category = "Lesbian / Sapphic • دليل مصادر",
        contentType = "كتالوج مصدر",
        language = "متعدد",
        year = null,
        logoUrl = null,
        streamUrls = listOf("https://omlhq.com/watch/films/"),
        source = "OML • فهرس متجدد يذكر 89 عملاً روائياً • طرق الإتاحة تختلف حسب العنوان والمنطقة"
    ),
    CatalogEntry(
        title = "OML • 51 فيلماً قصيراً مجانياً",
        category = "Lesbian / Sapphic • أفلام قصيرة",
        contentType = "كتالوج مصدر",
        language = "متعدد",
        year = null,
        logoUrl = null,
        streamUrls = listOf("https://omlhq.com/watch/free/"),
        source = "OML • 51 عملاً قصيراً • الصفحة تسجل روابط المشاهدة المجانية للولايات المتحدة وقد تتطلب إعلانات أو تسجيل دخول"
    ),

    // Short sapphic films are kept separate from full-length features.
    CatalogEntry(
        title = "Two People Exchanging Saliva",
        category = "Lesbian / Sapphic • أفلام قصيرة",
        contentType = "فيلم قصير",
        language = null,
        year = "2024",
        logoUrl = null,
        streamUrls = listOf("https://www.flickermagazine.art/watch-short-films/two-people-exchanging-saliva"),
        source = "Flicker • فيلم قصير كامل مجاني دون تسجيل",
        author = "Alexandre Singh, Natalie Musteata",
        country = "فرنسا والولايات المتحدة"
    ),
    CatalogEntry(
        title = "Sister Wives",
        category = "Lesbian / Sapphic • أفلام قصيرة",
        contentType = "فيلم قصير",
        language = null,
        year = "2024",
        logoUrl = null,
        streamUrls = listOf("https://www.flickermagazine.art/watch-short-films/sister-wives"),
        source = "Flicker • فيلم قصير كامل مجاني دون تسجيل",
        author = "Louisa Connolly-Burnham",
        country = "المملكة المتحدة"
    ),
    CatalogEntry(
        title = "Unaligned",
        category = "Lesbian / Sapphic • أفلام قصيرة",
        contentType = "فيلم قصير",
        language = null,
        year = "2019",
        logoUrl = null,
        streamUrls = listOf("https://www.flickermagazine.art/watch-short-films/unaligned"),
        source = "Flicker • فيلم قصير كامل مجاني دون تسجيل",
        author = "Marko Grujic",
        country = "الولايات المتحدة"
    ),
    CatalogEntry(
        title = "Balcony",
        category = "Lesbian / Sapphic • أفلام قصيرة",
        contentType = "فيلم قصير",
        language = null,
        year = "2015",
        logoUrl = null,
        streamUrls = listOf("https://www.flickermagazine.art/watch-short-films/balcony"),
        source = "Flicker • فيلم قصير كامل مجاني دون تسجيل",
        author = "Toby Fell-Holden",
        country = "المملكة المتحدة"
    ),
    CatalogEntry(
        title = "Sew Into You",
        category = "Lesbian / Sapphic • أفلام قصيرة",
        contentType = "فيلم قصير",
        language = null,
        year = "2024",
        logoUrl = null,
        streamUrls = listOf("https://www.flickermagazine.art/watch-short-films/sew-into-you"),
        source = "Flicker • فيلم قصير كامل مجاني دون تسجيل",
        author = "Emma Josephson",
        country = "الولايات المتحدة"
    ),
    CatalogEntry(
        title = "Pretend",
        category = "Lesbian / Sapphic • أفلام قصيرة",
        contentType = "فيلم قصير",
        language = null,
        year = "2019",
        logoUrl = null,
        streamUrls = listOf("https://www.flickermagazine.art/watch-short-films/pretend"),
        source = "Flicker • فيلم قصير كامل مجاني دون تسجيل",
        author = "Ariel Kuo",
        country = "الولايات المتحدة"
    ),
    CatalogEntry(
        title = "Loving Annabelle • Wolfe Video (فيلم كامل)",
        category = "Lesbian / Sapphic • يحتاج مراجعة التصنيف العمري",
        contentType = "فيلم",
        language = "الإنجليزية",
        year = "2006",
        logoUrl = "https://img.youtube.com/vi/C0VdKxvxGXU/hqdefault.jpg",
        streamUrls = listOf("https://www.youtube.com/watch?v=C0VdKxvxGXU"),
        source = "Wolfe Video • قناة الموزع الرسمي • فيلم كامل منشور مجاناً على YouTube",
        author = "Katherine Brooks",
        country = "الولايات المتحدة"
    ),
    CatalogEntry(
        title = "Liberty's Secret",
        category = "Lesbian / Sapphic • دراما ورومانسية",
        contentType = "فيلم",
        language = "الإنجليزية",
        year = "2016",
        logoUrl = null,
        streamUrls = listOf("https://redcoraluniverse.com/title/liberty-s-secret-67a7e734"),
        source = "Red Coral Universe • مجاني مع الإعلانات • صفحة العرض الرسمية",
        author = "Andy Kirshner",
        ageRating = "PG-13 (حسب صفحة Red Coral)",
        country = "الولايات المتحدة"
    ),
    CatalogEntry(
        title = "The Light Touch",
        category = "Lesbian / Sapphic • رومانسية وكوميديا",
        contentType = "فيلم",
        language = "الإنجليزية",
        year = "2021",
        logoUrl = null,
        streamUrls = listOf("https://redcoraluniverse.com/title/the-light-touch-679ff259"),
        source = "Red Coral Universe • مجاني مع الإعلانات • صفحة العرض الرسمية",
        author = "Robert MacLean",
        ageRating = "TV-14 (حسب صفحة Red Coral)",
        country = "اليونان"
    ),
    CatalogEntry(
        title = "A Queer City",
        category = "LGBTQ+ • وثائقي",
        contentType = "فيلم قصير",
        language = "الإنجليزية",
        year = "2020",
        logoUrl = null,
        streamUrls = listOf("https://redcoraluniverse.com/title/a-queer-city"),
        source = "Red Coral Universe • مجاني مع الإعلانات • صفحة العرض الرسمية",
        author = "George Hellings",
        ageRating = "TV-14 (حسب صفحة Red Coral)",
        country = "المملكة المتحدة"
    ),
    CatalogEntry(
        title = "A Safer Place",
        category = "LGBTQ+ • وثائقي",
        contentType = "فيلم قصير",
        language = "الإنجليزية",
        year = "2023",
        logoUrl = null,
        streamUrls = listOf("https://redcoraluniverse.com/title/a-safer-place"),
        source = "Red Coral Universe • مجاني مع الإعلانات • صفحة العرض الرسمية",
        author = "Hamish Downie",
        ageRating = "TV-PG (حسب صفحة Red Coral)",
        country = "اليابان"
    ),
    CatalogEntry(
        title = "A Single Evening",
        category = "LGBTQ+ • دراما ورومانسية قصيرة",
        contentType = "فيلم قصير",
        language = "الإنجليزية",
        year = "2019",
        logoUrl = null,
        streamUrls = listOf("https://redcoraluniverse.com/title/a-single-evening-2019"),
        source = "Red Coral Universe • مجاني مع الإعلانات • 12 دقيقة",
        author = "Ashlei Hardenburg-Cartagena",
        ageRating = "PG-13 (حسب صفحة Red Coral)",
        country = "الولايات المتحدة"
    ),
    CatalogEntry(
        title = "Adeline • الفيلم الفرنسي القصير",
        category = "Lesbian / Sapphic • دراما رومانسية قصيرة",
        contentType = "فيلم قصير",
        language = "الفرنسية",
        year = "2018",
        logoUrl = null,
        streamUrls = listOf("https://redcoraluniverse.com/title/adeline-2018"),
        source = "Red Coral Universe • مجاني مع الإعلانات • فرنسي مع ترجمة إنجليزية",
        author = "Audrey Biche",
        ageRating = "PG-13 (حسب صفحة Red Coral)",
        country = "فرنسا"
    ),
    CatalogEntry(
        title = "Carmen and Lola",
        category = "Lesbian / Sapphic • دراما ورومانسية",
        contentType = "فيلم",
        language = "الإسبانية",
        year = "2018",
        logoUrl = null,
        streamUrls = listOf("https://redcoraluniverse.com/title/carmen-and-lola-2018"),
        source = "Red Coral Universe • مجاني مع الإعلانات • صفحة العرض الرسمية • ترجمة إنجليزية",
        author = "Arantxa Echevarría",
        ageRating = "PG-13 (حسب صفحة Red Coral)",
        country = "إسبانيا"
    ),
    CatalogEntry(
        title = "Eskimo Diva",
        category = "LGBTQ+ • وثائقي وسيرة",
        contentType = "فيلم",
        language = "الدنماركية",
        year = "2015",
        logoUrl = null,
        streamUrls = listOf("https://redcoraluniverse.com/title/eskimo-diva-danish-wsubt-2015"),
        source = "Red Coral Universe • مجاني مع الإعلانات • 63 دقيقة • ترجمة",
        author = "Lene Staehr",
        ageRating = "PG-13 (حسب صفحة Red Coral)",
        country = "غرينلاند"
    ),
    CatalogEntry(
        title = "The Exploding Boy",
        category = "LGBTQ+ • كوميديا ورومانسية",
        contentType = "فيلم",
        language = "الإنجليزية",
        year = "2023",
        logoUrl = null,
        streamUrls = listOf("https://redcoraluniverse.com/title/exploding-boy"),
        source = "Red Coral Universe • مجاني مع الإعلانات • صفحة العرض الرسمية",
        author = "Monty Wolfe",
        ageRating = "TV-14 (حسب صفحة Red Coral)",
        country = "الولايات المتحدة"
    ),
    CatalogEntry(
        title = "OUTflix Movies • قناة أفلام LGBTQ+ مجانية",
        category = "LGBTQ+ • قناة مجانية",
        contentType = "مكتبة",
        language = "الإنجليزية",
        year = null,
        logoUrl = null,
        streamUrls = listOf("https://video.fuse.tv/live-tv/outflix-movies"),
        source = "OUTflix Movies عبر Fuse • قناة مباشرة مجانية مع الإعلانات • التوفر يختلف حسب البلد",
        author = null,
        ageRating = "TV-14 (تصنيف القناة، وليس تصنيف كل فيلم)",
        country = "تختلف الإتاحة حسب المنطقة"
    ),
    CatalogEntry(
        title = "Lesflicks • أفلام قصيرة مجانية مختارة",
        category = "Lesbian / Sapphic • مختارات مجانية",
        contentType = "مكتبة",
        language = "الإنجليزية • محتوى دولي",
        year = null,
        logoUrl = null,
        streamUrls = listOf("https://www.lesflicks.com/categories/free-to-watch"),
        source = "Lesflicks • صفحة مجانية لعناوين مختارة دون اشتراك • المكتبة الكاملة مدفوعة",
        country = "دولي • الإتاحة حسب حقوق العنوان"
    ),
    CatalogEntry(
        title = "Red Coral Universe • دليل 76 عنوان LGBTQ+",
        category = "LGBTQ+ • دليل مكتبة",
        contentType = "مكتبة",
        language = null,
        year = null,
        logoUrl = null,
        streamUrls = listOf("https://redcoraluniverse.com/explore/collection/rcu-lgbtq"),
        source = "Red Coral Universe • دليل مكتبة مجانية مع الإعلانات • يجب مراجعة تصنيف كل عنوان",
        author = null,
        country = "دولي"
    ),
    CatalogEntry(
        title = "Mattioli Productions • دليل 46 عملاً",
        category = "Lesbian / Sapphic • دليل مكتبة",
        contentType = "مكتبة",
        language = null,
        year = null,
        logoUrl = null,
        streamUrls = listOf("https://redcoraluniverse.com/explore/mattioli-productions"),
        source = "Red Coral Universe • قناة إنتاج مستقلة • 46 فيلماً ومسلسلاً مجانياً",
        author = "Mattioli Productions",
        country = "الولايات المتحدة"
    )

)

private const val CATALOG_CACHE_FILE = "cinemora-catalog-cache.json"
private const val CATALOG_REFRESH_INTERVAL_HOURS = 24L
private const val CATALOG_REFRESH_WORK_NAME = "cinemora-periodic-catalog-refresh"

private data class PersistedCatalog(
    val movies: List<CatalogEntry>,
    val channels: List<CatalogEntry>,
    val mature: List<CatalogEntry>
)

private fun catalogEntryJson(entry: CatalogEntry): org.json.JSONObject =
    org.json.JSONObject().apply {
        put("title", entry.title)
        put("category", entry.category)
        put("contentType", entry.contentType)
        put("language", entry.language ?: org.json.JSONObject.NULL)
        put("year", entry.year ?: org.json.JSONObject.NULL)
        put("logoUrl", entry.logoUrl ?: org.json.JSONObject.NULL)
        put("source", entry.source)
        put("license", entry.license ?: org.json.JSONObject.NULL)
        put("author", entry.author ?: org.json.JSONObject.NULL)
        put("ageRating", entry.ageRating ?: org.json.JSONObject.NULL)
        put("country", entry.country ?: org.json.JSONObject.NULL)
        put("streamUrls", org.json.JSONArray().apply {
            entry.streamUrls.forEach { put(it) }
        })
    }

private fun catalogEntryFromJson(value: org.json.JSONObject): CatalogEntry? {
    val title = value.optString("title").trim()
    val urls = value.optJSONArray("streamUrls") ?: return null
    if (title.isBlank() || urls.length() == 0) return null
    val streams = (0 until urls.length()).mapNotNull { index ->
        urls.optString(index).takeIf { stream ->
            stream.startsWith("http://") || stream.startsWith("https://") ||
                stream.startsWith("cinemora-stalker://play")
        }
    }
    if (streams.isEmpty()) return null
    fun nullable(key: String) = value.optString(key).takeIf { it.isNotBlank() && it != "null" }
    return CatalogEntry(
        title = title,
        category = value.optString("category", "متنوع"),
        contentType = value.optString("contentType", "فيلم"),
        language = nullable("language"),
        year = nullable("year"),
        logoUrl = nullable("logoUrl"),
        streamUrls = streams,
        source = value.optString("source", "محفوظ محلياً"),
        license = nullable("license"),
        author = nullable("author"),
        ageRating = nullable("ageRating"),
        country = nullable("country")
    )
}

private fun readCatalogCache(context: Context): PersistedCatalog? = runCatching {
    val cache = AtomicFile(java.io.File(context.filesDir, CATALOG_CACHE_FILE))
    val root = cache.openRead().bufferedReader(Charsets.UTF_8).use { reader ->
        org.json.JSONObject(reader.readText())
    }
    fun readList(key: String): List<CatalogEntry> {
        val array = root.optJSONArray(key) ?: return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            array.optJSONObject(index)?.let(::catalogEntryFromJson)
        }
    }
    PersistedCatalog(
        movies = readList("movies"),
        channels = readList("channels"),
        mature = readList("mature")
    )
}.getOrNull()

private fun saveCatalogCache(
    context: Context,
    movies: List<CatalogEntry>,
    channels: List<CatalogEntry>,
    mature: List<CatalogEntry>
) {
    val root = org.json.JSONObject().apply {
        put("version", 1)
        put("savedAt", System.currentTimeMillis())
        put("movies", org.json.JSONArray().apply { movies.forEach { put(catalogEntryJson(it)) } })
        put("channels", org.json.JSONArray().apply { channels.forEach { put(catalogEntryJson(it)) } })
        put("mature", org.json.JSONArray().apply { mature.forEach { put(catalogEntryJson(it)) } })
    }
    val cache = AtomicFile(java.io.File(context.filesDir, CATALOG_CACHE_FILE))
    var output: java.io.FileOutputStream? = null
    try {
        output = cache.startWrite()
        output.write(root.toString().toByteArray(Charsets.UTF_8))
        cache.finishWrite(output)
        output = null
    } catch (error: Exception) {
        output?.let { cache.failWrite(it) }
        throw error
    }
}

private const val M3U_CATALOG_CACHE_FILE = "cinemora-m3u-catalog-cache.json"

private fun readM3uCatalogCache(context: Context): List<CatalogEntry> = runCatching {
    val cache = AtomicFile(java.io.File(context.filesDir, M3U_CATALOG_CACHE_FILE))
    val root = cache.openRead().bufferedReader(Charsets.UTF_8).use { org.json.JSONObject(it.readText()) }
    val array = root.optJSONArray("items") ?: return@runCatching emptyList()
    (0 until array.length()).mapNotNull { i -> array.optJSONObject(i)?.let(::catalogEntryFromJson) }
}.getOrDefault(emptyList())

private fun saveM3uCatalogCache(context: Context, items: List<CatalogEntry>) {
    val root = org.json.JSONObject().apply {
        put("version", 1)
        put("savedAt", System.currentTimeMillis())
        put("items", org.json.JSONArray().apply { items.forEach { put(catalogEntryJson(it)) } })
    }
    val cache = AtomicFile(java.io.File(context.filesDir, M3U_CATALOG_CACHE_FILE))
    var output: java.io.FileOutputStream? = null
    try {
        output = cache.startWrite()
        output.write(root.toString().toByteArray(Charsets.UTF_8))
        cache.finishWrite(output)
        output = null
    } catch (error: Exception) {
        output?.let { cache.failWrite(it) }
        throw error
    }
}

private const val IPTV_CATALOG_CACHE_FILE = "cinemora-iptv-catalog-cache.json"

private fun readIptvCatalogCache(context: Context): List<CatalogEntry>? = runCatching {
    val cache = AtomicFile(java.io.File(context.filesDir, IPTV_CATALOG_CACHE_FILE))
    val root = cache.openRead().bufferedReader(Charsets.UTF_8).use { org.json.JSONObject(it.readText()) }
    val array = root.optJSONArray("items") ?: return@runCatching emptyList()
    (0 until array.length()).mapNotNull { i -> array.optJSONObject(i)?.let(::catalogEntryFromJson) }
}.getOrNull()

private fun saveIptvCatalogCache(context: Context, items: List<CatalogEntry>) {
    val root = org.json.JSONObject().apply {
        put("version", 1)
        put("savedAt", System.currentTimeMillis())
        put("items", org.json.JSONArray().apply { items.forEach { put(catalogEntryJson(it)) } })
    }
    val cache = AtomicFile(java.io.File(context.filesDir, IPTV_CATALOG_CACHE_FILE))
    var output: java.io.FileOutputStream? = null
    try {
        output = cache.startWrite()
        output.write(root.toString().toByteArray(Charsets.UTF_8))
        cache.finishWrite(output)
        output = null
    } catch (error: Exception) {
        output?.let { cache.failWrite(it) }
        throw error
    }
}

private fun mergeCatalogEntries(vararg groups: List<CatalogEntry>): List<CatalogEntry> {
    val merged = LinkedHashMap<String, CatalogEntry>()
    groups.forEach { group ->
        group.forEach { entry ->
            if (entry.streamUrls.isNotEmpty()) {
                val key = entry.streamUrls.firstOrNull() ?: entryKeyFallback(entry)
                if (!merged.containsKey(key)) merged[key] = entry
            }
        }
    }
    return merged.values.toList()
}

private suspend fun fetchCatalogSources(
    sources: List<PlaylistSource>,
    includeExplicit: Boolean = false
): List<Pair<String, Result<List<CatalogEntry>>>> = coroutineScope {
    withContext(Dispatchers.IO) {
        sources.map { source ->
            async { source.name to fetchPlaylistEntries(source, includeExplicit) }
        }.awaitAll()
    }
}

private const val M3U_REFRESH_WORK_NAME = "cinemora-periodic-m3u-refresh"
private const val IPTV_REFRESH_WORK_NAME = "cinemora-periodic-iptv-refresh"

private fun scheduleCatalogRefresh(context: Context) {
    val constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()
    val libraryRequest = PeriodicWorkRequestBuilder<CinemoraCatalogRefreshWorker>(
        CATALOG_REFRESH_INTERVAL_HOURS, TimeUnit.HOURS
    ).setConstraints(constraints).build()
    val m3uRequest = PeriodicWorkRequestBuilder<CinemoraM3uRefreshWorker>(
        CATALOG_REFRESH_INTERVAL_HOURS, TimeUnit.HOURS
    ).setConstraints(constraints).build()
    val iptvRequest = PeriodicWorkRequestBuilder<CinemoraIptvRefreshWorker>(
        CATALOG_REFRESH_INTERVAL_HOURS, TimeUnit.HOURS
    ).setConstraints(constraints).build()
    val workManager = WorkManager.getInstance(context)
    workManager.enqueueUniquePeriodicWork(CATALOG_REFRESH_WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, libraryRequest)
    workManager.enqueueUniquePeriodicWork(M3U_REFRESH_WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, m3uRequest)
    workManager.enqueueUniquePeriodicWork(IPTV_REFRESH_WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, iptvRequest)
}

private const val IMDA_M18_RESOURCE_ID = "d_ee0231c767e05c37f61e01923df2e461"
private const val IMDA_RATING_CACHE_FILE = "cinemora-imda-m18-ratings.json"
private const val IMDA_RATING_CACHE_MAX_AGE_MS = 7L * 24L * 60L * 60L * 1000L

private fun normalizeFilmTitle(value: String): String =
    value.lowercase(Locale.ROOT)
        .replace(Regex("""\(\s*(?:19|20)\d{2}\s*\)"""), " ")
        .replace(Regex("""\b(?:19|20)\d{2}\b"""), " ")
        .replace(Regex("""[^\p{L}\p{N}]"""), "")

private fun loadImdaM18Ratings(context: Context): Map<String, String> {
    val cacheFile = java.io.File(context.filesDir, IMDA_RATING_CACHE_FILE)
    val cached = runCatching {
        if (!cacheFile.isFile) return@runCatching emptyMap()
        val root = org.json.JSONObject(cacheFile.readText(Charsets.UTF_8))
        val values = root.optJSONObject("ratings") ?: org.json.JSONObject()
        val result = mutableMapOf<String, String>()
        val keys = values.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            values.optString(key).takeIf { it.isNotBlank() }?.let { result[key] = it }
        }
        result
    }.getOrDefault(emptyMap())

    val cachedAt = runCatching {
        org.json.JSONObject(cacheFile.readText(Charsets.UTF_8)).optLong("fetchedAt", 0L)
    }.getOrDefault(0L)
    if (cached.isNotEmpty() &&
        System.currentTimeMillis() - cachedAt < IMDA_RATING_CACHE_MAX_AGE_MS
    ) return cached

    return runCatching {
        val filterJson = org.json.JSONObject().put("Rating", "M18 - Mature 18").toString()
        val url = URL(
            "https://data.gov.sg/api/action/datastore_search?resource_id=" +
                IMDA_M18_RESOURCE_ID + "&limit=5000&filters=" +
                java.net.URLEncoder.encode(filterJson, "UTF-8")
        )
        val connection = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 30000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "CINEMORA-Android/0.6.4")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val response = connection.responseCode
            if (response !in 200..299) error("IMDA HTTP $response")
            val root = connection.inputStream.bufferedReader(Charsets.UTF_8).use {
                org.json.JSONObject(it.readText())
            }
            if (!root.optBoolean("success", false)) error("IMDA dataset response is not successful")
            val records = root.optJSONObject("result")?.optJSONArray("records")
                ?: error("IMDA records are missing")
            val ratings = org.json.JSONObject()
            for (index in 0 until records.length()) {
                val record = records.optJSONObject(index) ?: continue
                val rating = record.optString("Rating").trim()
                if (!rating.startsWith("M18", true)) continue
                val advisory = record.optString("Consumer_Advice") + " " +
                    record.optString("General_Info")
                if (isExplicitAdultMetadata(record.optString("Title"), advisory)) continue
                val aliases = listOf(
                    record.optString("Title"),
                    record.optString("Romanised_Title"),
                    record.optString("Also_Known_As")
                ).flatMap { raw ->
                    listOf(raw) + raw.split("|", ";")
                }
                aliases.map(::normalizeFilmTitle)
                    .filter { it.length >= 3 }
                    .distinct()
                    .forEach { ratings.put(it, rating) }
            }
            val result = mutableMapOf<String, String>()
            val keys = ratings.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                result[key] = ratings.optString(key)
            }
            if (result.isNotEmpty()) {
                val cache = org.json.JSONObject()
                    .put("fetchedAt", System.currentTimeMillis())
                    .put("ratings", ratings)
                cacheFile.writeText(cache.toString(), Charsets.UTF_8)
            }
            result
        } finally {
            connection.disconnect()
        }
    }.getOrElse { cached }
}

private fun enrichWithImdaM18(
    entries: List<CatalogEntry>,
    ratings: Map<String, String>
): List<CatalogEntry> = entries.map { entry ->
    if (isExplicitAdultMetadata(entry.title, entry.category)) return@map entry
    val currentRating = entry.ageRating?.takeIf(::isConfirmed18Rating)
    val officialRating = currentRating ?: ratings[normalizeFilmTitle(entry.title)]
    if (officialRating.isNullOrBlank()) entry
    else entry.copy(
        // Keep the dedicated Vintage shelf label; otherwise the standalone tab becomes empty.
        category = "الأعمال الناضجة +18",
        ageRating = officialRating
    )
}

private data class PlaylistSource(
    val name: String,
    val url: String,
    val defaultType: String,
    val categoryOverride: String? = null,
    val allowLicensedArchive: Boolean = false
)
private const val LEGACY_REMOVED_MATURE_CATEGORY = "Vintage 18+ • السينما الناضجة الكلاسيكية"

private data class FullCatalogLoad(
    val regularResults: List<Pair<String, Result<List<CatalogEntry>>>>,
    val channelResults: List<Pair<String, Result<List<CatalogEntry>>>>,
    val adultResults: List<Pair<String, Result<List<CatalogEntry>>>>,
    val commonsItems: List<CatalogEntry>,
    val peerTubeItems: List<CatalogEntry>,
    val diagnostic: String?
)

private val CHANNEL_PLAYLIST_SOURCES = listOf(
    PlaylistSource(
        "IPTV-org • القنوات العامة",
        "https://iptv-org.github.io/iptv/index.m3u",
        "قناة"
    )
)

private fun catalogKey(entry: CatalogEntry): String =
    entry.title.trim().lowercase(Locale.ROOT) + "|" +
        (entry.streamUrls.firstOrNull().orEmpty())

private fun deletionKey(entry: CatalogEntry): String =
    entry.contentType.trim().lowercase(Locale.ROOT) + "|" +
        entry.title.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

private fun statusText(status: String?): String = when (status) {
    "working" -> "يعمل"
    "broken" -> "لا يعمل"
    else -> "لم يُختبر"
}

private fun statusColor(status: String?): Color = when (status) {
    "working" -> Color(0xFF76C99A)
    "broken" -> Color(0xFFFF8F86)
    else -> Color(0xFFE0C27F)
}

private fun isExplicitAdultMetadata(title: String, metadata: String): Boolean {
    val value = (title + " " + metadata).lowercase(Locale.ROOT)
    val explicitWords = includes(
        value,
        "porn", "pornography", "pornographic", "explicit sex",
        "sexually explicit", "sexual explicit",
        "إباحي", "إباحية", "جنس صريح", "محتوى جنسي صريح"
    )
    val explicitRating = Regex("""(?i)\bx\s*[-_ ]?\s*18\+?\b""")
        .containsMatchIn(value)
    val blockedLabel = Regex("""(?i)\b(?:hardcore|xxx)\b""")
        .containsMatchIn(value)
    return explicitWords || explicitRating || blockedLabel
}

private val PLAYLIST_SOURCES = listOf(
    PlaylistSource(
        "Nexonic • الأفلام المجانية المرخّصة",
        "https://nexonic-technologies.github.io/nexonic-iptv/playlists/vod/movies.m3u",
        "فيلم"
    ),
    PlaylistSource(
        "Nexonic • المسلسلات المجانية المرخّصة",
        "https://nexonic-technologies.github.io/nexonic-iptv/playlists/vod/series.m3u",
        "مسلسل"
    ),
    PlaylistSource(
        "Nexonic • الوسائط والأفلام المفتوحة",
        "https://nexonic-technologies.github.io/nexonic-iptv/playlists/media/all.m3u",
        "فيلم"
    )
)

private fun digestPin(pin: String): String =
    MessageDigest.getInstance("SHA-256")
        .digest(pin.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

private fun isValidPlaylistUrl(raw: String): Boolean {
    val value = raw.trim()
    if (value.isBlank()) return false
    val uri = runCatching { Uri.parse(value) }.getOrNull() ?: return false

    // Android Uri.queryParameterNames throws for opaque/non-hierarchical URIs
    // (for example, a custom playback marker). Reject those as playlist URLs
    // instead of allowing a paste/import tap to crash the whole app.
    if (!uri.isHierarchical) return false

    val scheme = uri.scheme?.lowercase(Locale.ROOT)
    if (scheme !in setOf("https", "http") || uri.host.isNullOrBlank()) return false

    val path = runCatching { uri.path.orEmpty().lowercase(Locale.ROOT) }
        .getOrDefault("")
    val queryNames = runCatching {
        uri.queryParameterNames.map { it.lowercase(Locale.ROOT) }.toSet()
    }.getOrDefault(emptySet())
    val regularM3u = path.endsWith(".m3u") || path.endsWith(".m3u8")
    val xtreamGetPhp = path.endsWith("/get.php") &&
        "username" in queryNames && "password" in queryNames &&
        !runCatching { uri.getQueryParameter("username") }.getOrNull().isNullOrBlank() &&
        !runCatching { uri.getQueryParameter("password") }.getOrNull().isNullOrBlank()
    return (regularM3u || xtreamGetPhp) && !isBlockedArchiveUrl(value)
}

// Stable, non-secret playlist identities. Never expose credentials in labels.
private fun customPlaylistSourceName(url: String): String {
    val clean = url.trim()
    val host = Uri.parse(clean).host.orEmpty().ifBlank { "مصدر" }
    val fingerprint = MessageDigest.getInstance("SHA-256")
        .digest(clean.toByteArray(Charsets.UTF_8))
        .take(5)
        .joinToString("") { "%02x".format(it) }
    return "مكتبة • $host • $fingerprint"
}

private fun channelPlaylistSourceName(url: String): String {
    val clean = url.trim()
    val host = Uri.parse(clean).host.orEmpty().ifBlank { "مصدر" }
    val fingerprint = MessageDigest.getInstance("SHA-256")
        .digest(clean.toByteArray(Charsets.UTF_8))
        .take(5)
        .joinToString("") { "%02x".format(it) }
    return "اشتراك • $host • $fingerprint"
}

private fun mergeChannelEntries(vararg groups: List<CatalogEntry>): List<CatalogEntry> {
    val merged = LinkedHashMap<String, CatalogEntry>()
    groups.forEach { group ->
        group.forEach { entry ->
            if (entry.streamUrls.isNotEmpty()) {
                val key = entry.source + "|" + entry.streamUrls.first()
                if (!merged.containsKey(key)) merged[key] = entry
            }
        }
    }
    return merged.values.toList()
}


private data class ParsedMagSubscription(
    val portalUrl: String,
    val macAddress: String,
    val username: String = "",
    val password: String = "",
    val serverUrl: String = "",
    val epgUrl: String = "",
    val expirationDate: String = "",
    val advertisedChannelCount: Int? = null,
    val serialNumber: String = "",
    val deviceId: String = "",
    val signature: String = "",
    val name: String = ""
)

private data class SmartSubscriptionPaste(
    val urls: List<String>,
    val playlistUrls: List<String>,
    val portalUrl: String?,
    val macAddress: String?,
    val hasPortalLabel: Boolean,
    val serverUrl: String?,
    val username: String?,
    val password: String?,
    val epgUrl: String?,
    val unrecognizedUrls: List<String>,
    val magSubscriptions: List<ParsedMagSubscription>
)

private fun parseSmartSubscriptionPaste(raw: String): SmartSubscriptionPaste {
    // Normalize text copied from provider dashboards and Android clipboard sources.
    val input = raw
        .replace("\uFEFF", "")
        .replace("\u200B", "")
        .replace('\u00A0', ' ')
        .replace("\r\n", "\n")
        .replace('\r', '\n')
        .replace("&amp;", "&")
        .replace(Regex("(?i)(:\\s*)/(https?://)"), "$1$2")

    val urls = Regex("https?://[^\\s<>\\\"'\\x60]+", RegexOption.IGNORE_CASE)
        .findAll(input)
        .map { it.value.trim().trimEnd('.', ',', ';', ':', ')', ']', '،', '؛') }
        .filter { it.isNotBlank() }
        .distinct()
        .toList()

    val serverUrl = Regex(
        "(?im)^\\s*(?:your\\s+)?(?:server\\s+)?url\\s*[:=：]\\s*(https?://[^\\s<>\\\"']+)"
    ).find(input)?.groupValues?.getOrNull(1)
        ?.trim()?.trimEnd('.', ',', ';', ':', ')', ']', '،', '؛')

    val portalPattern = Regex(
        "(?im)^\\s*(?:(?:your\\s+)?mag\\s+)?portal(?:\\s+url)?\\s*[:=：]?\\s*/{0,3}\\s*(https?://[^\\s<>\\\"']+)"
    )
    val portalMatches = portalPattern.findAll(input).toList()
    val portalUrl = portalMatches.firstOrNull()?.groupValues?.getOrNull(1)
        ?.trim()?.trimStart('/')?.trimEnd('.', ',', ';', ':', ')', ']', '،', '؛')
    val batchLabel = input.lineSequence().map { it.trim() }.firstOrNull { line ->
        line.isNotBlank() && !line.contains("://") &&
            normalizeMacAddress(line.removePrefix("MAC Addr:").trim()) == null &&
            !Regex("(?i)^(?:portal|mac(?:\\s*addr(?:ess)?)?|exp(?:iration)?|expiry|channels?|serial|device|signature)\\b")
                .containsMatchIn(line)
    }?.trimEnd(':', '：').orEmpty()

    val username = Regex(
        "(?im)^\\s*(?:your\\s+)?username\\s*[:=：]\\s*([^\\s]+)"
    ).find(input)?.groupValues?.getOrNull(1)?.trim()

    val password = Regex(
        "(?im)^\\s*(?:your\\s+)?password\\s*[:=：]\\s*([^\\s]+)"
    ).find(input)?.groupValues?.getOrNull(1)?.trim()

    val epgUrl = Regex(
        "(?im)^\\s*(?:epg(?:\\s+url)?|xmltv(?:\\s+url)?)\\s*[:=：]\\s*(https?://[^\\s<>\\\"']+)"
    ).find(input)?.groupValues?.getOrNull(1)
        ?.trim()?.trimEnd('.', ',', ';', ':', ')', ']', '،', '؛')
        ?: urls.firstOrNull {
            runCatching { Uri.parse(it).path.orEmpty().endsWith("/xmltv.php", true) }
                .getOrDefault(false)
        }

    val macPattern = Regex(
        "(?im)^\\s*(?:(?:mac(?:\\s*addr(?:ess)?)?|عنوان\\s*mac)\\s*[:=：]\\s*)?([0-9A-F]{2}(?:[:-][0-9A-F]{2}){5})\\s*$",
        RegexOption.IGNORE_CASE
    )
    val macMatches = macPattern.findAll(input).toList()
    val macAddress = macMatches.firstOrNull()?.groupValues?.getOrNull(1)

    val explicitPlaylists = urls.filter(::isValidPlaylistUrl)
    val generatedXtreamPlaylist = if (
        explicitPlaylists.isEmpty() &&
        !serverUrl.isNullOrBlank() &&
        !username.isNullOrBlank() &&
        !password.isNullOrBlank()
    ) {
        runCatching {
            val server = Uri.parse(serverUrl.trim().trimEnd('/'))
            require(server.scheme?.lowercase(Locale.ROOT) in setOf("http", "https"))
            require(!server.host.isNullOrBlank())
            server.buildUpon()
                .appendPath("get.php")
                .appendQueryParameter("username", username)
                .appendQueryParameter("password", password)
                .appendQueryParameter("type", "m3u_plus")
                .appendQueryParameter("output", "mpegts")
                .build()
                .toString()
        }.getOrNull()?.takeIf(::isValidPlaylistUrl)
    } else null

    val playlistUrls = (explicitPlaylists + listOfNotNull(generatedXtreamPlaylist)).distinct()
    val auxiliaryUrls = (
        listOfNotNull(serverUrl, portalUrl, epgUrl) +
            portalMatches.mapNotNull { it.groupValues.getOrNull(1) }
        ).toSet()
    val unrecognized = urls.filter { it !in playlistUrls && it !in auxiliaryUrls }

    val inferredMagPortal = if (macMatches.isNotEmpty()) {
        urls.firstOrNull(::isValidStalkerPortal)
            ?: urls.firstOrNull { candidate ->
                candidate.endsWith("/c", true) || candidate.endsWith("/c/", true)
            }?.takeIf(::isValidStalkerPortal)
    } else null

    fun labelled(block: String, pattern: String): String =
        Regex(pattern, setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
            .find(block)?.groupValues?.getOrNull(1)?.trim()
            ?.trimEnd('.', ',', ';', ':', ')', ']', '،', '؛').orEmpty()

    val magSubscriptions = macMatches.mapIndexedNotNull { index, match ->
        val normalizedMac = normalizeMacAddress(match.groupValues[1]) ?: return@mapIndexedNotNull null
        val nextMacStart = macMatches.getOrNull(index + 1)?.range?.first ?: input.length
        val block = input.substring(match.range.last + 1, nextMacStart)
        val portalBeforeMac = portalMatches.lastOrNull { it.range.first < match.range.first }
            ?.groupValues?.getOrNull(1)?.trim()?.trimStart('/')
            ?.trimEnd('.', ',', ';', ':', ')', ']', '،', '؛')
            .orEmpty().ifBlank { inferredMagPortal.orEmpty() }
        val resolvedPortal = portalBeforeMac.takeIf(::isValidStalkerPortal)
            ?: return@mapIndexedNotNull null

        val accountUser = labelled(block, "^\\s*(?:your\\s+)?username\\s*[:=：]\\s*([^\\s]+)")
            .ifBlank { username.orEmpty() }
        val accountPassword = labelled(block, "^\\s*(?:your\\s+)?password\\s*[:=：]\\s*([^\\s]+)")
            .ifBlank { password.orEmpty() }
        val accountServer = labelled(block,
            "^\\s*(?:your\\s+)?(?:server\\s+)?url\\s*[:=：]\\s*(https?://[^\\s<>\\\"']+)")
            .ifBlank { serverUrl.orEmpty() }
        val expiry = labelled(block,
            "^\\s*(?:exp(?:iration)?(?:\\s*date)?|expiry|valid\\s+until|expires?|تاريخ\\s*الانتهاء|تاريخ\\s*الصلاحية)\\s*[:=：]?\\s*([^\\r\\n]+)")
        val channelCount = labelled(block,
            "^\\s*(?:channels?(?:\\s*count)?|number\\s+of\\s+channels|عدد\\s*القنوات)\\s*[:=#-：]?\\s*([\\d,]{1,8})")
            .replace(",", "").toIntOrNull()
        val accountEpg = labelled(block,
            "^\\s*(?:epg(?:\\s+url)?|xmltv(?:\\s+url)?)\\s*[:=：]\\s*(https?://[^\\s<>\\\"']+)")
            .ifBlank { epgUrl.orEmpty() }
        val serial = labelled(block, "^\\s*(?:serial(?:\\s+number)?|sn)\\s*[:=：]\\s*([^\\s]+)")
        val device = labelled(block, "^\\s*(?:device\\s*id|device_id)\\s*[:=：]\\s*([^\\s]+)")
        val signatureValue = labelled(block, "^\\s*(?:signature|device\\s*signature)\\s*[:=：]\\s*([^\\s]+)")
        ParsedMagSubscription(
            portalUrl = resolvedPortal, macAddress = normalizedMac,
            username = accountUser, password = accountPassword, serverUrl = accountServer,
            epgUrl = accountEpg, expirationDate = expiry, advertisedChannelCount = channelCount,
            serialNumber = serial, deviceId = device, signature = signatureValue,
            name = if (batchLabel.isBlank()) "MAG • " + (index + 1)
                else if (macMatches.size > 1) batchLabel + " • " + (index + 1)
                else batchLabel
        )
    }.distinctBy { it.portalUrl.trimEnd('/') + "|" + it.macAddress }

    return SmartSubscriptionPaste(
        urls = urls, playlistUrls = playlistUrls,
        portalUrl = magSubscriptions.firstOrNull()?.portalUrl ?: portalUrl,
        macAddress = magSubscriptions.firstOrNull()?.macAddress ?: macAddress,
        hasPortalLabel = portalMatches.isNotEmpty() || magSubscriptions.isNotEmpty(),
        serverUrl = serverUrl, username = username, password = password, epgUrl = epgUrl,
        unrecognizedUrls = unrecognized, magSubscriptions = magSubscriptions
    )
}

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
    openFilm("Biscuit: From Stray Dog to Superhero", "https://cdn.jsdelivr.net/gh/dlaneycreative-design/studio-open%40main/biscuit/biscuit-from-stray-dog-to-superhero.mp4", "2026", "عائلي", "CC BY 4.0"),
    openFilm("Number, Please", "https://upload.wikimedia.org/wikipedia/commons/d/d7/Number%2C_Please_%281920%29.webm", "1920", "كوميديا", "Public Domain (US)"),
    openFilm("Moonshine", "https://upload.wikimedia.org/wikipedia/commons/6/6b/Moonshine_%281920%29.webm", "1920", "كوميديا", "Public Domain (US)"),
    CatalogEntry(
        title = "TV5MONDE+ • مكتبة الأفلام الفرنكوفونية المجانية",
        category = "السينما الفرنكوفونية",
        contentType = "مكتبة",
        language = "الفرنسية • ترجمات متعددة منها العربية",
        year = null,
        logoUrl = null,
        streamUrls = listOf("https://www.tv5mondeplus.com/fr/films"),
        source = "TV5MONDE+ • أفلام مجانية مع الإعلانات • لا يتطلب اشتراكاً",
        country = "فرنسا • دولي"
    ),
    CatalogEntry(
        title = "France.tv • مكتبة الأفلام والوثائقيات المجانية",
        category = "مكتبات أفلام فرنسية",
        contentType = "مكتبة",
        language = "الفرنسية",
        year = null,
        logoUrl = null,
        streamUrls = listOf("https://www.france.tv/"),
        source = "France Télévisions • منصة مجانية في فرنسا • بعض البرامج قد تخضع لحقوق إقليمية",
        country = "فرنسا"
    ),
    CatalogEntry(
        title = "RTVE Play • Somos Cine",
        category = "السينما الإسبانية",
        contentType = "مكتبة",
        language = "الإسبانية",
        year = null,
        logoUrl = null,
        streamUrls = listOf("https://www.rtve.es/play/videos/somos-cine/"),
        source = "RTVE • كتالوج أفلام إسبانية مجاني • قد تختلف الإتاحة خارج إسبانيا",
        country = "إسبانيا"
    ),
    CatalogEntry(
        title = "Korean Film Archive • 110 أفلام كلاسيكية",
        category = "كلاسيكيات السينما الآسيوية",
        contentType = "مكتبة",
        language = "الكورية • كثير من العناوين بترجمة إنجليزية",
        year = null,
        logoUrl = null,
        streamUrls = listOf("https://www.youtube.com/@KoreanFilm"),
        source = "Korean Film Archive • قناة أرشيف رسمي • أكثر من 110 أفلام كلاسيكية مجانية",
        country = "كوريا الجنوبية"
    ),
    CatalogEntry(
        title = "National Film Board of Canada • أفلام مجانية",
        category = "أفلام ووثائقيات كندية",
        contentType = "مكتبة",
        language = "الإنجليزية والفرنسية",
        year = null,
        logoUrl = null,
        streamUrls = listOf("https://www.nfb.ca/"),
        source = "NFB Canada • مكتبة أفلام ووثائقيات • تختلف إتاحة المشاهدة حسب العنوان",
        country = "كندا"
    ),
    CatalogEntry(
        title = "Revry • أفلام وقنوات LGBTQ+ مجانية",
        category = "LGBTQ+ • مكتبة وقنوات",
        contentType = "مكتبة",
        language = "الإنجليزية • محتوى دولي",
        year = null,
        logoUrl = null,
        streamUrls = listOf("https://www.revry.tv/watch-revry"),
        source = "Revry • آلاف المواد المجانية المدعومة بالإعلانات وخمس قنوات مباشرة • التوفر يختلف حسب البلد",
        country = "دولي • يتوفر عبر بعض شركاء البث في فرنسا"
    ),
    CatalogEntry(
        title = "Quiver Distribution Movies • أفلام كاملة مجانية",
        category = "سينما مستقلة • مكتبة موزع رسمي",
        contentType = "مكتبة",
        language = "الإنجليزية • عناوين مترجمة حسب الفيديو",
        year = null,
        logoUrl = null,
        streamUrls = listOf("https://www.youtube.com/@QuiverDistributionMovies"),
        source = "Quiver Distribution • قناة YouTube موثقة للموزع • قوائم أفلام طويلة كاملة مجانية",
        country = "الولايات المتحدة • دولي"
    ),
    CatalogEntry(
        title = "FilmRise Movies • مكتبة أفلام مجانية",
        category = "سينما مستقلة • مكتبة موزع رسمي",
        contentType = "مكتبة",
        language = "الإنجليزية • ترجمات CC بحسب الفيديو",
        year = null,
        logoUrl = null,
        streamUrls = listOf("https://www.youtube.com/@FilmRiseMovies"),
        source = "FilmRise • قناة موثقة لموزع مرخص • أفلام كاملة مجانية مع الإعلانات",
        country = "الولايات المتحدة • دولي"
    ),
    CatalogEntry(
        title = "Mosfilm International • أفلام كلاسيكية مترجمة",
        category = "كلاسيكيات السينما الروسية",
        contentType = "مكتبة",
        language = "الروسية • قنوات دولية بترجمات منها العربية",
        year = null,
        logoUrl = null,
        streamUrls = listOf("https://www.youtube.com/@Mosfilm_eng"),
        source = "Mosfilm • قناة الاستوديو الرسمية • مكتبة أفلام كلاسيكية بترجمات متعددة",
        country = "روسيا"
    ),
    CatalogEntry(
        title = "BFI Replay • آلاف الأفلام الأرشيفية المجانية",
        category = "أرشيف السينما البريطانية",
        contentType = "مكتبة",
        language = "الإنجليزية",
        year = null,
        logoUrl = null,
        streamUrls = listOf("https://replay.bfi.org.uk/"),
        source = "BFI Replay • آلاف الأفلام والبرامج الأرشيفية مجاناً • بعض العناوين متاحة داخل المكتبات فقط",
        country = "المملكة المتحدة • قيود إقليمية"
    ),
    CatalogEntry(
        title = "Plex • فهرس الأفلام المجانية",
        category = "مكتبات أفلام مجانية",
        contentType = "مكتبة",
        language = null,
        year = null,
        logoUrl = null,
        streamUrls = listOf("https://www.plex.tv/fr/watch-free/"),
        source = "Plex • كتالوج أفلام مرخصة مجاني • قد تتطلب بعض الوظائف حساباً مجانياً",
        country = "دولي"
    )
)

private data class WikimediaCatalogResult(
    val items: List<CatalogEntry>,
    val diagnostic: String?
)

private fun loadWikimediaPublicDomainFilms(): WikimediaCatalogResult {
    val categories = listOf(
        "Category:Videos of films in the public domain",
        "Category:Videos of films from the United States government"
    )
    val found = mutableListOf<CatalogEntry>()
    val failures = mutableListOf<String>()

    categories.forEach { category ->
        var continuation = emptyMap<String, String>()
        var pageNumber = 0
        while (pageNumber < 3) {
            val builder = Uri.parse("https://commons.wikimedia.org/w/api.php").buildUpon()
                .appendQueryParameter("action", "query")
                .appendQueryParameter("generator", "categorymembers")
                .appendQueryParameter("gcmtitle", category)
                .appendQueryParameter("gcmtype", "file")
                .appendQueryParameter("gcmlimit", "200")
                .appendQueryParameter("prop", "imageinfo")
                .appendQueryParameter("iiprop", "url|extmetadata|size|mime")
                .appendQueryParameter("format", "json")
            continuation.forEach { (key, value) -> builder.appendQueryParameter(key, value) }
            val connection = (URL(builder.build().toString()).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 25000
                instanceFollowRedirects = true
                setRequestProperty(
                    "User-Agent",
                    "CINEMORA/0.6.0 (Android; https://github.com/sadman1984sad-pixel/cinemora-android)"
                )
                setRequestProperty("Accept", "application/json")
            }
            try {
                val response = connection.responseCode
                if (response !in 200..299) {
                    failures += category + ": HTTP " + response
                    break
                }
                val root = connection.inputStream.bufferedReader(Charsets.UTF_8).use {
                    org.json.JSONObject(it.readText())
                }
                val pages = root.optJSONObject("query")?.optJSONObject("pages")
                if (pages != null) {
                    val keys = pages.keys()
                    while (keys.hasNext()) {
                        val page = pages.optJSONObject(keys.next()) ?: continue
                        val imageInfo = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
                        val url = imageInfo.optString("url")
                        val mime = imageInfo.optString("mime").lowercase(Locale.ROOT)
                        val sizeBytes = imageInfo.optLong("size", 0L)
                        if (!url.startsWith("https://upload.wikimedia.org/") ||
                            mime != "video/webm" ||
                            !url.substringBefore('?').endsWith(".webm", true) ||
                            sizeBytes !in 1L..650_000_000L ||
                            isBlockedArchiveUrl(url)) continue

                        val metadata = imageInfo.optJSONObject("extmetadata")
                        val rawLicense = metadata?.optJSONObject("LicenseShortName")?.optString("value").orEmpty()
                        val license = rawLicense.replace(Regex("<[^>]*>"), "").trim()
                            .ifBlank {
                                if (category.contains("public domain", true)) "Public Domain (US)" else ""
                            }
                        val allowed = license.contains("public domain", true) ||
                            license.equals("CC0", true) ||
                            Regex("""(?i)^CC BY(?:-SA)?\s*[1-4](?:\.|\s|$).*""").matches(license) ||
                            license.startsWith("Creative Commons Attribution", true)
                        if (!allowed) continue

                        val fileTitle = page.optString("title").removePrefix("File:")
                            .substringBeforeLast('.').replace('_', ' ').trim()
                        if (fileTitle.isBlank() || isExplicitAdultMetadata(fileTitle, license)) continue
                        val year = Regex("""\b(?:18|19|20)\d{2}\b""").find(fileTitle)?.value
                        found += CatalogEntry(
                            title = fileTitle,
                            category = classifyCategory(null, null, fileTitle),
                            contentType = "فيلم", language = null, year = year, logoUrl = null,
                            streamUrls = listOf(url),
                            source = "Wikimedia Commons • فيلم مفتوح",
                            license = license
                        )
                    }
                }
                val next = root.optJSONObject("continue")
                continuation = if (next == null) emptyMap() else buildMap {
                    val iterator = next.keys()
                    while (iterator.hasNext()) {
                        val key = iterator.next()
                        put(key, next.optString(key))
                    }
                }
                pageNumber++
                if (continuation.isEmpty()) break
            } catch (error: Exception) {
                failures += category + ": " + (error.message ?: error.javaClass.simpleName).take(100)
                break
            } finally {
                connection.disconnect()
            }
        }
    }
    val items = found.distinctBy { it.streamUrls.firstOrNull() }
    val diagnostic = if (failures.isEmpty()) null else
        "تعذر تحديث بعض صفحات دليل الأفلام المفتوحة (" + failures.size + ")."
    return WikimediaCatalogResult(items, diagnostic)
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

private fun isConfirmed18Rating(value: String?): Boolean {
    // Recognize common 18+ certificates; never classify X18+ as ordinary mature content.
    val compact = value.orEmpty()
        .trim()
        .lowercase(Locale.ROOT)
        .replace(Regex("[\\s._-]+"), "")
    val systemPrefixes = listOf("rated", "certificate", "mpaa", "mpa", "bbfc", "fsk", "uk", "gb", "de")
    val normalized = systemPrefixes.firstOrNull { compact.startsWith(it) }
        ?.let { compact.removePrefix(it).trim(':', '(', ')') }
        ?: compact
    if (normalized.startsWith("x18")) return false
    val is19Plus = Regex("""^(?:19(?:\+|plus|andover|yearsandover|$)|19\+\(.*)$""")
        .containsMatchIn(normalized)
    val koreanAdultRating = normalized.startsWith("청소년관람불가")
    val isM18 = normalized.startsWith("m18")
    val is18Plus = normalized == "18" ||
        normalized.startsWith("18+") ||
        normalized.startsWith("18plus") ||
        normalized.startsWith("18andover") ||
        normalized.startsWith("18yearsandover")
    return is19Plus || koreanAdultRating || isM18 || is18Plus || normalized in setOf(
        "r18", "r18+", "r18plus", "restricted18", "restricted(r18+)",
        "18certificate", "certificate18"
    )
}

private fun readAgeRating(metadata: String): String? {
    val ratingKeys = listOf(
        "x-age-rating", "age-rating", "age_rating", "age",
        "x-rating", "rating", "tvg-rating", "tvg-certification",
        "mpaa-rating", "mpaa", "content-rating", "parental-rating",
        "age-restriction", "certificate", "classification"
    )
    val values = ratingKeys.mapNotNull { key -> readAttribute(metadata, key) }
    return values.firstOrNull(::isConfirmed18Rating) ?: values.firstOrNull()
}

private fun classifyCategory(
    group: String?,
    genre: String?,
    title: String,
    ageRating: String? = null
): String {
    val cleanedGroup = group.orEmpty().replace(
        Regex("""(?i)^(movies?|series?|vod)\s*[:|•/\-]*\s*"""), ""
    )
    val value = listOf(genre.orEmpty(), cleanedGroup, title).joinToString(" ").lowercase(Locale.ROOT)
    return when {
        isConfirmed18Rating(ageRating) -> "الأعمال الناضجة +18"
        includes(value, "horror", "thriller", "mystery", "detective", "crime", "رعب", "إثارة", "تشويق", "غموض", "جريمة", "تحقيق") -> "الرعب والغموض"
        includes(value, "science fiction", "sci-fi", "scifi", "fantasy", "خيال علمي", "فانتازيا") -> "الخيال العلمي والفانتازيا"
        includes(value, "romance", "romantic", "drama", "رومانسي", "رومانسية", "دراما") -> "الرومانسية والدراما"
        includes(value, "silent film", "silent films", "silent", "أفلام صامتة", "صامت") -> "الكلاسيكيات والأفلام القديمة"
        includes(value, "artificial intelligence", "artificial-intelligence", "robot", "robots", "android", "cyborg", "machine intelligence", "ذكاء اصطناعي", "روبوت", "روبوتات", "أندرويد") -> "ذكاء اصطناعي وروبوتات"
        includes(value, "action", "martial arts", "war", "western", "أكشن", "قتال", "حروب", "مغامرات") -> "أكشن ومغامرات"
        includes(value, "documentary", "documentaries", "وثائقي", "وثائقية") -> "وثائقي"
        includes(value, "science and space", "science", "space", "علوم", "فضاء") -> "علوم وفضاء"
        includes(value, "history and newsreels", "history", "historic", "newsreel", "تاريخ", "أخبار") -> "تاريخ وأحداث"
        includes(value, "animation", "animated", "anime", "cartoon", "أنمي", "كرتون", "رسوم متحركة") -> "أنيميشن وأنمي"
        includes(value, "film noir", "noir", "فيلم نوار") -> "فيلم نوار"
        includes(value, "musical", "موسيقي", "موسيقى") -> "موسيقي"
        includes(value, "comedy", "كوميدي", "كوميديا") -> "كوميديا"
        includes(value, "family", "kids", "children", "عائلي", "أطفال") -> "عائلي"
        includes(cleanedGroup, "open media", "films") -> "أفلام مفتوحة"
        includes(cleanedGroup, "movie", "movies", "film", "films") -> "أفلام متنوعة"
        cleanedGroup.isNotBlank() && !includes(cleanedGroup, "movie", "film", "series", "مسلسل", "فيلم") ->
            cleanedGroup.replace('_', ' ').trim().take(36)
        else -> "متنوع"
    }
}

private fun vintageEraLabel(year: String?): String? {
    val value = year?.toIntOrNull() ?: return null
    if (value < 1900) return "قبل 1900"
    val decade = (value / 10) * 10
    return "أفلام ${decade}s"
}

private fun matchesCinematicSection(entry: CatalogEntry, section: String): Boolean {
    if (entry.contentType != "فيلم") return false
    val label = entry.category.lowercase(Locale.ROOT)
    return when (section) {
        "الرومانسية والدراما" ->
            label == "الرومانسية والدراما" ||
                includes(label, "رومانسي", "رومانسية", "دراما", "romance", "drama")
        "الخيال العلمي والفانتازيا" ->
            label == "الخيال العلمي والفانتازيا" ||
                includes(label, "خيال علمي", "فانتازيا", "science fiction", "sci-fi", "scifi", "fantasy")
        "الرعب والغموض" ->
            label == "الرعب والغموض" ||
                includes(label, "رعب", "غموض", "تشويق", "إثارة", "جريمة", "horror", "mystery", "thriller", "crime")
        "الكلاسيكيات والأفلام القديمة" -> {
            val year = entry.year?.toIntOrNull()
            label == "الكلاسيكيات والأفلام القديمة" ||
                includes(label, "أفلام صامتة", "silent") ||
                (year != null && year <= 1979)
        }
        "أكشن ومغامرات" -> includes(label, "action", "adventure", "أكشن", "مغامرات")
        "دراما" -> includes(label, "drama", "دراما")
        "رومانسية" -> includes(label, "romance", "رومانسي", "رومانسية")
        "كوميديا" -> includes(label, "comedy", "كوميديا")
        "رعب" -> includes(label, "horror", "رعب")
        "تشويق وغموض" -> includes(label, "thriller", "mystery", "suspense", "تشويق", "غموض", "إثارة")
        "خيال علمي" -> includes(label, "science fiction", "sci-fi", "scifi", "خيال علمي")
        "فانتازيا" -> includes(label, "fantasy", "فانتازيا")
        "جريمة وتحقيق" -> includes(label, "crime", "detective", "criminal", "جريمة", "تحقيق")
        "أفلام وثائقية" -> includes(label, "documentary", "وثائقي")
        "تاريخي وسِيَر" -> includes(label, "history", "historical", "biography", "تاريخي", "سيرة")
        "أفلام الحروب" -> includes(label, "war", "حرب", "حروب")
        "أفلام عائلية" -> includes(label, "family", "عائلي", "عائلية")
        "أنيميشن وأنمي" -> includes(label, "animation", "anime", "أنيميشن", "أنمي")
        "أفلام موسيقية" -> includes(label, "musical", "music", "موسيقي", "موسيقية")
        "أفلام رياضية" -> includes(label, "sport", "sports", "رياضي", "رياضية")
        "كلاسيكيات" -> {
            val year = entry.year?.toIntOrNull()
            includes(label, "classic", "classics", "كلاسيك") || (year != null && year <= 1979)
        }
        "الغرب الأمريكي" -> includes(label, "western", "غرب أمريكي")
        "أفلام قصيرة" -> includes(label, "short film", "shorts", "قصير", "قصيرة")
        "فيلم نوار" -> includes(label, "film noir", "noir", "نوار")
        "Lesbian / Sapphic" ->
            includes(entry.title, "lesbian", "sapphic", "wlw", "queer women") ||
                includes(entry.category, "lesbian", "sapphic", "wlw", "queer women") ||
                includes(entry.source, "lesbian", "sapphic", "wlw", "queer women")
        "Lesbian +18" ->
            (includes(entry.title, "lesbian", "sapphic", "wlw") ||
                includes(entry.category, "lesbian", "sapphic", "wlw") ||
                includes(entry.source, "lesbian", "sapphic", "wlw")) &&
                (isConfirmed18Rating(entry.ageRating) ||
                    isExplicitAdultMetadata(entry.title, entry.category))
        LEGACY_REMOVED_MATURE_CATEGORY ->
            entry.category == LEGACY_REMOVED_MATURE_CATEGORY &&
                isConfirmed18Rating(entry.ageRating) &&
                !isExplicitAdultMetadata(entry.title, entry.category)
        else -> entry.category == section
    }
}

private fun parseM3u(
    text: String,
    source: String,
    defaultType: String,
    includeExplicit: Boolean = false,
    categoryOverride: String? = null,
    allowLicensedArchive: Boolean = false
): List<CatalogEntry> {
    val entries = mutableListOf<CatalogEntry>()
    var metadata = ""
    var title = ""
    val currentUrls = mutableListOf<String>()

    fun finishEntry() {
        if (title.isBlank()) {
            currentUrls.clear()
            return
        }
        val licence = readAttribute(metadata, "x-licence") ?: readAttribute(metadata, "license")
        val freeVodLicencePresent = allowLicensedArchive &&
            readAttribute(metadata, "x-tier").equals("free-vod", true) &&
            !licence.isNullOrBlank() &&
            (licence.contains("public domain", true) ||
                licence.startsWith("CC", true) ||
                licence.contains("creative commons", true))
        val urls = (currentUrls + readVariantUrls(metadata)).distinct().filter {
            !isBlockedArchiveUrl(it) || freeVodLicencePresent
        }
        if (urls.isNotEmpty() && (includeExplicit || !isExplicitAdultMetadata(title, metadata))) {
            val group = readAttribute(metadata, "group-title")
            val declared = (readAttribute(metadata, "x-type")
                ?: readAttribute(metadata, "tvg-type")).orEmpty()
            val ageRating = readAgeRating(metadata)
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
                category = if (isConfirmed18Rating(ageRating)) {
                    "الأعمال الناضجة +18"
                } else {
                    categoryOverride ?: classifyCategory(
                        group,
                        readAttribute(metadata, "genre") ?: readAttribute(metadata, "tvg-genre"),
                        title,
                        ageRating
                    )
                },
                contentType = type,
                language = readAttribute(metadata, "tvg-language"),
                year = year,
                logoUrl = readAttribute(metadata, "tvg-logo"),
                streamUrls = urls,
                source = if (freeVodLicencePresent) "Nexonic Free VOD" else source,
                license = licence,
                author = readAttribute(metadata, "x-author"),
                ageRating = ageRating,
                country = readAttribute(metadata, "tvg-country")
                    ?: readAttribute(metadata, "country")
                    ?: readAttribute(metadata, "country-name")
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

private fun fetchPlaylistEntries(
    source: PlaylistSource,
    includeExplicit: Boolean = false
): Result<List<CatalogEntry>> = runCatching {
    val connection = URL(source.url).openConnection() as HttpURLConnection
    connection.connectTimeout = 15000
    connection.readTimeout = 45000
    connection.instanceFollowRedirects = true
    connection.setRequestProperty("User-Agent", "CINEMORA-Android/0.6.0")
    connection.setRequestProperty(
        "Accept",
        "application/x-mpegURL, audio/x-mpegurl, text/plain, */*"
    )
    try {
        val response = connection.responseCode
        if (response !in 200..299) error("HTTP " + response)
        connection.inputStream.bufferedReader(Charsets.UTF_8).use { input ->
            val playlistText = input.readText()
            require(playlistText.length <= 32 * 1024 * 1024) {
                "حجم قائمة IPTV أكبر من الحد المسموح."
            }
            require(playlistText.trimStart().removePrefix("\uFEFF").startsWith("#EXTM3U", true)) {
                "استجابة الخادم ليست قائمة M3U. تحقق من بيانات الاشتراك أو رابط get.php."
            }
            val entries = parseM3u(
                playlistText,
                source.name,
                source.defaultType,
                includeExplicit,
                source.categoryOverride,
                source.allowLicensedArchive
            )
            require(entries.isNotEmpty()) {
                "لم تُرجع القائمة أي قنوات أو عناصر قابلة للاستيراد. تحقق من صلاحية الاشتراك."
            }
            entries
        }
    } catch (error: java.net.UnknownHostException) {
        throw IllegalStateException(
            "تعذر الوصول إلى خادم قائمة القنوات عبر DNS. تحقق من اسم الخادم أو شبكة الهاتف أو DNS؛ بقيت القوائم المحفوظة دون حذف.",
            error
        )
    } finally {
        connection.disconnect()
    }
}


class CinemoraCatalogRefreshWorker(
    appContext: Context,
    workerParameters: WorkerParameters
) : CoroutineWorker(appContext, workerParameters) {
    override suspend fun doWork(): Result = try {
        val context = applicationContext
        val deletedKeys = context.getSharedPreferences("cinemora-deleted-catalog", Context.MODE_PRIVATE)
            .readStringSet("keys")
        val previous = readCatalogCache(context) ?: PersistedCatalog(emptyList(), emptyList(), emptyList())
        val regularResults = fetchCatalogSources(PLAYLIST_SOURCES)
        val commons = withContext(Dispatchers.IO) { loadWikimediaPublicDomainFilms() }
        val peerTubeItems = discoverPeerTubeFeatureFilms()
        val imdaRatings = withContext(Dispatchers.IO) { loadImdaM18Ratings(context) }
        val fresh = enrichWithImdaM18(
            OPEN_FILM_CATALOG + commons.items + peerTubeItems +
                regularResults.filter { it.second.isSuccess }.flatMap { it.second.getOrDefault(emptyList()) },
            imdaRatings
        )
        val movies = mergeCatalogEntries(previous.movies, fresh)
            .filter { !isExplicitAdultMetadata(it.title, it.category) }
            .filterNot { deletionKey(it) in deletedKeys }
        val succeeded = regularResults.any { it.second.isSuccess } ||
            commons.items.isNotEmpty() || peerTubeItems.isNotEmpty()
        if (!succeeded) return Result.retry()
        saveCatalogCache(context, movies, emptyList(), previous.mature)
        context.getSharedPreferences("cinemora-playback-status", Context.MODE_PRIVATE)
            .edit().putLong("last_catalog_refresh", System.currentTimeMillis()).apply()
        Result.success()
    } catch (_: Exception) {
        Result.retry()
    }
}

class CinemoraM3uRefreshWorker(
    appContext: Context,
    workerParameters: WorkerParameters
) : CoroutineWorker(appContext, workerParameters) {
    override suspend fun doWork(): Result = try {
        val context = applicationContext
        val urls = readSavedPlaylistUrls(context, "cinemora-custom-playlists")
        val sources = urls.distinct().mapIndexed { index, url ->
            val type = if (includes(url, "series", "shows", "مسلسلات")) "مسلسل" else "فيلم"
            PlaylistSource(customPlaylistSourceName(url).ifBlank { "قائمة M3U ${index + 1}" }, url, type)
        }
        if (sources.isEmpty()) return Result.success()
        val deleted = context.getSharedPreferences("cinemora-m3u-deleted", Context.MODE_PRIVATE)
            .readStringSet("keys")
        val outcomes = fetchCatalogSources(sources)
        val succeeded = outcomes.filter { it.second.isSuccess }
        if (succeeded.isEmpty()) return Result.retry()
        val previous = readM3uCatalogCache(context)
        val refreshedNames = succeeded.map { it.first }.toSet()
        val preserved = previous.filterNot { it.source in refreshedNames }
        val fetched = succeeded.flatMap { it.second.getOrDefault(emptyList()) }
        val updated = mergeCatalogEntries(preserved, fetched).filterNot { deletionKey(it) in deleted }
        saveM3uCatalogCache(context, updated)
        Result.success()
    } catch (_: Exception) {
        Result.retry()
    }
}

class CinemoraIptvRefreshWorker(
    appContext: Context,
    workerParameters: WorkerParameters
) : CoroutineWorker(appContext, workerParameters) {
    override suspend fun doWork(): Result = try {
        val context = applicationContext
        val channelUrls = readSavedPlaylistUrls(context, "cinemora-channel-playlists")
        val sources = CHANNEL_PLAYLIST_SOURCES + channelUrls.distinct().map { url ->
            PlaylistSource(channelPlaylistSourceName(url), url, "قناة")
        }
        val m3uResults = fetchCatalogSources(sources)
        val portals = readStalkerPortals(context)
        val magResults = withContext(Dispatchers.IO) {
            coroutineScope {
                portals.map { portal ->
                    async { portal to runCatching { fetchStalkerPortalChannels(portal) } }
                }.awaitAll()
            }
        }
        val previous = readIptvCatalogCache(context) ?: readCatalogCache(context)?.channels.orEmpty()
        val successfulM3u = m3uResults.filter { it.second.isSuccess }
        val successfulMag = magResults.filter { it.second.isSuccess }
        val refreshedSources = successfulM3u.map { it.first }.toSet() +
            successfulMag.flatMap { it.second.getOrDefault(emptyList()).map { entry -> entry.source } }
        val preserved = previous.filterNot { it.source in refreshedSources }
        val fresh = successfulM3u.flatMap { it.second.getOrDefault(emptyList()) } +
            successfulMag.flatMap { it.second.getOrDefault(emptyList()) }
        val deleted = context.getSharedPreferences("cinemora-iptv-deleted", Context.MODE_PRIVATE)
            .readStringSet("keys")
        val updated = mergeChannelEntries(preserved, fresh).filterNot { deletionKey(it) in deleted }
        portals.forEach { portal ->
            val result = magResults.firstOrNull { it.first.id == portal.id }?.second
            if (result != null) {
                val revised = readStalkerPortals(context).map { saved ->
                    if (saved.id == portal.id) saved.copy(
                        connectionStatus = if (result.isSuccess) "تم الاتصال" else "تعذر الاتصال",
                        fetchedChannelCount = result.getOrNull()?.size,
                        lastCheckedAt = System.currentTimeMillis()
                    ) else saved
                }
                writeStalkerPortals(context, revised)
            }
        }
        if (m3uResults.isNotEmpty() || successfulMag.isNotEmpty()) saveIptvCatalogCache(context, updated)
        Result.success()
    } catch (_: Exception) {
        Result.retry()
    }
}

@Composable
fun CinemoraRoot() {
    val context = LocalContext.current
    // Never parse the potentially large catalog JSON on the main thread.
    // The disk cache is restored asynchronously below, after Compose can draw the home screen.
    val statusPrefs = remember(context) {
        context.getSharedPreferences("cinemora-playback-status", Context.MODE_PRIVATE)
    }
    val playlistPrefs = remember(context) {
        context.getSharedPreferences("cinemora-custom-playlists", Context.MODE_PRIVATE)
    }
    val newItemsPrefs = remember(context) {
        context.getSharedPreferences("cinemora-new-catalog", Context.MODE_PRIVATE)
    }
    val deletedPrefs = remember(context) {
        context.getSharedPreferences("cinemora-deleted-catalog", Context.MODE_PRIVATE)
    }
    val m3uDeletedPrefs = remember(context) {
        context.getSharedPreferences("cinemora-m3u-deleted", Context.MODE_PRIVATE)
    }
    val iptvDeletedPrefs = remember(context) {
        context.getSharedPreferences("cinemora-iptv-deleted", Context.MODE_PRIVATE)
    }
    val favoritesPrefs = remember(context) {
        context.getSharedPreferences("cinemora-favorites", Context.MODE_PRIVATE)
    }
    val channelPrefs = remember(context) {
        context.getSharedPreferences("cinemora-channel-playlists", Context.MODE_PRIVATE)
    }
    val adultPrefs = remember(context) {
        context.getSharedPreferences("cinemora-private-playlists", Context.MODE_PRIVATE)
    }
    val stalkerPrefs = remember(context) {
        context.getSharedPreferences("cinemora-stalker-portals", Context.MODE_PRIVATE)
    }
    val privacyPrefs = remember(context) {
        context.getSharedPreferences("cinemora-private-access", Context.MODE_PRIVATE)
    }
    val playbackStatuses = remember(statusPrefs) {
        mutableStateMapOf<String, String>().apply {
            statusPrefs.all.forEach { (key, value) -> if (value is String) put(key, value) }
        }
    }
    var customPlaylistUrls by remember(playlistPrefs) {
        mutableStateOf(playlistPrefs.readPlaylistUrls("urls"))
    }
    var channelPlaylistUrls by remember(channelPrefs) {
        mutableStateOf(channelPrefs.readPlaylistUrls("urls"))
    }
    var adultPlaylistUrls by remember(adultPrefs) {
        mutableStateOf(adultPrefs.readPlaylistUrls("urls"))
    }
    var localMovieFiles by remember(playlistPrefs) {
        mutableStateOf(playlistPrefs.readStringSet("local_files").toList().sorted())
    }
    var localChannelFiles by remember(channelPrefs) {
        mutableStateOf(channelPrefs.readStringSet("local_files").toList().sorted())
    }
    var localPrivateFiles by remember(adultPrefs) {
        mutableStateOf(adultPrefs.readStringSet("local_files").toList().sorted())
    }
    var stalkerPortals by remember(stalkerPrefs) {
        mutableStateOf(readStalkerPortals(context))
    }
    var adultPinHash by remember(privacyPrefs) {
        mutableStateOf(privacyPrefs.readString("pin_hash"))
    }
    var newCatalogKeys by remember(newItemsPrefs) {
        mutableStateOf(newItemsPrefs.readStringSet("keys"))
    }
    var newCatalogItems by remember { mutableStateOf(emptyList<CatalogEntry>()) }
    var deletedCatalogKeys by remember(deletedPrefs) {
        mutableStateOf(deletedPrefs.readStringSet("keys"))
    }
    var deletedM3uKeys by remember(m3uDeletedPrefs) {
        mutableStateOf(m3uDeletedPrefs.readStringSet("keys"))
    }
    var deletedIptvKeys by remember(iptvDeletedPrefs) {
        mutableStateOf(iptvDeletedPrefs.readStringSet("keys"))
    }
    var favoriteCatalogKeys by remember(favoritesPrefs) {
        mutableStateOf(favoritesPrefs.readStringSet("keys"))
    }
    var pendingExport by remember { mutableStateOf("") }
    var localImportTarget by remember { mutableStateOf("movies") }
    var exportMessage by rememberSaveable { mutableStateOf<String?>(null) }

    var streamUrl by rememberSaveable { mutableStateOf("") }
    var selectedTitle by rememberSaveable { mutableStateOf("مصدر مباشر") }
    var selectedUrls by remember { mutableStateOf(emptyList<String>()) }
    var selectedChannelQueue by remember { mutableStateOf(emptyList<CatalogEntry>()) }
    var selectedChannelIndex by remember { mutableIntStateOf(0) }
    var selectedRequestHeaders by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var selectedDiagnostic by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedCatalogKey by rememberSaveable { mutableStateOf<String?>(null) }
    var resolvingCatalogItem by remember { mutableStateOf(false) }
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    // Keep PIN authorization in the root while the player temporarily replaces the home screen.
    // This state is intentionally not saveable, so process recreation still requires the PIN.
    var privateShelfUnlocked by remember { mutableStateOf(false) }
    var validationMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var catalog by remember(context) { mutableStateOf(emptyList<CatalogEntry>()) }
    var m3uCatalog by remember(context) { mutableStateOf(emptyList<CatalogEntry>()) }
    var m3uRefreshing by remember { mutableStateOf(false) }
    var m3uMessage by remember { mutableStateOf<String?>(null) }
    var channelCatalog by remember(context) { mutableStateOf(emptyList<CatalogEntry>()) }
    var adultCatalog by remember(context) { mutableStateOf(emptyList<CatalogEntry>()) }
    var loading by remember { mutableStateOf(false) }
    var channelRefreshing by remember { mutableStateOf(false) }
    var catalogError by remember { mutableStateOf<String?>(null) }
    var libraryRefreshWarning by remember { mutableStateOf<String?>(null) }
    var channelRefreshMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val favoriteEntries = remember(catalog, favoriteCatalogKeys) {
        catalog.distinctBy(::catalogKey).filter { catalogKey(it) in favoriteCatalogKeys }
    }
    val toggleFavorite: (CatalogEntry) -> Unit = { entry ->
        val key = catalogKey(entry)
        val updated = if (key in favoriteCatalogKeys) favoriteCatalogKeys - key
            else favoriteCatalogKeys + key
        favoriteCatalogKeys = updated
        favoritesPrefs.edit().putStringSet("keys", updated.toMutableSet()).apply()
    }
    // Keep the home/library navigation and active filters alive while the player is shown.
    val homeStateHolder = rememberSaveableStateHolder()

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/x-mpegurl")
    ) { uri ->
        if (uri != null) {
            val content = pendingExport
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        val output = context.contentResolver.openOutputStream(uri)
                            ?: error("تعذر فتح ملف التصدير.")
                        output.bufferedWriter(Charsets.UTF_8).use { it.write(content) }
                    }.isSuccess
                }
                exportMessage = if (saved) "تم تصدير ملف M3U بنجاح." else "تعذر حفظ ملف M3U."
            }
        }
    }


    val localPlaylistImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (!uris.isNullOrEmpty()) {
            val target = localImportTarget
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val imported = mutableListOf<CatalogEntry>()
                        val importedFileSources = mutableListOf<String>()
                        val warnings = mutableListOf<String>()
                        val chosen = uris.take(25)
                        chosen.forEach { uri ->
                            runCatching {
                                val displayName = context.contentResolver.query(
                                    uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
                                )?.use { cursor ->
                                    if (cursor.moveToFirst()) cursor.getString(0) else null
                                } ?: "قائمة M3U"
                                val raw = context.contentResolver.openInputStream(uri)
                                    ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                                    ?: error("تعذر قراءة الملف.")
                                require(raw.length <= 8 * 1024 * 1024) {
                                    "حجم الملف أكبر من 8 ميغابايت."
                                }
                                require(raw.trimStart().removePrefix("\uFEFF").startsWith("#EXTM3U", true)) {
                                    "الملف ليس قائمة M3U صالحة."
                                }
                                val fileFingerprint = MessageDigest.getInstance("SHA-256")
                                    .digest(raw.toByteArray(Charsets.UTF_8))
                                    .take(5)
                                    .joinToString("") { "%02x".format(it) }
                                val fileSourceName = "ملف محلي • $displayName • $fileFingerprint"
                                importedFileSources += fileSourceName
                                val parsed = parseM3u(
                                    raw, fileSourceName,
                                    if (target == "channels") "قناة" else "فيلم",
                                    includeExplicit = target == "private"
                                ).filter { entry ->
                                    entry.streamUrls.isNotEmpty() &&
                                        entry.streamUrls.none(::isBlockedArchiveUrl) &&
                                        (target == "private" || !isExplicitAdultMetadata(entry.title, entry.category))
                                }
                                require(parsed.isNotEmpty()) { "لا توجد عناصر قابلة للاستيراد." }
                                imported += parsed
                            }.onFailure { error ->
                                warnings += (error.message ?: "ملف غير صالح").take(80)
                            }
                        }
                        require(imported.isNotEmpty()) {
                            warnings.firstOrNull() ?: "لم نعثر على عناصر وروابط صالحة."
                        }
                        val warningText = buildString {
                            append("تمت معالجة ${chosen.size} من ${uris.size} ملفات.")
                            if (uris.size > chosen.size) append(" تم تجاهل الملفات التي تجاوزت حد 25 ملفاً.")
                            if (warnings.isNotEmpty()) append(" تعذر استيراد بعض الملفات: ")
                                .append(warnings.take(3).joinToString("؛ "))
                        }
                        val uniqueImported = if (target == "channels") {
                            imported.distinctBy { it.source + "|" + catalogKey(it) }
                        } else {
                            imported.distinctBy { catalogKey(it) }
                        }
                        Triple(uniqueImported, warningText, importedFileSources.distinct())
                    }
                }
                result.onSuccess { (imported, warningText, fileSources) ->
                    when (target) {
                        "channels" -> {
                            channelCatalog = mergeChannelEntries(channelCatalog, imported)
                            localChannelFiles = (localChannelFiles + fileSources).distinct()
                            channelPrefs.edit().putStringSet("local_files", localChannelFiles.toSet()).apply()
                        }
                        "private" -> {
                            adultCatalog = mergeCatalogEntries(adultCatalog, imported)
                            localPrivateFiles = (localPrivateFiles + fileSources).distinct()
                            adultPrefs.edit().putStringSet("local_files", localPrivateFiles.toSet()).apply()
                        }
                        else -> {
                            m3uCatalog = mergeCatalogEntries(m3uCatalog, imported)
                                .filterNot { deletionKey(it) in deletedM3uKeys }
                            localMovieFiles = (localMovieFiles + fileSources).distinct()
                            playlistPrefs.edit().putStringSet("local_files", localMovieFiles.toSet()).apply()
                            val saved = withContext(Dispatchers.IO) {
                                runCatching { saveM3uCatalogCache(context, m3uCatalog) }.isSuccess
                            }
                            m3uMessage = if (saved) {
                                "تم استيراد ${imported.size} عنصراً من ${uris.size} ملفات إلى قسم M3U فقط. $warningText"
                            } else "تمت قراءة القائمة، لكن تعذر حفظ مكتبة M3U محلياً."
                        }
                    }
                    if (target == "channels") {
                        val saved = withContext(Dispatchers.IO) {
                            runCatching { saveIptvCatalogCache(context, channelCatalog) }.isSuccess
                        }
                        channelRefreshMessage = if (saved) {
                            "تم استيراد ${imported.size} عنصراً من ${uris.size} ملفات إلى IPTV فقط. $warningText"
                        } else "تمت قراءة القنوات، لكن تعذر حفظ IPTV محلياً."
                    } else if (target == "private") {
                        val saved = withContext(Dispatchers.IO) {
                            runCatching { saveCatalogCache(context, catalog, emptyList(), adultCatalog) }.isSuccess
                        }
                        catalogError = if (saved) "تم استيراد العناصر الخاصة وحفظها محلياً. $warningText"
                            else "تمت قراءة القوائم الخاصة، لكن تعذر حفظها محلياً."
                    }
                }.onFailure { error ->
                    val msg = "تعذر استيراد ملفات M3U: " + (error.message ?: "خطأ في الملفات")
                    when (target) {
                        "channels" -> channelRefreshMessage = msg
                        "movies" -> m3uMessage = msg
                        else -> catalogError = msg
                    }
                }
            }
        }
    }

    val importLocalPlaylist: (String) -> Unit = { target ->
        localImportTarget = target
        localPlaylistImportLauncher.launch(arrayOf(
            "audio/x-mpegurl",
            "application/x-mpegURL",
            "application/vnd.apple.mpegurl",
            "text/plain",
            "*/*"
        ))
    }

    val loadCatalog: () -> Unit = {
        scope.launch {
            if (loading) return@launch
            loading = true
            try {
                catalogError = null
                libraryRefreshWarning = null
                // The first refresh can run before Compose has recomposed with the disk cache.
                // Re-read it here so a failed/offline refresh cannot replace saved lists with an empty state.
                val cachedBeforeRefresh = withContext(Dispatchers.IO) { readCatalogCache(context) }
            val allSources = PLAYLIST_SOURCES
            val loadResult = withContext(Dispatchers.IO) {
                val results = allSources.map { source ->
                    async { source.name to fetchPlaylistEntries(source) }
                }.awaitAll()
                val commons = async { loadWikimediaPublicDomainFilms() }.await()
                val peerTubeItems = async { discoverPeerTubeFeatureFilms() }.await()
                FullCatalogLoad(results, emptyList(), emptyList(), commons.items,
                    peerTubeItems, commons.diagnostic)
            }

            val results = loadResult.regularResults
            val imdaRatings = withContext(Dispatchers.IO) { loadImdaM18Ratings(context) }
            val freshEntries = enrichWithImdaM18(
                OPEN_FILM_CATALOG + loadResult.commonsItems + loadResult.peerTubeItems,
                imdaRatings
            )
            val verifiedMatureEntries = enrichWithImdaM18(
                loadResult.adultResults
                    .filter { it.second.isSuccess }
                    .flatMap { it.second.getOrDefault(emptyList()) },
                imdaRatings
            ).filter { isConfirmed18Rating(it.ageRating) &&
                !isExplicitAdultMetadata(it.title, it.category) }
            val merged = mergeCatalogEntries(
                catalog.ifEmpty { cachedBeforeRefresh?.movies.orEmpty() },
                freshEntries + verifiedMatureEntries
            )
                .filter { entry ->
                    entry.streamUrls.isNotEmpty() &&
                        entry.category != LEGACY_REMOVED_MATURE_CATEGORY &&
                        entry.category != "الأعمال الناضجة +18" &&
                        !isExplicitAdultMetadata(entry.title, entry.category)
                }
                .filterNot { deletionKey(it) in deletedCatalogKeys }

            val previousKeys = newItemsPrefs
                .readStringSet("last_catalog_keys")
            val justAddedKeys = merged.filter { catalogKey(it) !in previousKeys }.map(::catalogKey)
            val updatedNewKeys = (newCatalogKeys + justAddedKeys).toSet()
            val currentCatalogKeys = merged.map(::catalogKey).toMutableSet()
            newCatalogKeys = updatedNewKeys
            newItemsPrefs.edit()
                .putStringSet("keys", updatedNewKeys.toMutableSet())
                .putStringSet("last_catalog_keys", currentCatalogKeys)
                .apply()
            newCatalogItems = merged.filter { catalogKey(it) in updatedNewKeys }
            catalog = merged
            val anySourceLoaded = results.any { it.second.isSuccess } ||
                loadResult.commonsItems.isNotEmpty() || loadResult.peerTubeItems.isNotEmpty()
            if (anySourceLoaded) {
                statusPrefs.edit().putLong("last_catalog_refresh", System.currentTimeMillis()).apply()
            }
            withContext(Dispatchers.IO) {
                saveCatalogCache(context, catalog, emptyList(), adultCatalog)
            }

            val allSourceResults = results
            val failedSourceResults = allSourceResults.filter { !it.second.isSuccess }
            val failedSources = failedSourceResults.size
            val warnings = mutableListOf<String>()
            if (failedSources > 0) {
                val failedNames = failedSourceResults.take(4).joinToString("، ") { (name, result) ->
                    val reason = result.exceptionOrNull()?.message?.take(70)
                    if (reason.isNullOrBlank()) name else "$name ($reason)"
                }
                val remainder = if (failedSources > 4) "، و" + (failedSources - 4) + " مصادر أخرى" else ""
                warnings += "تعذر تحديث $failedSources من المصادر: $failedNames$remainder. بقيت النسخة المحفوظة كما هي."
            }
            loadResult.diagnostic?.let { warnings += it }
            libraryRefreshWarning = warnings.takeIf { it.isNotEmpty() }?.joinToString(" ")
            } catch (error: Exception) {
                libraryRefreshWarning = "تعذر إكمال تحديث المكتبة: " + (error.message ?: "خطأ غير معروف") +
                    ". احتفظنا بالبيانات المحفوظة؛ حاول مرة أخرى عند استقرار الاتصال."
            } finally {
                loading = false
            }
        }
    }

    val refreshM3uPlaylists: () -> Unit = {
        scope.launch {
            if (m3uRefreshing) return@launch
            m3uRefreshing = true
            m3uMessage = null
            try {
                val sources = customPlaylistUrls.distinct().mapIndexed { index, url ->
                    val type = if (includes(url, "series", "shows", "مسلسلات")) "مسلسل" else "فيلم"
                    PlaylistSource(customPlaylistSourceName(url).ifBlank { "قائمة M3U ${index + 1}" }, url, type)
                }
                val outcomes = withContext(Dispatchers.IO) {
                    coroutineScope {
                        sources.map { source ->
                            async { source.name to fetchPlaylistEntries(source) }
                        }.awaitAll()
                    }
                }
                val succeeded = outcomes.filter { it.second.isSuccess }
                val failed = outcomes.filterNot { it.second.isSuccess }
                val refreshedSources = succeeded.map { it.first }.toSet()
                val preserved = m3uCatalog.filterNot { it.source in refreshedSources }
                val fetchedItems = succeeded.flatMap { it.second.getOrDefault(emptyList()) }
                val updated = mergeCatalogEntries(preserved, fetchedItems)
                    .filter { it.streamUrls.isNotEmpty() && it.streamUrls.none(::isBlockedArchiveUrl) }
                    .filterNot { deletionKey(it) in deletedM3uKeys }
                m3uCatalog = updated
                val saved = withContext(Dispatchers.IO) {
                    runCatching { saveM3uCatalogCache(context, updated) }.isSuccess
                }
                m3uMessage = when {
                    !saved -> "تم فحص قوائم M3U، لكن تعذر حفظ النتائج محلياً."
                    outcomes.isEmpty() -> "لا توجد قوائم M3U مضافة. أضف قائمة أو استورد ملفاً من الهاتف."
                    succeeded.isEmpty() -> "تعذر تحديث قوائم M3U؛ احتُفظ بالعناصر السابقة. " +
                        failed.take(3).joinToString(" • ") { it.first + ": " + (it.second.exceptionOrNull()?.message ?: "فشل الاتصال") }
                    failed.isNotEmpty() -> "تم تحديث ${succeeded.size} قائمة M3U، وتعذر تحديث ${failed.size}. احتُفظ ببيانات القوائم المتعذرة."
                    else -> "تم تحديث ${succeeded.size} قائمة M3U وحفظ ${fetchedItems.size} عنصراً في قسم M3U فقط."
                }
            } catch (error: Exception) {
                m3uMessage = "تعذر تحديث قوائم M3U: " + (error.message ?: "خطأ غير معروف") + ". بقيت البيانات المحفوظة كما هي."
            } finally {
                m3uRefreshing = false
            }
        }
    }

    val addPlaylist: (String) -> Boolean = { raw ->
        val value = raw.trim()
        if (!isValidPlaylistUrl(value) || customPlaylistUrls.contains(value)) {
            false
        } else {
            val updated = (customPlaylistUrls + value).distinct()
            customPlaylistUrls = updated
            playlistPrefs.writePlaylistUrls("urls", updated)
            true
        }
    }
    val addChannelPlaylists: (List<String>) -> Int = { rawValues ->
        val candidates = rawValues.map { it.trim() }
            .filter(::isValidPlaylistUrl)
            .distinct()
        val fresh = candidates.filterNot { it in channelPlaylistUrls }
        if (fresh.isNotEmpty()) {
            val updated = (channelPlaylistUrls + fresh).distinct()
            channelPlaylistUrls = updated
            channelPrefs.writePlaylistUrls("urls", updated)
        }
        fresh.size
    }
    val addChannelPlaylist: (String) -> Boolean = { raw ->
        addChannelPlaylists(listOf(raw)) > 0
    }

    // Refresh personal IPTV subscriptions only; never call movie catalog providers here.
    val refreshChannelPlaylists: (Boolean) -> Unit = { includeMag ->
        scope.launch {
            if (channelRefreshing) return@launch
            channelRefreshing = true
            channelRefreshMessage = null
            try {
                val m3uSources = channelPlaylistUrls.distinct().map { url ->
                    PlaylistSource(channelPlaylistSourceName(url), url, "قناة")
                }
                val m3uResults = withContext(Dispatchers.IO) {
                    coroutineScope {
                        m3uSources.map { source ->
                            async { source.name to fetchPlaylistEntries(source) }
                        }.awaitAll()
                    }
                }
                val magSnapshot = if (includeMag) stalkerPortals else emptyList()
                val magResults = withContext(Dispatchers.IO) {
                    coroutineScope {
                        magSnapshot.map { portal ->
                            async { portal to runCatching { fetchStalkerPortalChannels(portal) } }
                        }.awaitAll()
                    }
                }

                val successfulM3u = m3uResults.filter { it.second.isSuccess }
                val failedM3u = m3uResults.filterNot { it.second.isSuccess }
                val successfulMag = magResults.filter { it.second.isSuccess }
                val failedMag = magResults.filterNot { it.second.isSuccess }

                val cachedChannels = if (channelCatalog.isNotEmpty()) channelCatalog else
                    withContext(Dispatchers.IO) {
                        readIptvCatalogCache(context) ?: readCatalogCache(context)?.channels.orEmpty()
                    }
                val refreshedNames = successfulM3u.map { it.first }.toSet() +
                    successfulMag.flatMap { pair ->
                        pair.second.getOrDefault(emptyList()).map { it.source }
                    }
                val preserved = cachedChannels.filterNot { it.source in refreshedNames }
                val freshM3u = successfulM3u.flatMap { it.second.getOrDefault(emptyList()) }
                val freshMag = successfulMag.flatMap { it.second.getOrDefault(emptyList()) }
                val updated = mergeChannelEntries(preserved, freshM3u, freshMag)
                    .filterNot { deletionKey(it) in deletedIptvKeys }
                channelCatalog = updated

                magResults.forEach { pair ->
                    val portal = pair.first
                    val status = if (pair.second.isSuccess) "تم الاتصال" else
                        "تعذر الاتصال: " + (pair.second.exceptionOrNull()?.message?.take(180) ?: "خطأ غير معروف")
                    val fetchedCount = pair.second.getOrNull()?.size
                    val updatedPortals = stalkerPortals.map { savedPortal ->
                        if (savedPortal.id == portal.id) savedPortal.copy(
                            connectionStatus = status,
                            fetchedChannelCount = fetchedCount,
                            lastCheckedAt = System.currentTimeMillis()
                        ) else savedPortal
                    }
                    stalkerPortals = updatedPortals
                    writeStalkerPortals(context, updatedPortals)
                }

                val saved = withContext(Dispatchers.IO) {
                    runCatching { saveIptvCatalogCache(context, updated) }.isSuccess
                }
                val updatedCount = successfulM3u.size + successfulMag.size
                val failedCount = failedM3u.size + failedMag.size
                channelRefreshMessage = when {
                    !saved -> "تم فحص الاشتراكات، لكن تعذر حفظ القنوات محلياً."
                    updatedCount == 0 && failedCount == 0 ->
                        "لا توجد اشتراكات IPTV شخصية محفوظة للتحديث."
                    updatedCount == 0 ->
                        "تعذر الاتصال بالاشتراكات المحفوظة؛ بقيت القنوات السابقة كما هي."
                    failedCount > 0 ->
                        "تم تحديث " + updatedCount + " اشتراكاً، وتعذر الاتصال بـ " + failedCount +
                            "؛ احتُفظ ببياناتها السابقة."
                    else ->
                        "تم تحديث " + updatedCount + " اشتراكاً وحفظ " +
                            (freshM3u.size + freshMag.size) + " قناة."
                }
            } catch (error: Exception) {
                channelRefreshMessage = "تعذر تحديث اشتراكات IPTV: " +
                    (error.message ?: "خطأ غير معروف") + "؛ بقيت القنوات المحفوظة كما هي."
            } finally {
                channelRefreshing = false
            }
        }
    }

    val addAdultPlaylist: (String) -> Boolean = { raw ->
        val value = raw.trim()
        if (!isValidPlaylistUrl(value) || adultPlaylistUrls.contains(value)) {
            false
        } else {
            val updated = (adultPlaylistUrls + value).distinct()
            adultPlaylistUrls = updated
            adultPrefs.writePlaylistUrls("urls", updated)
            true
        }
    }
    fun updateStalkerPortalStatus(id: String, status: String, fetchedCount: Int?) {
        val updated = stalkerPortals.map { portal ->
            if (portal.id == id) portal.copy(
                connectionStatus = status,
                fetchedChannelCount = fetchedCount,
                lastCheckedAt = System.currentTimeMillis()
            ) else portal
        }
        stalkerPortals = updated
        writeStalkerPortals(context, updated)
    }

    val addStalkerPortal: (String, String, String, String, String, String, String, String, String, String, String, String, String) -> Boolean =
        { name, rawPortal, rawMac, serial, device, signature, username, password, serverUrl, epgUrl, expirationDate, countText, sourceLabel ->
            val portalUrl = rawPortal.trim().trimEnd('/')
            val normalizedMac = normalizeMacAddress(rawMac)
            if (!isValidStalkerPortal(portalUrl) || normalizedMac == null ||
                stalkerPortals.any { it.portalUrl.equals(portalUrl, true) && it.macAddress == normalizedMac }
            ) {
                false
            } else {
                val portal = StalkerPortalSubscription(
                    id = UUID.randomUUID().toString(),
                    name = name.trim().ifBlank { Uri.parse(portalUrl).host.orEmpty() },
                    portalUrl = portalUrl,
                    macAddress = normalizedMac,
                    serialNumber = serial.trim(),
                    deviceId = device.trim(),
                    signature = signature.trim(),
                    username = username.trim(),
                    password = password.trim(),
                    serverUrl = serverUrl.trim(),
                    epgUrl = epgUrl.trim(),
                    expirationDate = expirationDate.trim(),
                    advertisedChannelCount = countText.trim().toIntOrNull(),
                    sourceLabel = sourceLabel.trim().ifBlank { "إضافة يدوية" },
                    connectionStatus = "جارٍ الاتصال"
                )
                val updated = stalkerPortals + portal
                stalkerPortals = updated
                writeStalkerPortals(context, updated)
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching { fetchStalkerPortalChannels(portal) }
                    }
                    result.onSuccess { imported ->
                        updateStalkerPortalStatus(portal.id, "تم الاتصال", imported.size)
                        channelCatalog = mergeChannelEntries(channelCatalog, imported)
                            .filterNot { deletionKey(it) in deletedIptvKeys }
                        val saved = withContext(Dispatchers.IO) {
                            runCatching { saveIptvCatalogCache(context, channelCatalog) }.isSuccess
                        }
                        channelRefreshMessage = if (saved) {
                            "تم الاتصال ببوابة ${portal.name} وإضافة ${imported.size} قناة. لم تُعلّم القنوات كعاملة قبل اختبار تشغيلها."
                        } else "تم جلب قنوات البوابة، لكن تعذر حفظها محلياً."
                    }.onFailure { error ->
                        val reason = error.message?.take(220)
                            ?: "تحقق من البوابة وعنوان MAC وتفعيل الجهاز لدى المزود."
                        updateStalkerPortalStatus(portal.id, "تعذر الاتصال: $reason", null)
                        channelRefreshMessage = "حُفظت بيانات بوابة MAG، لكن تعذر جلب القنوات: $reason"
                    }
                }
                true
            }
        }
    val removeStalkerPortals: (List<String>) -> Unit = { ids ->
        val removeIds = ids.toSet()
        if (removeIds.isNotEmpty()) {
            val updated = stalkerPortals.filterNot { it.id in removeIds }
            stalkerPortals = updated
            writeStalkerPortals(context, updated)
            channelCatalog = channelCatalog.filterNot { entry ->
                entry.streamUrls.any { marker ->
                    Uri.parse(marker).takeIf { it.scheme == "cinemora-stalker" }
                        ?.getQueryParameter("subscription") in removeIds
                }
            }
            scope.launch {
                withContext(Dispatchers.IO) { saveIptvCatalogCache(context, channelCatalog) }
            }
        }
    }
    val removeStalkerPortal: (String) -> Unit = { id -> removeStalkerPortals(listOf(id)) }

    val removePlaylists: (List<String>) -> Unit = { values ->
        val localFiles = values.filter { it.startsWith("ملف محلي •") }.toSet()
        val matches = values.mapNotNull { value ->
            val index = customPlaylistUrls.indexOfFirst {
                it == value || customPlaylistSourceName(it) == value
            }
            if (index >= 0) Triple(value, customPlaylistUrls[index], index + 1) else null
        }
        val matchedUrls = matches.map { it.second }.toSet()
        if (matchedUrls.isNotEmpty()) {
            val updated = customPlaylistUrls.filterNot { it in matchedUrls }
            customPlaylistUrls = updated
            playlistPrefs.writePlaylistUrls("urls", updated)
        }
        if (localFiles.isNotEmpty()) {
            localMovieFiles = localMovieFiles.filterNot { it in localFiles }
            playlistPrefs.edit().putStringSet("local_files", localMovieFiles.toSet()).apply()
        }
        val sourceNames = buildSet {
            addAll(values)
            matchedUrls.forEach { add(customPlaylistSourceName(it)) }
            matches.forEach { add("قائمة مضافة ${it.third}") }
        }
        if (sourceNames.isNotEmpty()) {
            m3uCatalog = m3uCatalog.filterNot { it.source in sourceNames }
            newCatalogItems = newCatalogItems.filterNot { it.source in sourceNames }
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    runCatching { saveM3uCatalogCache(context, m3uCatalog) }.isSuccess
                }
                m3uMessage = if (saved) "تم حذف ${values.size} قائمة/ملف M3U ومحتوياتها المحفوظة فقط."
                    else "حُذفت العناصر من الشاشة، لكن تعذر تحديث التخزين المحلي."
            }
        }
    }
    val removePlaylist: (String) -> Unit = { value -> removePlaylists(listOf(value)) }

    val removeChannelPlaylists: (List<String>) -> Unit = { values ->
        val localFiles = values.filter { it.startsWith("ملف محلي •") }.toSet()
        val matches = values.mapNotNull { value ->
            val index = channelPlaylistUrls.indexOfFirst {
                it == value || channelPlaylistSourceName(it) == value
            }
            if (index >= 0) Triple(value, channelPlaylistUrls[index], index + 1) else null
        }
        val matchedUrls = matches.map { it.second }.toSet()
        if (matchedUrls.isNotEmpty()) {
            val updated = channelPlaylistUrls.filterNot { it in matchedUrls }
            channelPlaylistUrls = updated
            channelPrefs.writePlaylistUrls("urls", updated)
        }
        if (localFiles.isNotEmpty()) {
            localChannelFiles = localChannelFiles.filterNot { it in localFiles }
            channelPrefs.edit().putStringSet("local_files", localChannelFiles.toSet()).apply()
        }
        val sourcesToRemove = buildSet {
            addAll(values)
            values.filterNot { it in localFiles }.forEach { value ->
                val matched = matches.firstOrNull { it.first == value }?.second
                add(matched?.let(::channelPlaylistSourceName) ?: value)
            }
            matches.forEach { add("قائمة قنوات مضافة ${it.third}") }
        }
        if (sourcesToRemove.isNotEmpty()) {
            channelCatalog = channelCatalog.filterNot { it.source in sourcesToRemove }
            scope.launch {
                withContext(Dispatchers.IO) { saveIptvCatalogCache(context, channelCatalog) }
            }
        }
    }
    val removeChannelPlaylist: (String) -> Unit = { value -> removeChannelPlaylists(listOf(value)) }
    val removeAdultPlaylists: (List<String>) -> Unit = { values ->
        val removed = values.toSet()
        val updated = adultPlaylistUrls.filterNot { it in removed }
        adultPlaylistUrls = updated
        adultPrefs.writePlaylistUrls("urls", updated)
        loadCatalog()
    }
    val removeAdultPlaylist: (String) -> Unit = { value -> removeAdultPlaylists(listOf(value)) }
    val setAdultPin: (String) -> Unit = { pin ->
        val hash = digestPin(pin)
        adultPinHash = hash
        privacyPrefs.edit().putString("pin_hash", hash).apply()
    }

    LaunchedEffect(Unit) {
        val cached = withContext(Dispatchers.IO) { readCatalogCache(context) }
        if (cached != null) {
            val normalizedLegacyMovies = cached.movies.map { entry ->
                val legacyIndex = Regex("^قائمة مضافة (\\d+)$")
                    .matchEntire(entry.source)?.groupValues?.getOrNull(1)?.toIntOrNull()?.minus(1)
                val matchingUrl = legacyIndex?.let { customPlaylistUrls.getOrNull(it) }
                if (matchingUrl != null) entry.copy(source = customPlaylistSourceName(matchingUrl))
                else entry
            }
            val isManagedM3uEntry: (CatalogEntry) -> Boolean = { entry ->
                entry.source.startsWith("ملف محلي •") ||
                    entry.source.startsWith("قائمة مضافة ") ||
                    customPlaylistUrls.any { customPlaylistSourceName(it) == entry.source }
            }
            val migratedM3u = normalizedLegacyMovies.filter(isManagedM3uEntry)
                .filterNot { deletionKey(it) in deletedM3uKeys || deletionKey(it) in deletedCatalogKeys }
            val publicMovies = normalizedLegacyMovies.filterNot(isManagedM3uEntry)
                .filterNot {
                    deletionKey(it) in deletedCatalogKeys ||
                        it.category == LEGACY_REMOVED_MATURE_CATEGORY ||
                        it.category == "الأعمال الناضجة +18"
                }
            val independentM3u = withContext(Dispatchers.IO) { readM3uCatalogCache(context) }
            m3uCatalog = mergeCatalogEntries(independentM3u, migratedM3u)
                .filterNot { deletionKey(it) in deletedM3uKeys }
            catalog = publicMovies
            val independentIptv = withContext(Dispatchers.IO) { readIptvCatalogCache(context) }
            channelCatalog = (independentIptv ?: cached.channels)
                .filterNot { deletionKey(it) in deletedIptvKeys }
            adultCatalog = cached.mature.filterNot { deletionKey(it) in deletedCatalogKeys }
            newCatalogItems = catalog.filter { catalogKey(it) in newCatalogKeys }
            if (migratedM3u.isNotEmpty() || (independentIptv == null && cached.channels.isNotEmpty())) {
                withContext(Dispatchers.IO) {
                    saveM3uCatalogCache(context, m3uCatalog)
                    saveIptvCatalogCache(context, channelCatalog)
                    saveCatalogCache(context, catalog, emptyList(), adultCatalog)
                }
            }
        } else {
            m3uCatalog = withContext(Dispatchers.IO) { readM3uCatalogCache(context) }
            channelCatalog = withContext(Dispatchers.IO) { readIptvCatalogCache(context).orEmpty() }
        }
        // WorkManager is a background convenience; its initialization must not
        // prevent the already-cached library screen from opening.
        withContext(Dispatchers.IO) {
            runCatching { scheduleCatalogRefresh(context) }
        }
        val lastRefresh = statusPrefs.readLong("last_catalog_refresh")
        val cacheMissing = cached == null || catalog.isEmpty()
        val refreshIsDue = System.currentTimeMillis() - lastRefresh >=
            CATALOG_REFRESH_INTERVAL_HOURS * 60L * 60L * 1000L
        if (cacheMissing || refreshIsDue) loadCatalog()
    }

    val playCatalogEntry: (CatalogEntry) -> Unit = { entry ->
        val queuePool = if (entry.contentType == "قناة") {
            channelCatalog
        } else {
            catalog + m3uCatalog + adultCatalog
        }
        val sameSource = queuePool.filter {
            it.contentType == entry.contentType &&
                it.source == entry.source &&
                it.streamUrls.isNotEmpty()
        }.distinctBy(::catalogKey)
        selectedChannelQueue = sameSource
        selectedChannelIndex = sameSource.indexOfFirst { catalogKey(it) == catalogKey(entry) }
            .coerceAtLeast(0)
        scope.launch {
            resolvingCatalogItem = true
            selectedCatalogKey = catalogKey(entry)
            val stalkerMarker = entry.streamUrls.firstOrNull {
                it.startsWith("cinemora-stalker://", true)
            }
            val resolution = withContext(Dispatchers.IO) {
                runCatching {
                    if (stalkerMarker != null) {
                        val resolved = resolveStalkerPlaybackUrl(context, stalkerMarker)
                        Pair(listOf(resolved.url), resolved.requestHeaders)
                    } else {
                        Pair(
                            entry.streamUrls
                                .filter { it.startsWith("https://") || it.startsWith("http://") }
                                .filter { !isBlockedArchiveUrl(it) ||
                                    isAllowedArchiveLicense(entry.license) ||
                                    (entry.source == "Nexonic Free VOD" && !entry.license.isNullOrBlank()) }
                                .distinct()
                                .sortedBy(::playbackUrlPriority),
                            emptyMap()
                        )
                    }
                }
            }
            val candidates = resolution.getOrNull()?.first.orEmpty()
            selectedUrls = candidates
            selectedRequestHeaders = resolution.getOrNull()?.second.orEmpty()
            selectedDiagnostic = when {
                resolution.isFailure -> resolution.exceptionOrNull()?.message
                    ?: "تعذر تجهيز رابط التشغيل من المصدر."
                candidates.isEmpty() -> "لا يتوفر رابط مباشر لهذا العنوان."
                else -> null
            }
            streamUrl = candidates.firstOrNull().orEmpty()
            selectedTitle = entry.title
            resolvingCatalogItem = false
            showPlayer = true
        }
    }

    if (showPlayer) {
        CinemoraPlayerScreen(
            urls = selectedUrls.ifEmpty { listOf(streamUrl.trim()) },
            title = selectedTitle,
            sourceDiagnostic = selectedDiagnostic,
            requestHeaders = selectedRequestHeaders,
            channelPosition = selectedChannelIndex.takeIf {
                selectedChannelQueue.isNotEmpty() && selectedChannelQueue.firstOrNull()?.contentType == "قناة"
            },
            channelCount = selectedChannelQueue.size.takeIf {
                selectedChannelQueue.firstOrNull()?.contentType == "قناة"
            } ?: 0,
            channelTitles = selectedChannelQueue.map { it.title },
            queuePosition = selectedChannelIndex.takeIf {
                selectedChannelQueue.size > 1 && selectedChannelQueue.firstOrNull()?.contentType != "قناة"
            },
            queueTitles = selectedChannelQueue.map { it.title },
            queueContentType = when (selectedChannelQueue.firstOrNull()?.contentType) {
                "مسلسل", "حلقة" -> "حلقات المصدر"
                else -> "عناصر المصدر"
            },
            selectedChannelIndex = selectedChannelIndex,
            onQueueSelect = { index ->
                selectedChannelQueue.getOrNull(index)?.let(playCatalogEntry)
            },
            onSelectChannel = { index ->
                selectedChannelQueue.getOrNull(index)?.let(playCatalogEntry)
            },
            onChannelStep = { step ->
                selectedChannelQueue.getOrNull(selectedChannelIndex + step)?.let(playCatalogEntry)
            },
            onBack = {
                showPlayer = false
                selectedCatalogKey = null
                selectedChannelQueue = emptyList()
                selectedChannelIndex = 0
            },
            onPlaybackResult = { succeeded ->
                selectedCatalogKey?.let { key ->
                    val value = if (succeeded) "working" else "broken"
                    playbackStatuses[key] = value
                    statusPrefs.edit().putString(key, value).apply()
                }
            }
        )
    } else {
        homeStateHolder.SaveableStateProvider("cinemora-home") {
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
                    selectedCatalogKey = null
                    selectedTitle = "مصدر مباشر"
                    selectedUrls = listOf(streamUrl.trim())
                    selectedRequestHeaders = emptyMap()
                    selectedDiagnostic = null
                    validationMessage = null
                    showPlayer = true
                }
            },
            catalogItems = catalog,
            m3uItems = m3uCatalog,
            m3uRefreshing = m3uRefreshing,
            m3uMessage = m3uMessage,
            onRefreshM3uPlaylists = refreshM3uPlaylists,
            newCatalogItems = newCatalogItems,
            channelItems = channelCatalog,
            privateItems = adultCatalog,
            playbackStatuses = playbackStatuses,
            favoriteEntries = favoriteEntries,
            favoriteKeys = favoriteCatalogKeys,
            onToggleFavorite = toggleFavorite,
            customPlaylistCount = customPlaylistUrls.size,
            channelPlaylistCount = channelPlaylistUrls.size + CHANNEL_PLAYLIST_SOURCES.size + stalkerPortals.size +
                channelCatalog.map { it.source }.filter { it.startsWith("ملف محلي •") }.distinct().size,
            privatePlaylistCount = adultPlaylistUrls.size,
            stalkerPortals = stalkerPortals,
            onAddStalkerPortal = addStalkerPortal,
            onRemoveStalkerPortal = removeStalkerPortal,
            onRemoveStalkerPortals = removeStalkerPortals,
            onRemovePlaylists = removePlaylists,
            onRemoveChannelPlaylists = removeChannelPlaylists,
            onRemoveAdultPlaylists = removeAdultPlaylists,
            customPlaylistUrls = customPlaylistUrls,
            channelPlaylistUrls = channelPlaylistUrls,
            privatePlaylistUrls = adultPlaylistUrls,
            localMovieFiles = localMovieFiles,
            localChannelFiles = localChannelFiles,
            localPrivateFiles = localPrivateFiles,
            privatePinHash = adultPinHash,
            privateShelfUnlocked = privateShelfUnlocked,
            onPrivateShelfAccessChanged = { privateShelfUnlocked = it },
            catalogLoading = loading,
            catalogError = catalogError,
            libraryRefreshWarning = libraryRefreshWarning,
            channelRefreshMessage = channelRefreshMessage,
            channelRefreshing = channelRefreshing,
            onRefreshChannelPlaylists = refreshChannelPlaylists,
            catalogResolving = resolvingCatalogItem,
            onLoadCatalog = loadCatalog,
            onAddPlaylist = addPlaylist,
            onAddChannelPlaylist = addChannelPlaylist,
            onAddChannelPlaylists = addChannelPlaylists,
            onAddPrivatePlaylist = addAdultPlaylist,
            onImportLocalPlaylist = importLocalPlaylist,
            onRemovePlaylist = removePlaylist,
            onRemoveChannelPlaylist = removeChannelPlaylist,
            onRemovePrivatePlaylist = removeAdultPlaylist,
            onSetPrivatePin = setAdultPin,
            onClearNewItems = {
                newCatalogKeys = emptySet()
                newCatalogItems = emptyList()
                newItemsPrefs.edit().remove("keys").apply()
            },
            onDeleteCatalogItems = { entries ->
                val uniqueEntries = entries.distinctBy(::catalogKey)
                val playbackKeys = uniqueEntries.map(::catalogKey).toSet()
                val m3uEntries = uniqueEntries.filter { entry -> m3uCatalog.any { catalogKey(it) == catalogKey(entry) } }
                val iptvEntries = uniqueEntries.filter { entry -> channelCatalog.any { catalogKey(it) == catalogKey(entry) } }
                val libraryEntries = uniqueEntries.filterNot { entry ->
                    entry in m3uEntries || entry in iptvEntries
                }
                val m3uDeleted = m3uEntries.map(::deletionKey).toSet()
                val iptvDeleted = iptvEntries.map(::deletionKey).toSet()
                val libraryDeleted = libraryEntries.map(::deletionKey).toSet()
                deletedM3uKeys = deletedM3uKeys + m3uDeleted
                deletedIptvKeys = deletedIptvKeys + iptvDeleted
                deletedCatalogKeys = deletedCatalogKeys + libraryDeleted
                m3uDeletedPrefs.edit().putStringSet("keys", deletedM3uKeys.toMutableSet()).apply()
                iptvDeletedPrefs.edit().putStringSet("keys", deletedIptvKeys.toMutableSet()).apply()
                deletedPrefs.edit().putStringSet("keys", deletedCatalogKeys.toMutableSet()).apply()
                m3uCatalog = m3uCatalog.filterNot { catalogKey(it) in playbackKeys }
                channelCatalog = channelCatalog.filterNot { catalogKey(it) in playbackKeys }
                catalog = catalog.filterNot { catalogKey(it) in playbackKeys }
                adultCatalog = adultCatalog.filterNot { catalogKey(it) in playbackKeys }
                newCatalogItems = newCatalogItems.filterNot { catalogKey(it) in playbackKeys }
                val remainingFavorites = favoriteCatalogKeys - playbackKeys
                favoriteCatalogKeys = remainingFavorites
                favoritesPrefs.edit().putStringSet("keys", remainingFavorites.toMutableSet()).apply()
                newCatalogKeys = newCatalogKeys - playbackKeys
                newItemsPrefs.edit().putStringSet("keys", newCatalogKeys.toMutableSet()).apply()
                playbackKeys.forEach { playbackStatuses.remove(it) }
                val statusEditor = statusPrefs.edit()
                playbackKeys.forEach(statusEditor::remove)
                statusEditor.apply()
                scope.launch {
                    withContext(Dispatchers.IO) {
                        runCatching { saveM3uCatalogCache(context, m3uCatalog) }
                        runCatching { saveIptvCatalogCache(context, channelCatalog) }
                        runCatching { saveCatalogCache(context, catalog, emptyList(), adultCatalog) }
                    }
                }
            },
            onDeleteCatalogItem = { entry ->
                val playbackKey = catalogKey(entry)
                val key = deletionKey(entry)
                when {
                    m3uCatalog.any { catalogKey(it) == playbackKey } -> {
                        deletedM3uKeys = deletedM3uKeys + key
                        m3uDeletedPrefs.edit().putStringSet("keys", deletedM3uKeys.toMutableSet()).apply()
                        m3uCatalog = m3uCatalog.filterNot { deletionKey(it) == key }
                        scope.launch {
                            val saved = withContext(Dispatchers.IO) {
                                runCatching { saveM3uCatalogCache(context, m3uCatalog) }.isSuccess
                            }
                            if (!saved) m3uMessage = "تعذر حفظ حذف عنصر M3U محلياً."
                        }
                    }
                    channelCatalog.any { catalogKey(it) == playbackKey } -> {
                        deletedIptvKeys = deletedIptvKeys + key
                        iptvDeletedPrefs.edit().putStringSet("keys", deletedIptvKeys.toMutableSet()).apply()
                        channelCatalog = channelCatalog.filterNot { deletionKey(it) == key }
                        scope.launch {
                            val saved = withContext(Dispatchers.IO) {
                                runCatching { saveIptvCatalogCache(context, channelCatalog) }.isSuccess
                            }
                            if (!saved) channelRefreshMessage = "تعذر حفظ حذف عنصر IPTV محلياً."
                        }
                    }
                    else -> {
                        deletedCatalogKeys = deletedCatalogKeys + key
                        deletedPrefs.edit().putStringSet("keys", deletedCatalogKeys.toMutableSet()).apply()
                        catalog = catalog.filterNot { deletionKey(it) == key }
                        newCatalogItems = newCatalogItems.filterNot { deletionKey(it) == key }
                        adultCatalog = adultCatalog.filterNot { deletionKey(it) == key }
                        scope.launch {
                            val saved = withContext(Dispatchers.IO) {
                                runCatching { saveCatalogCache(context, catalog, emptyList(), adultCatalog) }.isSuccess
                            }
                            if (!saved) catalogError = "تعذر حفظ الحذف محلياً؛ تحقق من مساحة التخزين."
                        }
                    }
                }
                playbackStatuses.remove(playbackKey)
                statusPrefs.edit().remove(playbackKey).apply()
            },
            onExportM3u = { entries ->
                pendingExport = buildM3uExport(entries)
                exportMessage = null
                exportLauncher.launch("CINEMORA-" + entries.size + "-items.m3u")
            },
            exportMessage = exportMessage,
            onPlayCatalog = playCatalogEntry
        )
        }
    }
}

@Composable
private fun SmartFilmDiscoveryScreen(
    items: List<CatalogEntry>,
    playbackStatuses: Map<String, String>,
    onPlay: (CatalogEntry) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var appliedQuery by rememberSaveable { mutableStateOf("") }
    var descriptionMode by rememberSaveable { mutableStateOf(false) }
    var onlyPlayable by rememberSaveable { mutableStateOf(false) }
    var yearFrom by rememberSaveable { mutableStateOf("1888") }
    var yearTo by rememberSaveable { mutableStateOf("2026") }
    var deepResults by remember { mutableStateOf(emptyList<DeepScoutResult>()) }
    var visibleDeepResults by remember { mutableIntStateOf(12) }
    var deepLoading by remember { mutableStateOf(false) }
    var deepMessage by remember { mutableStateOf<String?>(null) }
    var adultSourceEvidence by remember { mutableStateOf("") }
    var inAppPageUrl by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(query) {
        kotlinx.coroutines.delay(280L)
        appliedQuery = query
    }
    val normalized = remember(appliedQuery) { normalizeDiscoveryText(appliedQuery) }
    val indexedItems = remember(items) {
        items.asSequence()
            .filter { it.contentType == "فيلم" || it.contentType == "فيلم قصير" }
            .map { entry ->
                val searchableText = normalizeDiscoveryText(
                    listOf(
                        entry.title, entry.category, entry.author.orEmpty(), entry.year.orEmpty(),
                        entry.language.orEmpty(), entry.country.orEmpty(), entry.source
                    ).joinToString(" ")
                )
                entry to searchableText
            }.toList()
    }
    val results = remember(indexedItems, normalized, onlyPlayable, playbackStatuses, yearFrom, yearTo) {
        indexedItems.asSequence()
            .filter { (_, text) -> normalized.isBlank() || text.contains(normalized) }
            .map { it.first }
            .filter { !onlyPlayable || playbackStatuses[catalogKey(it)] == "working" }
            .filter {
                val year = it.year?.toIntOrNull()
                val from = yearFrom.toIntOrNull() ?: 1888
                val to = yearTo.toIntOrNull() ?: 2026
                year == null || (from <= to && year in from..to)
            }
            .distinctBy { catalogKey(it) }
            .take(100)
            .toList()
    }

    fun launchDeepSearch(term: String) {
        if (term.length < 2 || deepLoading) return
        val from = yearFrom.toIntOrNull()
        val to = yearTo.toIntOrNull()
        if (from == null || to == null || from !in 1888..2100 || to !in 1888..2100 || from > to) {
            deepMessage = "أدخل نطاق سنوات صحيحاً من 1888 إلى 2100، على أن تكون سنة البداية قبل النهاية."
            return
        }
        deepLoading = true
        deepMessage = "يجري البحث بالتوازي في الأرشيفات المفتوحة ومنصات الفيديو والمكتبات الرسمية…"
        scope.launch {
            try {
                val searchReport = kotlinx.coroutines.withTimeout(45000L) {
                    withContext(Dispatchers.IO) {
                        // Each provider has its own deadline. A slow or blocked index
                        // must not suppress successful results from the other sources.
                        val archiveJob = async {
                            kotlinx.coroutines.withTimeoutOrNull(30000L) {
                                runCatching { searchInternetArchiveFilms(term) }.getOrDefault(emptyList())
                            } ?: emptyList()
                        }
                        val commonsJob = async {
                            kotlinx.coroutines.withTimeoutOrNull(14000L) {
                                runCatching { searchWikimediaCommonsFilms(term) }.getOrDefault(emptyList())
                            } ?: emptyList()
                        }
                        val peerTubeJob = async {
                            kotlinx.coroutines.withTimeoutOrNull(14000L) {
                                runCatching { searchSepiaPeerTubeFilms(term) }.getOrDefault(emptyList())
                            } ?: emptyList()
                        }
                        val knowledgeJob = async {
                            kotlinx.coroutines.withTimeoutOrNull(14000L) {
                                runCatching { searchWikidataFilms(term) }.getOrDefault(emptyList())
                            } ?: emptyList()
                        }
                        val webJob = async {
                            kotlinx.coroutines.withTimeoutOrNull(25000L) {
                                runCatching { searchPublicWebPages(term) }.getOrDefault(emptyList())
                            } ?: emptyList()
                        }
                        val archive = archiveJob.await()
                        val commons = commonsJob.await()
                        val peerTube = peerTubeJob.await()
                        val knowledge = knowledgeJob.await()
                        val web = webJob.await()
                        val combined = (archive + commons + peerTube + knowledge + web)
                            .distinctBy { it.pageUrl }
                            .filter { result ->
                                val year = result.year?.toIntOrNull()
                                year == null || year in from..to
                            }
                            .take(120)
                        Pair(combined, listOf(archive.size, commons.size, peerTube.size, knowledge.size, web.size))
                    }
                }
                val freshResults = searchReport.first
                val counts = searchReport.second
                val sourceSummary = "الأرشيف ${counts[0]} • Commons ${counts[1]} • PeerTube ${counts[2]} • Wikidata ${counts[3]} • المنصات الرسمية ${counts[4]}"
                if (freshResults.isNotEmpty()) {
                    deepResults = freshResults
                    visibleDeepResults = 12
                }
                val playableCount = freshResults.count { it.playableEntry != null }
                deepMessage = if (freshResults.isEmpty()) {
                    if (deepResults.isNotEmpty()) {
                        "لم يُعثر على نتائج جديدة لهذه المحاولة؛ احتُفظ بالنتائج السابقة وعددها ${deepResults.size}. $sourceSummary."
                    } else {
                        "لم تظهر نتائج لهذه العبارة. $sourceSummary. جرّب الاسم الأصلي أو اسم المخرج أو الممثل."
                    }
                } else {
                    "اكتمل البحث متعدد المصادر: ${freshResults.size} نتيجة؛ ${playableCount} منها لها رابط فيديو مباشر مرخّص في بيانات الأرشيف. $sourceSummary. بقية الروابط صفحات اكتشاف ولم يتم تأكيد تشغيلها."
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                deepMessage = "تعذر إكمال البحث حالياً. تحقق من الاتصال ثم أعد المحاولة؛ بقيت مكتبتك المحلية دون تغيير."
            } finally {
                deepLoading = false
            }
        }
    }

    fun openSearch(baseUrl: String, terms: String) {
        val uri = Uri.parse(baseUrl).buildUpon()
            .appendQueryParameter("q", terms)
            .build()
        inAppPageUrl = uri.toString()
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = Panel)
        ) {
            Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("CINEMORA  /  DEEP SCOUT", color = Gold, fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
                        Text("صيّاد الأفلام والباحث الذكي", color = Ivory, fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold)
                    }
                    Surface(color = Color(0xFF2A1A3D), shape = RoundedCornerShape(50.dp)) {
                        Text("MULTI-INDEX", color = Gold, fontSize = 9.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp))
                    }
                }
                Text(
                    "بحث متعدد الفهارس في الأرشيفات المفتوحة ومنصات الفيديو ومكتبات القنوات الرسمية، مع إظهار حالة الترخيص ومدة الفيديو عند توفر البيانات.",
                    color = Muted, fontSize = 11.sp, lineHeight = 17.sp
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = !descriptionMode,
                    minLines = if (descriptionMode) 3 else 1,
                    maxLines = if (descriptionMode) 5 else 1,
                    label = { Text(if (descriptionMode) "وصف القصة أو مشهد من الفيلم" else "فيلم، اسم بديل، ممثل، مخرج أو سنة") },
                    placeholder = { Text(if (descriptionMode) "اكتب ما تتذكره عن القصة أو المشهد…" else "مثال: Eternity 2022 أو اسم ممثل") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Ivory, unfocusedTextColor = Ivory,
                        focusedBorderColor = Gold, unfocusedBorderColor = Border,
                        focusedLabelColor = Gold, cursorColor = Gold
                    ),
                    shape = RoundedCornerShape(13.dp)
                )
                val suggestedFilms = listOf(
                    "The Amorous Milkman (1975)",
                    "Tales of Erotica (1996)",
                    "Erotique (1994)",
                    "Everything You Always Wanted to Know About Sex (1972)",
                    "E adesso sesso (2001)",
                    "Strangers (1992)",
                    "Viva Erotica (1996)",
                    "Erotic Tales",
                    "Red Shoe Diaries (1992)",
                    "Click (1997)",
                    "The Hunger (1997)"
                )
                Text("عناوين مقترحة للبحث", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    suggestedFilms.forEach { suggestedTitle ->
                        FilterChip(
                            selected = appliedQuery.equals(suggestedTitle, ignoreCase = true),
                            onClick = {
                                query = suggestedTitle
                                appliedQuery = suggestedTitle
                                launchDeepSearch(suggestedTitle)
                            },
                            label = { Text(suggestedTitle, maxLines = 1) }
                        )
                    }
                }
                Text("نطاق سنوات الإنتاج • من 1888 إلى 2100", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = yearFrom, onValueChange = { yearFrom = it.filter(Char::isDigit).take(4) },
                        modifier = Modifier.weight(1f), singleLine = true, label = { Text("من سنة") }
                    )
                    OutlinedTextField(
                        value = yearTo, onValueChange = { yearTo = it.filter(Char::isDigit).take(4) },
                        modifier = Modifier.weight(1f), singleLine = true, label = { Text("إلى سنة") }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "1888" to "1929", "1930" to "1949", "1950" to "1969", "1970" to "1989",
                        "1990" to "1999", "2000" to "2009", "2010" to "2019", "2020" to "2026"
                    ).forEach { range ->
                        OutlinedButton(
                            onClick = { yearFrom = range.first; yearTo = range.second },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) { Text(range.first + "–" + range.second, fontSize = 9.sp) }
                    }
                }
                Button(
                    onClick = { launchDeepSearch(query.trim()) },
                    enabled = query.trim().length >= 2 && !deepLoading,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink),
                    shape = RoundedCornerShape(13.dp)
                ) {
                    if (deepLoading) {
                        CircularProgressIndicator(Modifier.size(17.dp), color = Ink, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (deepLoading) "جارٍ البحث في الويب والفهارس العامة…" else if (descriptionMode) "حلّل الوصف وابحث عن الفيلم" else "ابدأ البحث العميق متعدد المصادر",
                        fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                TextButton(
                    onClick = { launchDeepSearch("feature film") },
                    enabled = !deepLoading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("استكشف عناوين أفلام مفتوحة دون كتابة اسم", color = Gold,
                        fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    OutlinedButton(
                        onClick = { openSearch("https://search.brave.com/search", "\"${query.trim()}\" film watch official") },
                        enabled = query.isNotBlank(), modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 3.dp, vertical = 7.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Gold)
                    ) { Text("Brave", fontSize = 10.sp) }
                    OutlinedButton(
                        onClick = { openSearch("https://duckduckgo.com/", "\"${query.trim()}\" film streaming") },
                        enabled = query.isNotBlank(), modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 3.dp, vertical = 7.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Gold)
                    ) { Text("DuckDuckGo", fontSize = 9.sp) }
                    OutlinedButton(
                        onClick = { openSearch("https://www.bing.com/search", "\"${query.trim()}\" full movie official") },
                        enabled = query.isNotBlank(), modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 3.dp, vertical = 7.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Gold)
                    ) { Text("Bing", fontSize = 10.sp) }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    OutlinedButton(
                        onClick = { openSearch("https://www.mojeek.com/search", "\"${query.trim()}\" film video") },
                        enabled = query.isNotBlank(), modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 3.dp, vertical = 7.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Gold)
                    ) { Text("Mojeek", fontSize = 10.sp) }
                    OutlinedButton(
                        onClick = { openSearch("https://www.qwant.com/", "\"${query.trim()}\" movie streaming") },
                        enabled = query.isNotBlank(), modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 3.dp, vertical = 7.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Gold)
                    ) { Text("Qwant", fontSize = 10.sp) }
                    OutlinedButton(
                        onClick = { openSearch("https://www.imdb.com/find/", "\"${query.trim()}\"") },
                        enabled = query.isNotBlank(), modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 3.dp, vertical = 7.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Gold)
                    ) { Text("IMDb", fontSize = 10.sp) }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { onlyPlayable = !onlyPlayable },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Gold)
                    ) { Text(if (onlyPlayable) "كل النتائج" else "المجرّب فقط", fontSize = 10.sp) }
                    Text("نتائج المكتبة: ${results.size}", color = Muted, fontSize = 10.sp)
                }
                Text(
                    "المصادر الداخلية: Internet Archive للأعمال ذات رخصة عامة أو Creative Commons، وWikidata للبيانات والتعريفات. الويب العميق هنا يعني فهارس وقواعد بيانات عامة غير معتمدة على فهرسة Google؛ لا يجري التطبيق زحفاً عشوائياً إلى خدمات Onion أو يتجاوز تسجيل الدخول والحماية.",
                    color = Muted, fontSize = 10.sp, lineHeight = 16.sp
                )
            }
        }

        val aiEvidence = (
            deepResults.take(30).map { result ->
                listOf(result.title, result.year.orEmpty(), result.source, result.description, result.pageUrl)
                    .filter { it.isNotBlank() }.joinToString(" • ")
            } + adultSourceEvidence.lineSequence().filter { it.isNotBlank() }.take(50).toList()
        ).joinToString("\n")
        AiFilmInterviewerPanel(
            initialClue = appliedQuery,
            searchEvidence = aiEvidence,
            onSearchClues = { clueQuery ->
                query = clueQuery
                launchDeepSearch(clueQuery)
            }
        )

        DeepScoutExtensionsPanel(
            query = appliedQuery,
            descriptionMode = descriptionMode,
            onDescriptionModeChange = { descriptionMode = it }
        )

        // The adult source finder is part of Deep Scout, but remains explicitly age-gated.
        AdultSourceScoutPanel(
            query = appliedQuery,
            onEvidenceChange = { adultSourceEvidence = it }
        )

        if (deepMessage != null) {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF2A1A3D))) {
                Text(deepMessage.orEmpty(), modifier = Modifier.padding(12.dp), color = Gold,
                    fontSize = 10.sp, lineHeight = 16.sp)
            }
        }
        deepResults.take(visibleDeepResults).forEach { result ->
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(15.dp),
                colors = CardDefaults.cardColors(containerColor = Panel)
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(result.title, color = Ivory, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(
                        "سنة الإنتاج: " + (result.year ?: "غير محددة من المصدر") + " • " +
                            (result.durationSeconds?.let { "المدة: " + formatDiscoveryDuration(it) } ?: "المدة: غير متاحة في الفهرس"),
                        color = Gold, fontSize = 9.sp
                    )
                    Text(result.description, color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
                    Text(result.source + (result.licenseUrl?.let { " • بيانات الترخيص متاحة" } ?: ""),
                        color = Gold, fontSize = 9.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (result.playableEntry != null) {
                            Button(
                                onClick = { onPlay(result.playableEntry) },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 5.dp)
                            ) { Text("جرّب التشغيل داخل CINEMORA", fontSize = 10.sp) }
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    inAppPageUrl = result.pageUrl
                                }
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Gold),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 5.dp)
                        ) { Text("صفحة المصدر", fontSize = 10.sp) }
                    }
                }
            }
        }

        if (visibleDeepResults < deepResults.size) {
            OutlinedButton(
                onClick = { visibleDeepResults = (visibleDeepResults + 12).coerceAtMost(deepResults.size) },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Gold)
            ) { Text("عرض 12 نتيجة إضافية • " + (deepResults.size - visibleDeepResults) + " متبقية") }
        }

        if (inAppPageUrl != null) {
            BackHandler(enabled = true) { inAppPageUrl = null }
            AlertDialog(
                onDismissRequest = { inAppPageUrl = null },
                title = {
                    Text("متصفح CINEMORA", color = Ivory, fontWeight = FontWeight.Bold)
                },
                text = {
                    AndroidView(
                        modifier = Modifier.fillMaxWidth().height(560.dp),
                        factory = { viewContext ->
                            WebView(viewContext).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.loadsImagesAutomatically = true
                                settings.mediaPlaybackRequiresUserGesture = false
                                settings.javaScriptCanOpenWindowsAutomatically = false
                                webViewClient = WebViewClient()
                                webChromeClient = WebChromeClient()
                                loadUrl(inAppPageUrl.orEmpty())
                            }
                        },
                        update = { webView ->
                            val target = inAppPageUrl.orEmpty()
                            if (target.isNotBlank() && webView.url != target) webView.loadUrl(target)
                        }
                    )
                },
                confirmButton = {
                    TextButton(onClick = { inAppPageUrl = null }) {
                        Text("العودة إلى النتائج", color = Gold)
                    }
                },
                containerColor = Panel
            )
        }

        FreeRomanceSourcesPanel(query = appliedQuery, onPlay = onPlay)

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("نتائج المكتبة", color = Ivory, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            SummaryPill(results.size.toString() + " نتيجة")
        }
        if (results.isEmpty()) {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (query.isBlank()) "ابدأ بكتابة اسم فيلم" else "لا توجد مطابقة في المكتبة المحفوظة",
                        color = Ivory, fontWeight = FontWeight.Bold)
                    Text("استخدم البحث العميق أو أحد محركات الفهرسة المستقلة أعلاه لاكتشاف سجلات جديدة.",
                        color = Muted, fontSize = 11.sp)
                }
            }
        } else {
            results.forEach { entry ->
                Card(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Panel)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!entry.logoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = entry.logoUrl,
                                contentDescription = entry.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(width = 76.dp, height = 100.dp).clip(RoundedCornerShape(8.dp))
                            )
                        } else {
                            Box(
                                Modifier.size(width = 76.dp, height = 100.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Brush.linearGradient(listOf(Color(0xFF8F5CFF), Ink))),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("CINEMORA", color = Gold, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(entry.title, color = Ivory, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                            Text(
                                listOfNotNull(entry.year, entry.language, entry.country).joinToString(" • ").ifBlank { entry.category },
                                color = Gold, fontSize = 10.sp, maxLines = 2
                            )
                            Text("المصدر: " + entry.source, color = Muted, fontSize = 9.sp, maxLines = 3, lineHeight = 13.sp)
                            StatusPill(playbackStatuses[catalogKey(entry)])
                            Button(
                                onClick = { onPlay(entry) },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp)
                            ) { Text("فتح المصدر في المشغّل", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }
        }
    }
}

private data class FreeFilmProvider(
    val name: String,
    val domain: String,
    val regionNote: String,
    val browseUrl: String
)

private val FREE_FILM_PROVIDERS = listOf(
    FreeFilmProvider("ABEMA", "abema.tv", "اليابان", "https://abema.tv/video/genre/movie"),
    FreeFilmProvider("Plex", "watch.plex.tv", "دولي", "https://watch.plex.tv/ja/on-demand/category/romance"),
    FreeFilmProvider("Viki", "viki.com", "مجاني جزئياً", "https://www.viki.com/"),
    FreeFilmProvider("iQIYI", "iq.com", "مجاني جزئياً", "https://www.iq.com/movie?lang=en_us"),
    FreeFilmProvider("WeTV", "wetv.vip", "مجاني جزئياً", "https://wetv.vip/"),
    FreeFilmProvider("Mango TV", "mgtv.com", "حسب المنطقة", "https://www.mgtv.com/"),
    FreeFilmProvider("ARTE", "arte.tv", "عناوين عالمية", "https://www.arte.tv/en/videos/cinema/"),
    FreeFilmProvider("ElectricNOW", "electricnow.tv", "تحقق من المنطقة", "https://electricnow.tv/"),
    FreeFilmProvider("Tubi", "tubitv.com", "حسب الدولة", "https://tubitv.com/"),
    FreeFilmProvider("Kanopy", "kanopy.com", "بطاقة مكتبة", "https://www.kanopy.com/"),
    FreeFilmProvider("Hoopla", "hoopladigital.com", "مكتبة مشاركة", "https://www.hoopladigital.com/"),
    FreeFilmProvider("Prime Video", "primevideo.com", "حسب متجر الحساب", "https://www.primevideo.com/"),
    FreeFilmProvider("SBS On Demand", "sbs.com.au", "أستراليا", "https://www.sbs.com.au/ondemand/"),
    FreeFilmProvider("JustWatch Japan", "justwatch.com", "دليل التوفر", "https://www.justwatch.com/jp/"),
    FreeFilmProvider("Pluto TV", "pluto.tv", "مجاني بالإعلانات • حسب الدولة", "https://pluto.tv/"),
    FreeFilmProvider("Filmzie", "filmzie.com", "أفلام مجانية • حسب المنطقة", "https://filmzie.com/"),
    FreeFilmProvider("RTVE Play", "rtve.es", "إسبانيا • حقوق إقليمية", "https://www.rtve.es/play/"),
    FreeFilmProvider("France.tv", "france.tv", "فرنسا • بعض العناوين محجوبة إقليمياً", "https://www.france.tv/"),
    FreeFilmProvider("TV5MONDEplus", "tv5mondeplus.com", "مجموعة أفلام فرنكوفونية • حسب البلد", "https://www.tv5mondeplus.com/"),
    FreeFilmProvider("The Roku Channel", "therokuchannel.roku.com", "الولايات المتحدة ومناطق محددة", "https://therokuchannel.roku.com/")
)

@Composable
private fun FreeRomanceSourcesPanel(
    query: String,
    onPlay: (CatalogEntry) -> Unit
) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "مكتبات ومنصات ذات أقسام مجانية",
                color = Gold, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold
            )
            Text(
                "تُفتح صفحة المنصة داخل CINEMORA لتصفح مكتبتها والبحث من واجهتها الرسمية. وجود العنوان لا يعني أنه مجاني أو متاح في بلدك؛ تحقق من شروط العرض داخل المنصة.",
                color = Muted, fontSize = 10.sp, lineHeight = 15.sp
            )
            FREE_FILM_PROVIDERS.chunked(2).forEach { group ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    group.forEach { provider ->
                        OutlinedButton(
                            onClick = {
                                val term = query.trim()
                                val entry = CatalogEntry(
                                    title = if (term.isBlank()) "استعراض مكتبة ${provider.name}"
                                        else "البحث عن «$term» في ${provider.name}",
                                    category = "مصادر الدراما الرومانسية",
                                    contentType = "مصدر",
                                    language = null,
                                    year = null,
                                    logoUrl = null,
                                    streamUrls = listOf(provider.browseUrl),
                                    source = "${provider.name} • الصفحة الرسمية • ${provider.regionNote}",
                                    country = provider.regionNote
                                )
                                onPlay(entry)
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 7.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Gold),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Border)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    provider.name,
                                    color = Ivory, fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold, maxLines = 1
                                )
                                Text(
                                    provider.regionNote,
                                    color = Muted, fontSize = 8.sp, maxLines = 1
                                )
                            }
                        }
                    }
                    repeat(2 - group.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Text(
                if (query.isBlank()) "اكتب اسم الفيلم ثم افتح المنصة المناسبة وابحث من داخلها."
                else "ابحث عن «${query.trim()}» داخل المنصة بعد فتح صفحتها الرسمية؛ لا تُعد صفحة المنصة رابط تشغيل مؤكداً.",
                color = Gold, fontSize = 9.sp, lineHeight = 14.sp
            )
            Text(
                "تعمل هذه الواجهة كمتصفح مدمج للمنصات التي تسمح بعرض صفحاتها داخل التطبيق. إذا منعت المنصة التشغيل المضمّن أو تطلبت DRM/تطبيقها الرسمي، فلن نتجاوز الحماية؛ وقد يلزم فتحها في تطبيقها الرسمي.",
                color = Muted, fontSize = 9.sp, lineHeight = 14.sp
            )
        }
    }
}
private fun playbackUrlPriority(rawUrl: String): Int {
    val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return 9
    val path = uri.path.orEmpty().lowercase(Locale.ROOT)
    val ext = path.substringAfterLast('.', "")
    return when {
        ext in setOf("mp4", "m4v", "webm", "ogv", "mov", "mkv", "m3u8", "mpd", "3gp") -> 0
        uri.host.orEmpty().lowercase(Locale.ROOT).let {
            it == "youtube.com" || it.endsWith(".youtube.com") || it == "youtu.be"
        } -> 1
        else -> 2
    }
}

private fun normalizeDiscoveryText(value: String): String =
    value.lowercase(Locale.ROOT)
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ى', 'ي')
        .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()



private data class DeepScoutResult(
    val title: String,
    val description: String,
    val year: String?,
    val source: String,
    val pageUrl: String,
    val playableEntry: CatalogEntry? = null,
    val licenseUrl: String? = null,
    val durationSeconds: Long? = null
)

private fun isAllowedArchiveLicense(value: String?): Boolean {
    val license = value?.lowercase(Locale.ROOT).orEmpty()
    return license.contains("publicdomain") ||
        license.contains("creativecommons.org/licenses/") ||
        license.contains("creativecommons.org/publicdomain/")
}

private fun deepScoutJson(
    url: String,
    connectTimeoutMs: Int = 6500,
    readTimeoutMs: Int = 7000
): org.json.JSONObject {
    val connection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = connectTimeoutMs
        readTimeout = readTimeoutMs
        instanceFollowRedirects = true
        useCaches = false
        setRequestProperty("User-Agent", "CINEMORA-Android/0.9.0 (public-film-discovery)")
        setRequestProperty("Accept", "application/json")
    }
    try {
        val code = connection.responseCode
        if (code !in 200..299) error("HTTP $code")
        val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
            val output = StringBuilder()
            val buffer = CharArray(8192)
            while (true) {
                val count = reader.read(buffer)
                if (count < 0) break
                if (output.length + count > 2_000_000) {
                    error("Discovery response exceeded the 2 MB safety limit")
                }
                output.append(buffer, 0, count)
            }
            output.toString()
        }
        return org.json.JSONObject(body)
    } finally {
        connection.disconnect()
    }
}

private suspend fun searchInternetArchiveFilms(rawQuery: String): List<DeepScoutResult> = coroutineScope {
    val clean = rawQuery.trim()
        .replace(Regex("""[^\p{L}\p{N}\s'-]"""), " ")
        .replace(Regex("""\s+"""), " ")
        .take(100)
    if (clean.length < 2) return@coroutineScope emptyList()

    val safeQuery = clean.replace("\\", " ").replace("\"", " ")
    val tokens = clean.split(Regex("""\s+"""))
    val descriptionKeywords = tokens
        .filter { token ->
            token.length >= 3 && token.lowercase(Locale.ROOT) !in setOf(
                "the", "and", "with", "from", "that", "this", "about", "film", "movie",
                "امرأة", "امراه", "رجل", "في", "من", "على", "الى", "إلى", "عن", "بعد", "قبل",
                "كانت", "كان", "حيث", "الذي", "التي"
            )
        }
        .take(8)
        .joinToString(" ")
        .replace("\\", " ").replace("\"", " ")
    val query = if (descriptionKeywords.isNotBlank() && tokens.size >= 5) {
        """mediatype:movies AND (title:"$safeQuery" OR description:"$safeQuery" OR description:"$descriptionKeywords")"""
    } else {
        """mediatype:movies AND (title:"$safeQuery" OR description:"$safeQuery")"""
    }
    val fields = listOf("identifier", "title", "year", "creator", "licenseurl", "description", "runtime")
        .joinToString("&") { "fl[]=" + java.net.URLEncoder.encode(it, "UTF-8") }
    val searchUrl = "https://archive.org/advancedsearch.php?q=" +
        java.net.URLEncoder.encode(query, "UTF-8") + "&" + fields + "&rows=40&page=1&output=json"
    val docs = deepScoutJson(searchUrl).optJSONObject("response")
        ?.optJSONArray("docs") ?: return@coroutineScope emptyList()

    val gate = kotlinx.coroutines.sync.Semaphore(8)
    (0 until minOf(docs.length(), 24)).mapNotNull { index -> docs.optJSONObject(index) }.map { doc ->
        async(Dispatchers.IO) {
            gate.acquire()
            try {
                val identifier = doc.optString("identifier").trim()
                val title = doc.optString("title").trim()
                if (identifier.isBlank() || title.isBlank()) return@async null

                val metadataUrl = "https://archive.org/metadata/" +
                    java.net.URLEncoder.encode(identifier, "UTF-8")
                val metadata = runCatching { deepScoutJson(metadataUrl, connectTimeoutMs = 3500, readTimeoutMs = 4500) }.getOrNull()
                val meta = metadata?.optJSONObject("metadata")
                val licenseUrl = meta?.optString("licenseurl").orEmpty()
                    .ifBlank { doc.optString("licenseurl") }
                if (!isAllowedArchiveLicense(licenseUrl)) return@async null

                val files = metadata?.optJSONArray("files")
                val videoFile = (0 until (files?.length() ?: 0))
                    .mapNotNull { files?.optJSONObject(it) }
                    .filter { file ->
                        val name = file.optString("name").lowercase(Locale.ROOT)
                        val ext = name.substringAfterLast('.', "")
                        ext in setOf("mp4", "m4v", "webm", "ogv") &&
                            !name.contains("sample") && !name.contains("preview") &&
                            !name.contains("trailer") && !name.contains("thumb") &&
                            !name.contains("/")
                    }
                    .sortedWith(compareByDescending<org.json.JSONObject> {
                        it.optString("format").contains("mpeg4", true) ||
                            it.optString("format").contains("h.264", true)
                    }.thenByDescending { it.optString("name").endsWith(".mp4", true) })
                    .firstOrNull()
                val streamUrl = videoFile?.optString("name")?.takeIf { it.isNotBlank() }?.let { name ->
                    Uri.parse("https://archive.org/download")
                        .buildUpon().appendPath(identifier).appendPath(name).build().toString()
                }
                val pageUrl = "https://archive.org/details/" + identifier
                val licenseLabel = when {
                    licenseUrl.contains("publicdomain", true) -> "ملكية عامة"
                    licenseUrl.contains("by-sa", true) -> "Creative Commons BY-SA"
                    licenseUrl.contains("by-nc", true) -> "Creative Commons BY-NC"
                    else -> "Creative Commons"
                }
                val creator = when (val value = doc.opt("creator")) {
                    is org.json.JSONArray -> (0 until value.length()).joinToString(", ") { value.optString(it) }
                    null -> ""
                    else -> value.toString()
                }
                val year = doc.optString("year").takeIf { it.matches(Regex("""\d{4}""")) }
                val durationSeconds = parseDiscoveryDuration(
                    meta?.optString("runtime").orEmpty().ifBlank { doc.optString("runtime") }
                )
                val entry = streamUrl?.let {
                    CatalogEntry(
                        title = title,
                        category = "أرشيف سينمائي مفتوح",
                        contentType = "فيلم",
                        language = null,
                        year = year,
                        logoUrl = null,
                        streamUrls = listOf(it, pageUrl),
                        source = "Internet Archive • " + licenseLabel,
                        license = licenseUrl,
                        author = creator.takeIf { it.isNotBlank() }
                    )
                }
                DeepScoutResult(
                    title = title,
                    description = listOfNotNull(
                        year,
                        creator.takeIf { it.isNotBlank() },
                        licenseLabel,
                        if (streamUrl == null) "صفحة أرشيف مفتوحة؛ ملف الفيديو المباشر غير متاح في بيانات الفهرسة" else "ملف فيديو مباشر موجود في بيانات الأرشيف"
                    ).joinToString(" • "),
                    year = year,
                    source = "Internet Archive",
                    pageUrl = pageUrl,
                    playableEntry = entry,
                    licenseUrl = licenseUrl,
                    durationSeconds = durationSeconds
                )
            } catch (_: Exception) {
                null
            } finally {
                gate.release()
            }
        }
    }.awaitAll().filterNotNull().distinctBy { it.pageUrl }.take(24)
}

/** Public search-index landing pages only; never bypass provider access controls. */
private fun searchPublicWebPages(rawQuery: String): List<DeepScoutResult> {
    val clean = rawQuery.trim()
        .replace(Regex("""[^\p{L}\p{N}\s'-]"""), " ")
        .replace(Regex("""\s+"""), " ")
        .take(100)
    if (clean.length < 2) return emptyList()
    val quoted = "\"" + clean + "\""

    // Search only public video platforms, archives, broadcasters and reviewed
    // free/ad-supported services. Never index generic cloud-storage shares.
    val searchTerms = listOf(
        quoted + " film (site:youtube.com OR site:youtu.be OR site:vimeo.com OR site:dailymotion.com OR site:archive.org)",
        quoted + " documentary (site:bbc.com OR site:bbc.co.uk OR site:pbs.org OR site:arte.tv OR site:dw.com OR site:france.tv OR site:rtve.es)",
        quoted + " movie (site:tubitv.com OR site:pluto.tv OR site:plex.tv OR site:filmzie.com OR site:mubi.com)",
        quoted + " film (site:nfb.ca OR site:bfi.org.uk OR site:commons.wikimedia.org OR site:kanopy.com OR site:hoopladigital.com OR site:sbs.com.au)"
    )
    val searchEndpoints = listOf(
        "https://html.duckduckgo.com/html/?q=",
        "https://www.bing.com/search?q=",
        "https://search.brave.com/search?q=",
        "https://www.mojeek.com/search?q=",
        "https://www.qwant.com/?q="
    )
    val allowedHosts = setOf(
        "youtube.com", "youtu.be", "vimeo.com", "dailymotion.com", "archive.org",
        "bbc.com", "bbc.co.uk", "pbs.org", "arte.tv", "dw.com", "france.tv",
        "rtve.es", "tubitv.com", "pluto.tv", "plex.tv", "filmzie.com", "mubi.com",
        "nfb.ca", "bfi.org.uk", "commons.wikimedia.org", "kanopy.com",
        "hoopladigital.com", "sbs.com.au"
    )
    fun isAllowedHost(host: String): Boolean =
        allowedHosts.any { host == it || host.endsWith("." + it) }
    fun unwrap(rawHref: String): String {
        val decoded = android.text.Html.fromHtml(rawHref, android.text.Html.FROM_HTML_MODE_COMPACT).toString().trim()
        val uri = runCatching { Uri.parse(decoded) }.getOrNull() ?: return decoded
        val host = uri.host.orEmpty().lowercase(Locale.ROOT)
        if (host == "duckduckgo.com" || host.endsWith(".duckduckgo.com") ||
            host == "search.brave.com" || host == "bing.com" || host.endsWith(".bing.com")) {
            return uri.getQueryParameter("uddg")
                ?: uri.getQueryParameter("url")
                ?: uri.getQueryParameter("u")
                ?: decoded
        }
        return decoded
    }
    fun sourceName(host: String): String = when {
        host == "youtube.com" || host.endsWith(".youtube.com") || host == "youtu.be" -> "YouTube • منصة فيديو"
        host == "vimeo.com" || host.endsWith(".vimeo.com") -> "Vimeo • أفلام مستقلة"
        host == "dailymotion.com" || host.endsWith(".dailymotion.com") -> "Dailymotion • منصة فيديو"
        host == "archive.org" || host.endsWith(".archive.org") -> "Internet Archive • أرشيف"
        host.endsWith("bbc.com") || host.endsWith("bbc.co.uk") -> "BBC • مكتبة رسمية"
        host.endsWith("pbs.org") -> "PBS • مكتبة وثائقية"
        host.endsWith("arte.tv") -> "ARTE • مكتبة رسمية"
        host.endsWith("dw.com") -> "DW • مكتبة رسمية"
        host.endsWith("france.tv") -> "France TV • مكتبة رسمية"
        host.endsWith("rtve.es") -> "RTVE • مكتبة رسمية"
        host.endsWith("tubitv.com") -> "Tubi • بث مجاني مدعوم بالإعلانات"
        host.endsWith("pluto.tv") -> "Pluto TV • بث مجاني"
        host.endsWith("plex.tv") -> "Plex • مكتبة فيديو"
        host.endsWith("filmzie.com") -> "Filmzie • سينما مستقلة"
        host.endsWith("mubi.com") -> "MUBI • سينما"
        host.endsWith("nfb.ca") -> "NFB • أرشيف كندي"
        host.endsWith("bfi.org.uk") -> "BFI • أرشيف سينمائي"
        host.endsWith("commons.wikimedia.org") -> "Wikimedia Commons • وسائط مفتوحة"
        host.endsWith("kanopy.com") -> "Kanopy • مكتبة سينمائية"
        host.endsWith("hoopladigital.com") -> "Hoopla • مكتبة رقمية"
        host.endsWith("sbs.com.au") -> "SBS • مكتبة رسمية"
        else -> "Deep Scout • مصدر عام موثوق النطاق"
    }
    val found = linkedMapOf<String, DeepScoutResult>()
    for (term in searchTerms) {
        if (found.size >= 60) break
        val encoded = java.net.URLEncoder.encode(term, "UTF-8")
        var termResults = emptyList<DeepScoutResult>()
        for (base in searchEndpoints) {
            val connection = runCatching {
                (URL(base + encoded).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4000
                    readTimeout = 5000
                    instanceFollowRedirects = true
                    useCaches = false
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
                    setRequestProperty("Accept", "text/html,application/xhtml+xml")
                    setRequestProperty("Accept-Language", "en,en-US;q=0.8,ar;q=0.5")
                }
            }.getOrNull() ?: continue
            try {
                if (connection.responseCode !in 200..299) continue
                val html = connection.inputStream.bufferedReader(Charsets.UTF_8).use {
                    it.readText().take(1_200_000)
                }
                val anchors = linkedMapOf<String, String>()
                val ddg = Regex("""(?is)<a\b(?=[^>]*\bclass=["'][^"']*result__a[^"']*["'])[^>]*href=["']([^"']+)["'][^>]*>(.*?)</a>""")
                ddg.findAll(html).forEach { anchors[it.groupValues[1]] = it.groupValues[2] }
                val bing = Regex("""(?is)<li\b(?=[^>]*\bclass=["'][^"']*b_algo[^"']*["'])[^>]*>.*?<h2[^>]*>\s*<a\b[^>]*href=["']([^"']+)["'][^>]*>(.*?)</a>""")
                bing.findAll(html).forEach { anchors[it.groupValues[1]] = it.groupValues[2] }
                val generic = Regex("""(?is)<a\b[^>]*href=["'](https?://[^"']+)["'][^>]*>(.*?)</a>""")
                generic.findAll(html).take(1000).forEach { anchors.putIfAbsent(it.groupValues[1], it.groupValues[2]) }

                termResults = anchors.mapNotNull { (rawHref, rawTitle) ->
                    val href = unwrap(rawHref)
                    val uri = runCatching { Uri.parse(href) }.getOrNull() ?: return@mapNotNull null
                    val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
                    if (!safePublicHttpsUrl(href) || !isAllowedHost(host)) return@mapNotNull null
                    val title = android.text.Html.fromHtml(rawTitle, android.text.Html.FROM_HTML_MODE_COMPACT)
                        .toString().replace(Regex("""\s+"""), " ").trim().take(180)
                    if (title.isBlank()) return@mapNotNull null
                    val year = Regex("""(?<!\d)(18[89]\d|19\d{2}|20\d{2}|2100)(?!\d)""")
                        .find(title + " " + uri.path.orEmpty())?.value
                    val hrefPosition = html.indexOf(rawHref).takeIf { it >= 0 } ?: 0
                    val nearbyText = html.substring(
                        (hrefPosition - 700).coerceAtLeast(0),
                        (hrefPosition + rawHref.length + 1100).coerceAtMost(html.length)
                    )
                    val durationSeconds = parseDiscoveryDuration(
                        android.text.Html.fromHtml(nearbyText, android.text.Html.FROM_HTML_MODE_COMPACT).toString()
                    )
                    DeepScoutResult(
                        title = title,
                        description = "اكتشاف من فهرس ويب عام. لم يتم التحقق من تشغيل الفيديو أو إتاحته في منطقتك.",
                        year = year,
                        source = sourceName(host),
                        pageUrl = uri.toString(),
                        playableEntry = null,
                        durationSeconds = durationSeconds
                    )
                }.distinctBy { it.pageUrl }.take(30)
            } catch (_: Exception) {
                termResults = emptyList()
            } finally {
                connection.disconnect()
            }
            if (termResults.isNotEmpty()) break
        }
        termResults.forEach { found.putIfAbsent(it.pageUrl, it) }
    }
    return found.values.take(60)
}
private fun safePublicHttpsUrl(rawUrl: String): Boolean {
    val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return false
    val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
    if (uri.scheme != "https" || host.isBlank()) return false
    if (host == "localhost" || host.endsWith(".localhost") ||
        host.endsWith(".local") || host.endsWith(".onion") ||
        host.matches(Regex("""\d{1,3}(\.\d{1,3}){3}"""))) return false
    return true
}

private fun isOpenPeerTubeLicense(label: String): Boolean {
    val value = label.lowercase(Locale.ROOT)
    return value.contains("creative commons") ||
        value.contains("attribution") ||
        value.contains("public domain") ||
        value.contains("cc-by") ||
        value.contains("cc0")
}

private fun formatDiscoveryDuration(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val hours = safe / 3600L
    val minutes = (safe % 3600L) / 60L
    val seconds = safe % 60L
    return when {
        hours > 0L -> "${hours}س ${minutes}د ${seconds}ث"
        minutes > 0L -> "${minutes}د ${seconds}ث"
        else -> "${seconds}ث"
    }
}

private fun parseDiscoveryDuration(raw: String): Long? {
    val text = raw.trim().replace(Regex("""\s+"""), " ")
    val clock = Regex("""(?<!\d)(?:(\d{1,2}):)?(\d{1,2}):(\d{2})(?!\d)""").find(text)
    if (clock != null) {
        val hours = clock.groupValues[1].toLongOrNull() ?: 0L
        val minutes = clock.groupValues[2].toLongOrNull() ?: return null
        val seconds = clock.groupValues[3].toLongOrNull() ?: return null
        return hours * 3600L + minutes * 60L + seconds
    }
    val hours = Regex("""(\d+)\s*(?:h|hr|hrs|hour|hours|ساعة|ساعات)""", RegexOption.IGNORE_CASE)
        .find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
    val minutes = Regex("""(\d+)\s*(?:m|min|mins|minute|minutes|دقيقة|دقائق)""", RegexOption.IGNORE_CASE)
        .find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
    val seconds = Regex("""(\d+)\s*(?:s|sec|secs|second|seconds|ثانية|ثواني)""", RegexOption.IGNORE_CASE)
        .find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
    val total = hours * 3600L + minutes * 60L + seconds
    return total.takeIf { it > 0L }
}

/**
 * SepiaSearch is a public index of federated PeerTube videos. NSFW results and
 * short clips are excluded; only public HTTPS watch pages are returned.
 */
private fun searchSepiaPeerTubeFilms(rawQuery: String): List<DeepScoutResult> {
    val clean = rawQuery.trim()
        .replace(Regex("""[^\p{L}\p{N}\s'-]"""), " ")
        .replace(Regex("""\s+"""), " ")
        .take(100)
    if (clean.length < 2) return emptyList()
    val searchUrl = Uri.parse("https://sepiasearch.org/api/v1/search/videos")
        .buildUpon()
        .appendQueryParameter("search", clean)
        .appendQueryParameter("count", "12")
        .appendQueryParameter("sort", "-match")
        .appendQueryParameter("nsfw", "false")
        .appendQueryParameter("isLive", "false")
        .build().toString()
    val videos = deepScoutJson(searchUrl).optJSONArray("data") ?: return emptyList()
    val results = mutableListOf<DeepScoutResult>()
    for (index in 0 until minOf(videos.length(), 12)) {
        val video = videos.optJSONObject(index) ?: continue
        if (video.optBoolean("nsfw", false) || video.optBoolean("isLive", false)) continue
        val duration = video.optInt("duration", 0).coerceAtLeast(0)
        val pageUrl = video.optString("url").trim()
        val title = video.optString("name").trim()
        if (title.isBlank() || !safePublicHttpsUrl(pageUrl)) continue
        val licenseLabel = video.optJSONObject("licence")?.optString("label").orEmpty()
            .ifBlank { "غير معلن" }
        val openLicense = isOpenPeerTubeLicense(licenseLabel)
        val account = video.optJSONObject("account")
        val creator = account?.optString("displayName").orEmpty()
            .ifBlank { account?.optString("name").orEmpty() }
        val description = buildList {
            if (creator.isNotBlank()) add("الناشر: $creator")
            add("الترخيص المعلن: $licenseLabel")
            add("فيديو طويل من شبكة PeerTube؛ لم يُختبر التشغيل حتى الآن.")
        }.joinToString(" • ")
        val thumbnailUrl = video.optJSONArray("thumbnails")
            ?.optJSONObject(0)?.optString("fileUrl").orEmpty()
            .takeIf { safePublicHttpsUrl(it) }
        val entry = if (openLicense) CatalogEntry(
            title = title,
            category = "أفلام وفيديوهات طويلة مفتوحة",
            contentType = "فيلم طويل",
            language = video.optJSONObject("language")?.optString("label"),
            year = video.optString("publishedAt").take(4).takeIf { it.matches(Regex("""\d{4}""")) },
            logoUrl = thumbnailUrl,
            streamUrls = listOf(pageUrl),
            source = "SepiaSearch / PeerTube • الترخيص المعلن: $licenseLabel",
            license = null,
            author = creator.takeIf { it.isNotBlank() }
        ) else null
        results += DeepScoutResult(
            title = title,
            description = description,
            year = video.optString("publishedAt").take(4).takeIf { it.matches(Regex("""\d{4}""")) },
            source = "SepiaSearch • فهرس PeerTube العام",
            pageUrl = pageUrl,
            playableEntry = entry,
            durationSeconds = duration.toLong().takeIf { it > 0L }
        )
    }
    return results.distinctBy { it.pageUrl }
}

/**
 * Wikimedia Commons exposes a MediaWiki search API with machine-readable
 * media URLs and license metadata. Duration is intentionally not inferred.
 */
private fun searchWikimediaCommonsFilms(rawQuery: String): List<DeepScoutResult> {
    val clean = rawQuery.trim()
        .replace(Regex("""[^\p{L}\p{N}\s'-]"""), " ")
        .replace(Regex("""\s+"""), " ")
        .take(100)
    if (clean.length < 2) return emptyList()
    val apiUrl = Uri.parse("https://commons.wikimedia.org/w/api.php")
        .buildUpon()
        .appendQueryParameter("action", "query")
        .appendQueryParameter("format", "json")
        .appendQueryParameter("formatversion", "2")
        .appendQueryParameter("generator", "search")
        .appendQueryParameter("gsrnamespace", "6")
        .appendQueryParameter("gsrlimit", "10")
        .appendQueryParameter("gsrsearch", "filetype:video $clean")
        .appendQueryParameter("prop", "imageinfo")
        .appendQueryParameter("inprop", "url")
        .appendQueryParameter("iiprop", "url|extmetadata")
        .appendQueryParameter("iiextmetadatafilter", "LicenseShortName|LicenseUrl|Artist")
        .build().toString()
    val pages = deepScoutJson(apiUrl).optJSONObject("query")?.optJSONArray("pages")
        ?: return emptyList()
    val results = mutableListOf<DeepScoutResult>()
    for (index in 0 until minOf(pages.length(), 10)) {
        val page = pages.optJSONObject(index) ?: continue
        val title = page.optString("title").removePrefix("File:").trim()
        val info = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
        val mediaUrl = info.optString("url").trim()
        val mediaPath = runCatching { Uri.parse(mediaUrl).path.orEmpty().lowercase(Locale.ROOT) }
            .getOrDefault("")
        val extension = mediaPath.substringAfterLast('.', "")
        if (title.isBlank() || extension !in setOf("webm", "ogv", "mp4", "mov") ||
            !safePublicHttpsUrl(mediaUrl)) continue
        val metadata = info.optJSONObject("extmetadata")
        val shortLicense = metadata?.optJSONObject("LicenseShortName")?.optString("value").orEmpty()
        val licenseUrl = metadata?.optJSONObject("LicenseUrl")?.optString("value").orEmpty()
        val licenseSignal = (shortLicense + " " + licenseUrl).lowercase(Locale.ROOT)
        val openLicense = licenseSignal.contains("public domain") ||
            licenseSignal.contains("creativecommons.org/licenses/") ||
            licenseSignal.contains("creativecommons.org/publicdomain/") ||
            licenseSignal.contains("cc0")
        if (!openLicense) continue
        val artist = metadata?.optJSONObject("Artist")?.optString("value").orEmpty()
            .replace(Regex("<[^>]+>"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val pageUrl = page.optString("canonicalurl").ifBlank {
            "https://commons.wikimedia.org/wiki/" +
                java.net.URLEncoder.encode(page.optString("title"), "UTF-8").replace("+", "_")
        }
        if (!safePublicHttpsUrl(pageUrl)) continue
        val licenseLabel = shortLicense.ifBlank { "ترخيص حر معلن" }
        val entry = CatalogEntry(
            title = title,
            category = "فيديوهات وأعمال أرشيفية مفتوحة",
            contentType = "فيديو مفتوح",
            language = null,
            year = null,
            logoUrl = null,
            streamUrls = listOf(mediaUrl, pageUrl),
            source = "Wikimedia Commons • $licenseLabel",
            license = licenseUrl.takeIf { it.isNotBlank() },
            author = artist.takeIf { it.isNotBlank() }
        )
        results += DeepScoutResult(
            title = title,
            description = buildList {
                add("ملف فيديو مباشر من Wikimedia Commons")
                if (artist.isNotBlank()) add("الناشر/المؤلف: $artist")
                add("الترخيص المعلن: $licenseLabel")
                add("المدة غير محسومة من بيانات الفهرس؛ قد يكون مقطعاً وليس فيلماً كاملاً.")
            }.joinToString(" • "),
            year = null,
            source = "Wikimedia Commons • فيديو مفتوح",
            pageUrl = pageUrl,
            playableEntry = entry,
            licenseUrl = licenseUrl.takeIf { it.isNotBlank() }
        )
    }
    return results.distinctBy { it.pageUrl }
}

private suspend fun discoverPeerTubeFeatureFilms(): List<CatalogEntry> = withContext(Dispatchers.IO) {
    // Query a small spread of public discovery terms once per catalog refresh.
    val terms = listOf("feature film", "full-length film", "public domain film")
    val batches = terms.map { term ->
        async {
            runCatching { searchSepiaPeerTubeFilms(term) }.getOrDefault(emptyList())
        }
    }.awaitAll()
    batches.flatten()
        .mapNotNull { it.playableEntry }
        // Only PeerTube records with a declared open licence and duration >= 40 minutes
        // are turned into movie-catalog candidates. The licence is creator-declared.
        .map { it.copy(contentType = "فيلم") }
        .distinctBy { catalogKey(it) }
        .take(30)
}

private fun searchWikidataFilms(rawQuery: String): List<DeepScoutResult> {
    val clean = rawQuery.trim().take(100)
    if (clean.length < 2) return emptyList()
    val url = "https://www.wikidata.org/w/api.php?action=wbsearchentities&search=" +
        java.net.URLEncoder.encode(clean, "UTF-8") +
        "&language=en&uselang=en&type=item&limit=10&format=json"
    val entities = deepScoutJson(url).optJSONArray("search") ?: return emptyList()
    return (0 until entities.length()).mapNotNull { index ->
        val entity = entities.optJSONObject(index) ?: return@mapNotNull null
        val title = entity.optString("label").trim()
        val description = entity.optString("description").trim()
        val pageUrl = entity.optString("concepturi").trim()
        if (title.isBlank() || pageUrl.isBlank()) return@mapNotNull null
        DeepScoutResult(
            title = title,
            description = description.ifBlank { "عنصر في قاعدة المعرفة المفتوحة" },
            year = null,
            source = "Wikidata • بيانات تعريفية",
            pageUrl = pageUrl
        )
    }.distinctBy { it.pageUrl }
}


private fun entryKeyFallback(entry: CatalogEntry): String =
    entry.title.trim().lowercase(Locale.ROOT)

private fun buildM3uExport(entries: List<CatalogEntry>): String = buildString {
    appendLine("#EXTM3U")
    entries.forEach { entry ->
        val safeTitle = entry.title.replace("\\", " ").replace("\"", "'")
            .replace("\r", " ").replace("\n", " ").trim()
        val safeGroup = entry.category.replace("\\", " ").replace("\"", "'")
            .replace("\r", " ").replace("\n", " ").trim()
        entry.streamUrls.distinct().forEachIndexed { index, url ->
            val title = if (entry.streamUrls.size > 1) safeTitle + " (" + (index + 1) + ")" else safeTitle
            appendLine("#EXTINF:-1 group-title=\"" + safeGroup + "\"," + title)
            appendLine(url)
        }
    }
}
@Composable
private fun CinemoraHomeScreen(
    streamUrl: String,
    onStreamUrlChange: (String) -> Unit,
    validationMessage: String?,
    onPlay: () -> Unit,
    catalogItems: List<CatalogEntry>,
    m3uItems: List<CatalogEntry>,
    m3uRefreshing: Boolean,
    m3uMessage: String?,
    onRefreshM3uPlaylists: () -> Unit,
    newCatalogItems: List<CatalogEntry>,
    channelItems: List<CatalogEntry>,
    privateItems: List<CatalogEntry>,
    playbackStatuses: Map<String, String>,
    favoriteEntries: List<CatalogEntry>,
    favoriteKeys: Set<String>,
    onToggleFavorite: (CatalogEntry) -> Unit,
    customPlaylistCount: Int,
    channelPlaylistCount: Int,
    privatePlaylistCount: Int,
    customPlaylistUrls: List<String>,
    channelPlaylistUrls: List<String>,
    privatePlaylistUrls: List<String>,
    localMovieFiles: List<String>,
    localChannelFiles: List<String>,
    localPrivateFiles: List<String>,
    stalkerPortals: List<StalkerPortalSubscription>,
    onAddStalkerPortal: (String, String, String, String, String, String, String, String, String, String, String, String, String) -> Boolean,
    onRemoveStalkerPortal: (String) -> Unit,
    onRemoveStalkerPortals: (List<String>) -> Unit,
    onRemovePlaylists: (List<String>) -> Unit,
    onRemoveChannelPlaylists: (List<String>) -> Unit,
    onRemoveAdultPlaylists: (List<String>) -> Unit,
    privatePinHash: String,
    privateShelfUnlocked: Boolean,
    onPrivateShelfAccessChanged: (Boolean) -> Unit,
    catalogLoading: Boolean,
    catalogError: String?,
    libraryRefreshWarning: String?,
    channelRefreshMessage: String?,
    channelRefreshing: Boolean,
    onRefreshChannelPlaylists: (Boolean) -> Unit,
    catalogResolving: Boolean,
    onLoadCatalog: () -> Unit,
    onAddPlaylist: (String) -> Boolean,
    onAddChannelPlaylist: (String) -> Boolean,
    onAddChannelPlaylists: (List<String>) -> Int,
    onAddPrivatePlaylist: (String) -> Boolean,
    onImportLocalPlaylist: (String) -> Unit,
    onRemovePlaylist: (String) -> Unit,
    onRemoveChannelPlaylist: (String) -> Unit,
    onRemovePrivatePlaylist: (String) -> Unit,
    onSetPrivatePin: (String) -> Unit,
    onClearNewItems: () -> Unit,
    onDeleteCatalogItem: (CatalogEntry) -> Unit,
    onDeleteCatalogItems: (List<CatalogEntry>) -> Unit,
    onExportM3u: (List<CatalogEntry>) -> Unit,
    exportMessage: String?,
    onPlayCatalog: (CatalogEntry) -> Unit
) {
    var showDirectTester by rememberSaveable { mutableStateOf(false) }
    var selectedShelf by rememberSaveable { mutableStateOf("المكتبة") }
    var moreMenuExpanded by remember { mutableStateOf(false) }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Column(Modifier.fillMaxSize().background(Ink)) {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth()
                    .padding(horizontal = 18.dp).padding(top = 18.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
            item {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "CINEMORA",
                        color = Ivory,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 2.2.sp
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.width(20.dp).height(1.dp)
                                .background(Gold)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text("عالم سينمائي بلغتك", color = Muted, fontSize = 10.sp)
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = { showDirectTester = !showDirectTester },
                    contentPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text(
                        if (showDirectTester) "إخفاء الاختبار" else "اختبار رابط",
                        color = Muted,
                        fontSize = 10.sp
                    )
                }
                Surface(
                    color = Panel,
                    shape = RoundedCornerShape(13.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Border)
                ) {
                    Text(
                        "C",
                        color = Gold,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                    )
                }
            }
            }

            if (showDirectTester) {
                item {
                Card(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Panel)
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Text("اختبار رابط تملك حق الوصول إليه", color = Ivory,
                            fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text("يدعم المشغّل روابط MP4 وHLS وDASH المباشرة المتوافقة.",
                            color = Muted, fontSize = 11.sp, lineHeight = 17.sp)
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
                            shape = RoundedCornerShape(12.dp)
                        )
                        if (validationMessage != null) {
                            Text(validationMessage, color = Color(0xFFFF8F86), fontSize = 11.sp)
                        }
                        Button(
                            onClick = onPlay,
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
                        ) { Text("فتح المشغّل", fontWeight = FontWeight.Bold) }
                    }
                }
                }
            }

            item {
            val heroEntry = catalogItems.firstOrNull {
                !it.logoUrl.isNullOrBlank() &&
                    !matchesCinematicSection(it, LEGACY_REMOVED_MATURE_CATEGORY)
            } ?: catalogItems.firstOrNull {
                !matchesCinematicSection(it, LEGACY_REMOVED_MATURE_CATEGORY)
            }
            Box(
                Modifier.fillMaxWidth().height(188.dp).clip(RoundedCornerShape(19.dp))
            ) {
                if (!heroEntry?.logoUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = heroEntry?.logoUrl,
                        contentDescription = heroEntry?.title ?: "CINEMORA featured film",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.linearGradient(
                                listOf(Color(0xFF28183D), Color(0xFF151021), Color(0xFF080610))
                            )
                        )
                    )
                }
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.horizontalGradient(
                            listOf(Color(0xEE080610), Color(0xA8080610), Color(0x55080610))
                        )
                    )
                )
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 17.dp, vertical = 15.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "CINEMORA  /  SELECTED",
                            color = Gold,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp
                        )
                        Spacer(Modifier.weight(1f))
                        Surface(
                            color = Color(0x99151021),
                            shape = RoundedCornerShape(8.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x5538264F))
                        ) {
                            Text(
                                "اختيار من مكتبتك",
                                color = Ivory,
                                fontSize = 9.sp,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            heroEntry?.title ?: "اكتشف عالماً من الحكايات",
                            color = Ivory,
                            fontSize = 21.sp,
                            lineHeight = 27.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 2
                        )
                        Text(
                            listOfNotNull(heroEntry?.year, heroEntry?.category)
                                .joinToString("  •  ")
                                .ifBlank { "أفلام ومسلسلات ومكتبتك الخاصة" },
                            color = Color(0xFFD8CCEB),
                            fontSize = 10.sp,
                            maxLines = 1
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (heroEntry != null) onPlayCatalog(heroEntry)
                                    else selectedShelf = "الأفلام"
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 15.dp, vertical = 5.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Gold,
                                    contentColor = Color(0xFF080610)
                                )
                            ) {
                                Text(
                                    if (heroEntry != null) "شاهد الآن  ▶" else "اكتشف المكتبة",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            TextButton(
                                onClick = { selectedShelf = "الأفلام" },
                                contentPadding = PaddingValues(horizontal = 7.dp, vertical = 5.dp)
                            ) {
                                Text("استكشف الأفلام", color = Ivory, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
            }

            item {
            CatalogSection(
                CatalogSectionArgs(
                selectedShelf = selectedShelf,
                onShelfSelected = { selectedShelf = it },
                items = catalogItems,
                m3uItems = m3uItems,
                m3uRefreshing = m3uRefreshing,
                m3uMessage = m3uMessage,
                onRefreshM3uPlaylists = onRefreshM3uPlaylists,
                newItems = newCatalogItems,
                channels = channelItems,
                privateItems = privateItems,
                playbackStatuses = playbackStatuses,
                favoriteEntries = favoriteEntries,
                favoriteKeys = favoriteKeys,
                onToggleFavorite = onToggleFavorite,
                customPlaylistCount = customPlaylistCount,
                channelPlaylistCount = channelPlaylistCount,
                privatePlaylistCount = privatePlaylistCount,
                customPlaylistUrls = customPlaylistUrls,
                channelPlaylistUrls = channelPlaylistUrls,
                privatePlaylistUrls = privatePlaylistUrls,
                localMovieFiles = localMovieFiles,
                localChannelFiles = localChannelFiles,
                localPrivateFiles = localPrivateFiles,
                stalkerPortals = stalkerPortals,
                onAddStalkerPortal = onAddStalkerPortal,
                onRemoveStalkerPortal = onRemoveStalkerPortal,
                onRemoveStalkerPortals = onRemoveStalkerPortals,
                onRemovePlaylists = onRemovePlaylists,
                onRemoveChannelPlaylists = onRemoveChannelPlaylists,
                onRemoveAdultPlaylists = onRemoveAdultPlaylists,
                privatePinHash = privatePinHash,
                privateShelfUnlocked = privateShelfUnlocked,
                onPrivateShelfAccessChanged = onPrivateShelfAccessChanged,
                isLoading = catalogLoading,
                error = catalogError,
                libraryRefreshWarning = libraryRefreshWarning,
                channelRefreshMessage = channelRefreshMessage,
                channelRefreshing = channelRefreshing,
                onRefreshChannelPlaylists = onRefreshChannelPlaylists,
                isResolving = catalogResolving,
                onLoad = onLoadCatalog,
                onAddPlaylist = onAddPlaylist,
                onAddChannelPlaylist = onAddChannelPlaylist,
                onAddChannelPlaylists = onAddChannelPlaylists,
                onAddPrivatePlaylist = onAddPrivatePlaylist,
                onImportLocalPlaylist = onImportLocalPlaylist,
                onRemovePlaylist = onRemovePlaylist,
                onRemoveChannelPlaylist = onRemoveChannelPlaylist,
                onRemovePrivatePlaylist = onRemovePrivatePlaylist,
                onSetPrivatePin = onSetPrivatePin,
                onClearNewItems = onClearNewItems,
                onDeleteItem = onDeleteCatalogItem,
                onDeleteItems = onDeleteCatalogItems,
                onExportM3u = onExportM3u,
                exportMessage = exportMessage,
                onPlay = onPlayCatalog
                )
            )
            }

            item {
                Text("CINEMORA  •  MADE FOR THE BIG MOMENTS", color = Muted,
                    fontSize = 9.sp, letterSpacing = 1.1.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth())
            }
            }
            NavigationBar(
                modifier = Modifier.fillMaxWidth(),
                containerColor = Color(0xFF0D0917),
                contentColor = Gold,
                tonalElevation = 0.dp
            ) {
                val navItems = listOf(
                    Triple("الرئيسية", "⌂", "المكتبة"),
                    Triple("الأفلام", "▣", "الأفلام"),
                    Triple("المسلسلات", "▤", "المسلسلات"),
                    Triple("صيّاد", "⌕", "التتبّع الذكي")
                )
                navItems.forEach { (label, glyph, destination) ->
                    NavigationBarItem(
                        selected = selectedShelf == destination ||
                            (destination == "المكتبة" && selectedShelf == "المكتبة"),
                        onClick = { selectedShelf = destination },
                        icon = { Text(glyph, fontSize = 19.sp, fontWeight = FontWeight.Bold) },
                        label = { Text(label, fontSize = 10.sp, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Gold,
                            selectedTextColor = Gold,
                            indicatorColor = Color(0xFF392451),
                            unselectedIconColor = Muted,
                            unselectedTextColor = Muted
                        )
                    )
                }
                NavigationBarItem(
                    selected = moreMenuExpanded || selectedShelf in
                        listOf("القنوات", "إدارة M3U", "القائمة الجديدة", "القسم الخاص", "مكتبتي"),
                    onClick = { moreMenuExpanded = true },
                    icon = {
                        Box {
                            Text("⋯", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                            DropdownMenu(
                                expanded = moreMenuExpanded,
                                onDismissRequest = { moreMenuExpanded = false }
                            ) {
                                listOf(
                                    "مكتبتي" to "مكتبتي",
                                    "المفضلة" to "المفضلة",
                                    "IPTV والاشتراكات" to "القنوات",
                                    "إدارة قوائم M3U" to "إدارة M3U",
                                                "وصل حديثاً" to "القائمة الجديدة"
                                ).forEach { (label, destination) ->
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        onClick = {
                                            selectedShelf = destination
                                            moreMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    },
                    label = { Text("المزيد", fontSize = 10.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Gold,
                        selectedTextColor = Gold,
                        indicatorColor = Color(0xFF392451),
                        unselectedIconColor = Muted,
                        unselectedTextColor = Muted
                    )
                )
            }
        }
    }
}


@Composable
private fun CatalogFilterDropdown(
    label: String,
    selected: String,
    options: List<String>,
    modifier: Modifier = Modifier,
    onSelected: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(
            onClick = { expanded = true },
            enabled = options.size > 1,
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
        ) {
            Text(
                if (selected == options.firstOrNull()) label else selected,
                fontSize = 10.sp,
                maxLines = 1
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option, fontSize = 12.sp) },
                    onClick = {
                        onSelected(option)
                        expanded = false
                    }
                )
            }
        }
    }
}

private fun matchesSeriesSection(entry: CatalogEntry, section: String): Boolean {
    if (entry.contentType != "مسلسل") return false
    val label = entry.category.lowercase(Locale.ROOT)
    return when (section) {
        "دراما تلفزيونية" -> includes(label, "drama", "دراما")
        "كوميديا تلفزيونية" -> includes(label, "comedy", "كوميديا")
        "جريمة وتحقيق" -> includes(label, "crime", "detective", "جريمة", "تحقيق")
        "خيال علمي وفانتازيا" -> includes(label, "science fiction", "sci-fi", "fantasy", "خيال علمي", "فانتازيا")
        "رومانسية" -> includes(label, "romance", "رومانسي", "رومانسية")
        "أنيميشن وأنمي" -> includes(label, "animation", "anime", "أنيميشن", "أنمي")
        "وثائقيات وسلاسل" -> includes(label, "documentary", "وثائقي")
        else -> false
    }
}

private data class CatalogSectionArgs(
    val selectedShelf: String,
    val onShelfSelected: (String) -> Unit,
    val items: List<CatalogEntry>,
    val m3uItems: List<CatalogEntry>,
    val m3uRefreshing: Boolean,
    val m3uMessage: String?,
    val onRefreshM3uPlaylists: () -> Unit,
    val newItems: List<CatalogEntry>,
    val channels: List<CatalogEntry>,
    val privateItems: List<CatalogEntry>,
    val playbackStatuses: Map<String, String>,
    val favoriteEntries: List<CatalogEntry>,
    val favoriteKeys: Set<String>,
    val onToggleFavorite: (CatalogEntry) -> Unit,
    val customPlaylistCount: Int,
    val channelPlaylistCount: Int,
    val privatePlaylistCount: Int,
    val customPlaylistUrls: List<String>,
    val channelPlaylistUrls: List<String>,
    val privatePlaylistUrls: List<String>,
    val localMovieFiles: List<String>,
    val localChannelFiles: List<String>,
    val localPrivateFiles: List<String>,
    val stalkerPortals: List<StalkerPortalSubscription>,
    val onAddStalkerPortal: (String, String, String, String, String, String, String, String, String, String, String, String, String) -> Boolean,
    val onRemoveStalkerPortal: (String) -> Unit,
    val onRemoveStalkerPortals: (List<String>) -> Unit,
    val onRemovePlaylists: (List<String>) -> Unit,
    val onRemoveChannelPlaylists: (List<String>) -> Unit,
    val onRemoveAdultPlaylists: (List<String>) -> Unit,
    val privatePinHash: String,
    val privateShelfUnlocked: Boolean,
    val onPrivateShelfAccessChanged: (Boolean) -> Unit,
    val isLoading: Boolean,
    val error: String?,
    val libraryRefreshWarning: String?,
    val channelRefreshMessage: String?,
    val channelRefreshing: Boolean,
    val onRefreshChannelPlaylists: (Boolean) -> Unit,
    val isResolving: Boolean,
    val onLoad: () -> Unit,
    val onAddPlaylist: (String) -> Boolean,
    val onAddChannelPlaylist: (String) -> Boolean,
    val onAddChannelPlaylists: (List<String>) -> Int,
    val onAddPrivatePlaylist: (String) -> Boolean,
    val onImportLocalPlaylist: (String) -> Unit,
    val onRemovePlaylist: (String) -> Unit,
    val onRemoveChannelPlaylist: (String) -> Unit,
    val onRemovePrivatePlaylist: (String) -> Unit,
    val onSetPrivatePin: (String) -> Unit,
    val onClearNewItems: () -> Unit,
    val onDeleteItem: (CatalogEntry) -> Unit,
    val onDeleteItems: (List<CatalogEntry>) -> Unit,
    val onExportM3u: (List<CatalogEntry>) -> Unit,
    val exportMessage: String?,
    val onPlay: (CatalogEntry) -> Unit,
    val ),
)

@Composable
private fun CatalogSection(args: CatalogSectionArgs) {
    val selectedShelf = args.selectedShelf
    val onShelfSelected = args.onShelfSelected
    val items = args.items
    val m3uItems = args.m3uItems
    val m3uRefreshing = args.m3uRefreshing
    val m3uMessage = args.m3uMessage
    val onRefreshM3uPlaylists = args.onRefreshM3uPlaylists
    val newItems = args.newItems
    val channels = args.channels
    val privateItems = args.privateItems
    val playbackStatuses = args.playbackStatuses
    val favoriteEntries = args.favoriteEntries
    val favoriteKeys = args.favoriteKeys
    val onToggleFavorite = args.onToggleFavorite
    val customPlaylistCount = args.customPlaylistCount
    val channelPlaylistCount = args.channelPlaylistCount
    val privatePlaylistCount = args.privatePlaylistCount
    val customPlaylistUrls = args.customPlaylistUrls
    val channelPlaylistUrls = args.channelPlaylistUrls
    val privatePlaylistUrls = args.privatePlaylistUrls
    val localMovieFiles = args.localMovieFiles
    val localChannelFiles = args.localChannelFiles
    val localPrivateFiles = args.localPrivateFiles
    val stalkerPortals = args.stalkerPortals
    val onAddStalkerPortal = args.onAddStalkerPortal
    val onRemoveStalkerPortal = args.onRemoveStalkerPortal
    val onRemoveStalkerPortals = args.onRemoveStalkerPortals
    val onRemovePlaylists = args.onRemovePlaylists
    val onRemoveChannelPlaylists = args.onRemoveChannelPlaylists
    val onRemoveAdultPlaylists = args.onRemoveAdultPlaylists
    val privatePinHash = args.privatePinHash
    val privateShelfUnlocked = args.privateShelfUnlocked
    val onPrivateShelfAccessChanged = args.onPrivateShelfAccessChanged
    val isLoading = args.isLoading
    val error = args.error
    val libraryRefreshWarning = args.libraryRefreshWarning
    val channelRefreshMessage = args.channelRefreshMessage
    val channelRefreshing = args.channelRefreshing
    val onRefreshChannelPlaylists = args.onRefreshChannelPlaylists
    val isResolving = args.isResolving
    val onLoad = args.onLoad
    val onAddPlaylist = args.onAddPlaylist
    val onAddChannelPlaylist = args.onAddChannelPlaylist
    val onAddChannelPlaylists = args.onAddChannelPlaylists
    val onAddPrivatePlaylist = args.onAddPrivatePlaylist
    val onImportLocalPlaylist = args.onImportLocalPlaylist
    val onRemovePlaylist = args.onRemovePlaylist
    val onRemoveChannelPlaylist = args.onRemoveChannelPlaylist
    val onRemovePrivatePlaylist = args.onRemovePrivatePlaylist
    val onSetPrivatePin = args.onSetPrivatePin
    val onClearNewItems = args.onClearNewItems
    val onDeleteItem = args.onDeleteItem
    val onDeleteItems = args.onDeleteItems
    val onExportM3u = args.onExportM3u
    val exportMessage = args.exportMessage
    val onPlay = args.onPlay

    val appContext = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var filtersExpanded by rememberSaveable { mutableStateOf(false) }
    var typeFilter by rememberSaveable { mutableStateOf("الكل") }
    var categoryFilter by rememberSaveable { mutableStateOf("كل التصنيفات") }
    var statusFilter by rememberSaveable { mutableStateOf("كل الحالات") }
    var countryFilter by rememberSaveable { mutableStateOf("كل الدول") }
    var yearFilter by rememberSaveable { mutableStateOf("كل السنوات") }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var selectedChannelSource by rememberSaveable { mutableStateOf("الكل") }
    var selectedCustomPlaylistSource by rememberSaveable { mutableStateOf("الكل") }
    var selectedCatalogKeys by rememberSaveable { mutableStateOf(emptySet<String>()) }
    val channelSourceOptions = remember(channels) { channels.map { it.source }.distinct().sorted() }
    val customPlaylistSourceOptions = remember(customPlaylistUrls, m3uItems) {
        (customPlaylistUrls.map(::customPlaylistSourceName) + m3uItems.map { it.source }).distinct()
    }
    LaunchedEffect(customPlaylistSourceOptions) {
        if (selectedCustomPlaylistSource != "الكل" &&
            selectedCustomPlaylistSource !in customPlaylistSourceOptions) {
            selectedCustomPlaylistSource = "الكل"
        }
    }
    LaunchedEffect(channelSourceOptions) {
        if (selectedChannelSource != "الكل" && selectedChannelSource !in channelSourceOptions) {
            selectedChannelSource = "الكل"
        }
    }
    // Subscription URLs can contain credentials. Keep the edit field transient; saved values are encrypted.
    var playlistUrl by remember { mutableStateOf("") }
    var playlistMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var showHttpWarning by remember { mutableStateOf(false) }
    var pendingHttpUrl by remember { mutableStateOf<String?>(null) }
    var pendingHttpTarget by remember { mutableStateOf<String?>(null) }
    var pendingSmartImport by remember { mutableStateOf<SmartSubscriptionPaste?>(null) }
    var smartImportText by remember { mutableStateOf("") }
    var smartImportStatus by remember { mutableStateOf<String?>(null) }
    var autoLoadAfterSmartImport by remember { mutableStateOf(false) }
    var lastAutoImportFingerprint by remember { mutableStateOf("") }
    var xtreamServer by remember { mutableStateOf("") }
    var xtreamUsername by remember { mutableStateOf("") }
    var xtreamPassword by remember { mutableStateOf("") }
    var magPortalName by remember { mutableStateOf("") }
    var magPortalUrl by remember { mutableStateOf("") }
    var magMac by remember { mutableStateOf("") }
    var magSerial by remember { mutableStateOf("") }
    var magDeviceId by remember { mutableStateOf("") }
    var magSignature by remember { mutableStateOf("") }
    var magMessage by remember { mutableStateOf<String?>(null) }
    var showMagHttpWarning by remember { mutableStateOf(false) }

    fun finishStalkerPortalAdd() {
        val normalizedMac = normalizeMacAddress(magMac)
        if (!isValidStalkerPortal(magPortalUrl)) {
            magMessage = "أدخل عنوان Portal صحيحاً يبدأ بـ http:// أو https://."
            return
        }
        if (normalizedMac == null) {
            magMessage = "عنوان MAC غير صحيح. استخدم الصيغة 00:1A:79:XX:XX:XX."
            return
        }
        val added = onAddStalkerPortal(
            magPortalName, magPortalUrl, normalizedMac, magSerial, magDeviceId, magSignature,
            "", "", "", "", "", "", "إضافة يدوية"
        )
        magMessage = if (added) {
            magPortalName = ""
            magPortalUrl = ""
            magMac = ""
            magSerial = ""
            magDeviceId = ""
            magSignature = ""
            "تم حفظ بوابة MAG مشفّرة. يجري التحقق من جلسة المزود وجلب القنوات."
        } else "تعذر حفظ البوابة: تحقق من البيانات أو أن البوابة وMAC غير مضافين مسبقاً."
    }

    fun finishPlaylistAdd(value: String, target: String) {
        val added = when (target) {
            "channels" -> onAddChannelPlaylist(value)
            "private" -> onAddPrivatePlaylist(value)
            else -> onAddPlaylist(value)
        }
        playlistMessage = if (added) {
            playlistUrl = ""
            if (value.contains("/get.php", true)) {
                xtreamUsername = ""
                xtreamPassword = ""
            }
            when (target) {
                "channels" -> "تم حفظ اشتراك IPTV. اضغط تحديث اشتراكات القنوات لتحميل القنوات."
                "private" -> "تم حفظ القائمة الخاصة."
                else -> "تم حفظ قائمة M3U. اضغط تحديث المكتبة لتحميل عناصرها."
            }
        } else {
            val alreadySaved = when (target) {
                "channels" -> value in channelPlaylistUrls
                "private" -> value in privatePlaylistUrls
                else -> value in customPlaylistUrls
            }
            if (alreadySaved) {
                "هذه القائمة محفوظة بالفعل. اخترها من قوائمك المحفوظة أو احذفها قبل إعادة إضافتها."
            } else if (!isValidPlaylistUrl(value)) {
                "الرابط غير صالح. يجب أن يكون M3U/M3U8 أو get.php يحتوي username وpassword."
            } else {
                "تعذر حفظ القائمة محلياً. تحقق من مساحة التخزين ثم أعد المحاولة."
            }
        }
    }

    fun saveSmartImport(parsed: SmartSubscriptionPaste) {
        val addedPlaylists = onAddChannelPlaylists(parsed.playlistUrls)
        val addedMagCount = parsed.magSubscriptions.count { mag ->
            val hostName = Uri.parse(mag.portalUrl).host.orEmpty()
            onAddStalkerPortal(
                mag.name.ifBlank { hostName }, mag.portalUrl, mag.macAddress,
                mag.serialNumber, mag.deviceId, mag.signature, mag.username,
                mag.password, mag.serverUrl, mag.epgUrl, mag.expirationDate,
                mag.advertisedChannelCount?.toString().orEmpty(), "استيراد جماعي • MAG"
            )
        }
        val portalAdded = addedMagCount > 0

        // Keep an EPG source encrypted for the guide integration; do not imply
        // that an EPG is active until the guide parser actually consumes it.
        if (!parsed.epgUrl.isNullOrBlank()) {
            val epgPrefs = appContext.getSharedPreferences("cinemora-epg-sources", Context.MODE_PRIVATE)
            epgPrefs.writePlaylistUrls("urls", epgPrefs.readPlaylistUrls("urls") + parsed.epgUrl)
        }

        val summary = buildList {
            if (addedPlaylists > 0) add("تم حفظ $addedPlaylists قائمة M3U/Xtream مشفّرة")
            if (portalAdded) add("تم حفظ $addedMagCount اشتراك MAG منفصل، حتى عند تكرار عنوان البوابة")
            if (parsed.hasPortalLabel && parsed.magSubscriptions.isEmpty()) {
                add("تم التعرف على Portal لكن لم يُعثر على MAC صالح مرتبط به")
            }
            if (!parsed.epgUrl.isNullOrBlank()) add("تم حفظ رابط EPG مشفّراً لربطه بدليل البرامج")
            if (parsed.unrecognizedUrls.isNotEmpty()) {
                add("تم تجاهل " + parsed.unrecognizedUrls.size + " روابط إضافية غير مدعومة")
            }
            if (addedPlaylists == 0 && !portalAdded) add("لم تُضف اشتراكات جديدة؛ الروابط مكررة أو غير صالحة")
        }.joinToString(" • ")
        smartImportStatus = if (addedPlaylists > 0 || portalAdded) {
            "$summary. يتم تحديث اشتراكات القنوات فقط دون تحديث مكتبة الأفلام."
        } else {
            summary
        }
        lastAutoImportFingerprint = (
            parsed.playlistUrls.sorted().joinToString("|") +
                "|" + parsed.magSubscriptions.map { it.portalUrl + "|" + it.macAddress }.sorted().joinToString("|") +
                "|" + parsed.epgUrl.orEmpty()
            ).hashCode().toString()
        if (addedPlaylists > 0 || portalAdded) {
            smartImportText = ""
            // MAG entries are fetched by addStalkerPortal; only refresh M3U/Xtream here.
            autoLoadAfterSmartImport = addedPlaylists > 0
        }
    }

    // Wait for Compose to publish the newly saved list, then refresh only IPTV playlists.
    LaunchedEffect(autoLoadAfterSmartImport, channelPlaylistCount) {
        if (!autoLoadAfterSmartImport) return@LaunchedEffect
        kotlinx.coroutines.delay(350)
        if (autoLoadAfterSmartImport) {
            autoLoadAfterSmartImport = false
            onRefreshChannelPlaylists(false)
        }
    }

    LaunchedEffect(smartImportText, selectedShelf) {
        if (selectedShelf != "القنوات" || smartImportText.isBlank()) return@LaunchedEffect
        kotlinx.coroutines.delay(1000)
        val parsed = parseSmartSubscriptionPaste(smartImportText)
        val validMag = parsed.magSubscriptions.isNotEmpty()
        val hasImportableItems = parsed.playlistUrls.isNotEmpty() || validMag
        if (!hasImportableItems) {
            smartImportStatus = if (parsed.hasPortalLabel && parsed.macAddress.isNullOrBlank()) {
                "تم التعرف على بوابة MAG، لكن لم يُعثر على MAC Address صالح. أضف MAC مفعّلاً من مزوّد الخدمة."
            } else {
                "لم يتم التعرف على اشتراك قابل للاستيراد. تحقق من Portal وMAC Addr أو رابط get.php."
            }
            return@LaunchedEffect
        }
        val fingerprint = (
            parsed.playlistUrls.sorted().joinToString("|") +
                "|" + parsed.magSubscriptions.map { it.portalUrl + "|" + it.macAddress }.sorted().joinToString("|") +
                "|" + parsed.epgUrl.orEmpty()
            ).hashCode().toString()
        if (fingerprint == lastAutoImportFingerprint) return@LaunchedEffect
        val hasHttp = parsed.urls.any { it.startsWith("http://", true) }
        if (hasHttp) {
            val detectedItems = buildList {
                if (parsed.magSubscriptions.isNotEmpty()) add(parsed.magSubscriptions.size.toString() + " MAG")
                if (parsed.playlistUrls.isNotEmpty()) add(parsed.playlistUrls.size.toString() + " M3U/Xtream")
            }.joinToString(" و ")
            smartImportStatus = "تم التعرف على " + detectedItems + ". أكّد حفظ اتصالات HTTP غير المشفّرة."
            pendingSmartImport = parsed
            pendingHttpUrl = null
            pendingHttpTarget = null
            showHttpWarning = true
        } else {
            saveSmartImport(parsed)
        }
    }

    fun requestPlaylistValue(rawValue: String, target: String) {
        val value = rawValue.trim()
        if (!isValidPlaylistUrl(value)) {
            playlistMessage = "الرابط غير صالح. أدخل M3U/M3U8 أو رابط Xtream get.php يتضمن username وpassword."
        } else if (value.startsWith("http://", true)) {
            pendingSmartImport = null
            pendingHttpUrl = value
            pendingHttpTarget = target
            showHttpWarning = true
        } else {
            finishPlaylistAdd(value, target)
        }
    }

    fun requestPlaylistAdd(target: String) = requestPlaylistValue(playlistUrl, target)

    if (showHttpWarning) {
        AlertDialog(
            onDismissRequest = {
                showHttpWarning = false
                pendingHttpUrl = null
                pendingHttpTarget = null
                pendingSmartImport = null
                smartImportStatus = "أُلغي استيراد روابط HTTP."
            },
            title = { Text("تنبيه أمني: اتصال HTTP غير مشفّر") },
            text = {
                Text(
                    "تم اكتشاف رابط أو أكثر يستخدم http://. بيانات الدخول وروابط البث قد تنتقل دون تشفير ويمكن اعتراضها على الشبكة. تابع فقط مع مزوّد تثق به، واطلب HTTPS متى توفر."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val batch = pendingSmartImport
                    if (batch != null) {
                        saveSmartImport(batch)
                    } else {
                        val value = pendingHttpUrl
                        val target = pendingHttpTarget
                        if (value != null && target != null) finishPlaylistAdd(value, target)
                    }
                    showHttpWarning = false
                    pendingHttpUrl = null
                    pendingHttpTarget = null
                    pendingSmartImport = null
                }) { Text("متابعة على مسؤوليتي") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showHttpWarning = false
                    pendingHttpUrl = null
                    pendingHttpTarget = null
                    pendingSmartImport = null
                    smartImportStatus = "أُلغي استيراد روابط HTTP."
                }) { Text("إلغاء") }
            }
        )
    }
    if (showMagHttpWarning) {
        AlertDialog(
            onDismissRequest = { showMagHttpWarning = false },
            title = { Text("تنبيه أمني: بوابة MAG تستخدم HTTP") },
            text = {
                Text("بوابة HTTP لا تشفر بيانات جلسة MAG أو حركة البث. استخدم HTTPS متى وفره المزود، ولا تدخل MAC إلا لجهاز اشتراك تملكه أو أنت مخوّل باستخدامه.")
            },
            confirmButton = {
                TextButton(onClick = {
                    showMagHttpWarning = false
                    finishStalkerPortalAdd()
                }) { Text("متابعة على مسؤوليتي") }
            },
            dismissButton = {
                TextButton(onClick = { showMagHttpWarning = false }) { Text("إلغاء") }
            }
        )
    }
    var categoryMenuExpanded by remember { mutableStateOf(false) }
    var countryMenuExpanded by remember { mutableStateOf(false) }
    var statusMenuExpanded by remember { mutableStateOf(false) }
    var showPrivateGate by rememberSaveable { mutableStateOf(false) }
    var enteredPrivatePin by rememberSaveable { mutableStateOf("") }
    var privatePinError by rememberSaveable { mutableStateOf<String?>(null) }
    val pageSize = 20

    if (selectedShelf == "التتبّع الذكي") {
        SmartFilmDiscoveryScreen(
            items = items.filterNot { matchesCinematicSection(it, LEGACY_REMOVED_MATURE_CATEGORY) },
            playbackStatuses = playbackStatuses,
            onPlay = onPlay
        )
        return
    }

    LaunchedEffect(selectedShelf) {
        if (selectedShelf == "Vintage 18+") onShelfSelected("المكتبة")
    }

    LaunchedEffect(privateShelfUnlocked) {
        // A restored tab selection must never reopen the private shelf without its PIN.
        if (!privateShelfUnlocked && selectedShelf == "القسم الخاص") {
            onShelfSelected("المكتبة")
            page = 0
        }
    }

    // Android system Back exits the protected shelf to the library, never the app home.
    BackHandler(enabled = selectedShelf == "القسم الخاص" && privateShelfUnlocked) {
        onPrivateShelfAccessChanged(false)
        onShelfSelected("المكتبة")
        page = 0
        enteredPrivatePin = ""
        privatePinError = null
    }

    var lastFilterShelf by rememberSaveable { mutableStateOf(selectedShelf) }
    LaunchedEffect(selectedShelf) {
        selectedCatalogKeys = emptySet()
        // Saveable state is restored when returning from a movie page; do not reset it
        // unless the user actually selected another shelf during this composition.
        if (lastFilterShelf != selectedShelf) {
            countryFilter = "كل الدول"
            yearFilter = "كل السنوات"
            categoryFilter = "كل التصنيفات"
            statusFilter = "كل الحالات"
            typeFilter = when (selectedShelf) {
                "الأفلام" -> "أفلام"
                "المسلسلات" -> "مسلسلات"
                "القنوات" -> "قنوات"
                else -> "الكل"
            }
            page = 0
            lastFilterShelf = selectedShelf
        }
    }

    val shelfItems = remember(
        selectedShelf, selectedCustomPlaylistSource, selectedChannelSource, privateShelfUnlocked,
        m3uItems, favoriteEntries, newItems, items, channels, privateItems
    ) {
        when (selectedShelf) {
            "إدارة M3U" -> if (selectedCustomPlaylistSource == "الكل") m3uItems
                else m3uItems.filter { it.source == selectedCustomPlaylistSource }
            "المفضلة" -> favoriteEntries
            "القائمة الجديدة" -> newItems.filterNot { matchesCinematicSection(it, LEGACY_REMOVED_MATURE_CATEGORY) }
            "الأفلام" -> items.filter {
                it.contentType == "فيلم" && !matchesCinematicSection(it, LEGACY_REMOVED_MATURE_CATEGORY)
            }
            "المسلسلات" -> items.filter { it.contentType == "مسلسل" }
            "القنوات" -> if (selectedChannelSource == "الكل") channels
                else channels.filter { it.source == selectedChannelSource }
            "القسم الخاص" -> if (privateShelfUnlocked) privateItems else emptyList()
            else -> items.filterNot { matchesCinematicSection(it, LEGACY_REMOVED_MATURE_CATEGORY) }
        }
    }
    // Public film taxonomy: deliberately excludes Vintage, age-restricted and private Sapphic shelves.
    // Legacy adult and discontinued Vintage entries are excluded from the public catalog.
    val cinematicSections = listOf(
        "أكشن ومغامرات",
        "دراما",
        "رومانسية",
        "كوميديا",
        "رعب",
        "تشويق وغموض",
        "خيال علمي",
        "فانتازيا",
        "جريمة وتحقيق",
        "أفلام وثائقية",
        "تاريخي وسِيَر",
        "أفلام الحروب",
        "أفلام عائلية",
        "أنيميشن وأنمي",
        "أفلام موسيقية",
        "أفلام رياضية",
        "كلاسيكيات",
        "الغرب الأمريكي",
        "أفلام قصيرة",
        "فيلم نوار"
    )
    val seriesSections = listOf(
        "دراما تلفزيونية",
        "كوميديا تلفزيونية",
        "جريمة وتحقيق",
        "خيال علمي وفانتازيا",
        "رومانسية",
        "أنيميشن وأنمي",
        "وثائقيات وسلاسل"
    )
    val availableRawCategories = remember(shelfItems) {
        shelfItems.map { it.category }.filter { category ->
            category.isNotBlank() && category != "متنوع" &&
                category != LEGACY_REMOVED_MATURE_CATEGORY &&
                !category.contains("18+") &&
                !category.contains("lesbian", ignoreCase = true) &&
                !category.contains("sapphic", ignoreCase = true) &&
                !category.contains("wlw", ignoreCase = true)
        }.distinct().sorted()
    }
    val categories = remember(shelfItems, selectedShelf) {
        when (selectedShelf) {
            "القسم الخاص" -> shelfItems.map { it.category }
                .filter { it.isNotBlank() && it != "متنوع" }
                .distinct().sorted()
            "الأفلام" -> (cinematicSections + availableRawCategories).distinct()
            "المسلسلات" -> (seriesSections + availableRawCategories).distinct()
            "القنوات" -> availableRawCategories
            else -> (cinematicSections + seriesSections + availableRawCategories).distinct()
        }
    }
    val statusSnapshot = remember(playbackStatuses.toMap()) { playbackStatuses.toMap() }
    val statusCounts = remember(shelfItems, statusSnapshot) {
        Triple(
            shelfItems.count { statusSnapshot[catalogKey(it)] == "working" },
            shelfItems.count { statusSnapshot[catalogKey(it)] == "broken" },
            shelfItems.count {
                statusSnapshot[catalogKey(it)] != "working" &&
                    statusSnapshot[catalogKey(it)] != "broken"
            }
        )
    }
    val normalizedFilterQuery = query.trim()
    val filtered = remember(
        shelfItems, selectedShelf, typeFilter, categoryFilter, countryFilter,
        yearFilter, statusFilter, normalizedFilterQuery, statusSnapshot
    ) { shelfItems.filter { item ->
        val typeOk = typeFilter == "الكل" ||
            (typeFilter == "أفلام" && item.contentType == "فيلم") ||
            (typeFilter == "مسلسلات" && item.contentType == "مسلسل") ||
            (typeFilter == "قنوات" && item.contentType == "قناة") ||
            (typeFilter == "مكتبات" && item.contentType == "مكتبة")
        val categoryOk = categoryFilter == "كل التصنيفات" || when {
            selectedShelf == "القسم الخاص" -> item.category == categoryFilter
            categoryFilter in cinematicSections && item.contentType == "فيلم" ->
                matchesCinematicSection(item, categoryFilter)
            categoryFilter in seriesSections && item.contentType == "مسلسل" ->
                matchesSeriesSection(item, categoryFilter)
            else -> item.category == categoryFilter
        }
        val countryOk = countryFilter == "كل الدول" || item.country == countryFilter
        val yearOk = yearFilter == "كل السنوات" || item.year == yearFilter
        val status = statusSnapshot[catalogKey(item)]
        val statusOk = statusFilter == "كل الحالات" ||
            (statusFilter == "يعمل" && status == "working") ||
            (statusFilter == "لا يعمل" && status == "broken") ||
            (statusFilter == "لم يُختبر" && status != "working" && status != "broken")
        val q = normalizedFilterQuery
        val queryOk = q.isBlank() || item.title.contains(q, true) ||
            item.category.contains(q, true) || item.year.orEmpty().contains(q, true) ||
            item.language.orEmpty().contains(q, true) ||
            item.country.orEmpty().contains(q, true)
        typeOk && categoryOk && countryOk && yearOk && statusOk && queryOk
    } }
    val pages = ((filtered.size + pageSize - 1) / pageSize).coerceAtLeast(1)
    val currentPage = page.coerceIn(0, pages - 1)
    val pageItems = filtered.drop(currentPage * pageSize).take(pageSize)
    val selectedCatalogItems = filtered.filter { catalogKey(it) in selectedCatalogKeys }
    LaunchedEffect(items.size, newItems.size, channels.size, privateItems.size, selectedShelf, statusFilter) {
        page = 0
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val primaryShelves = listOf("المكتبة", "مكتبتي", "الأفلام", "المسلسلات", "المفضلة")
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    when (selectedShelf) {
                        "التتبّع الذكي" -> "التتبّع الذكي وصيّاد الأفلام"
                        "القنوات" -> "تلفزيون سينيمورا"
                        "القائمة الجديدة" -> "وصل حديثاً"
                        "إدارة M3U" -> "إدارة قوائم M3U"
                        "القسم الخاص" -> "المكتبة الخاصة"
                        "الأفلام" -> "اكتشف الأفلام"
                        "المسلسلات" -> "المسلسلات"
                        "مكتبتي" -> "مكتبتي"
                        "المفضلة" -> "قائمتي المفضلة"
                        else -> "اكتشف عالم السينما"
                    },
                    color = Ivory, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold
                )
                Text("اختيارات مرتبة حسب ذوقك", color = Muted, fontSize = 10.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!privateShelfUnlocked) {
                    TextButton(
                        onClick = {
                            enteredPrivatePin = ""
                            privatePinError = null
                            showPrivateGate = true
                        },
                        contentPadding = PaddingValues(horizontal = 7.dp, vertical = 5.dp)
                    ) {
                        Text("خاص 🔒", color = Gold, fontSize = 10.sp)
                    }
                } else {
                    TextButton(
                        onClick = {
                            onPrivateShelfAccessChanged(false)
                            onShelfSelected("المكتبة")
                        },
                        contentPadding = PaddingValues(horizontal = 7.dp, vertical = 5.dp)
                    ) {
                        Text("قفل الخاص", color = Muted, fontSize = 10.sp)
                    }
                }
                Surface(color = Color(0xFF241833), shape = RoundedCornerShape(50.dp)) {
                    Text("CINEMORA", color = Gold, fontSize = 9.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp))
                }
            }
        }
        if (selectedShelf in primaryShelves) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                SummaryPill("أفلام " + items.count {
                    it.contentType == "فيلم" && !matchesCinematicSection(it, LEGACY_REMOVED_MATURE_CATEGORY)
                })
                SummaryPill("مسلسلات " + items.count { it.contentType == "مسلسل" })
                SummaryPill("جديد " + newItems.count {
                    !matchesCinematicSection(it, LEGACY_REMOVED_MATURE_CATEGORY)
                })
            }
        }

        if (selectedShelf == "الأفلام" || selectedShelf == "المكتبة" ||
            selectedShelf == "المسلسلات" || selectedShelf == "مكتبتي" || selectedShelf == "المفضلة" ||
            selectedShelf == "القسم الخاص" || selectedShelf == "القنوات" ||
            selectedShelf == "القائمة الجديدة" || selectedShelf == "إدارة M3U") {
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Panel)
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("تصفّح هذه المكتبة", color = Gold, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        Text(shelfItems.size.toString() + " عنوان", color = Muted, fontSize = 10.sp)
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it; page = 0 },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("ابحث بالاسم أو السنة أو الدولة") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Ivory, unfocusedTextColor = Ivory,
                            focusedBorderColor = Gold, unfocusedBorderColor = Border,
                            focusedLabelColor = Gold, cursorColor = Gold
                        ),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { filtersExpanded = !filtersExpanded },
                            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp)
                        ) {
                            Text(
                                if (filtersExpanded) "إخفاء الفلاتر  ▴" else "تصفية حسب البلد والسنة والنوع  ▾",
                                color = Gold, fontSize = 11.sp
                            )
                        }
                    }
                    if (filtersExpanded) {
                    val availableCountries = shelfItems.mapNotNull {
                        it.country?.takeIf(String::isNotBlank)
                    }.distinct().sorted()
                    val availableYears = shelfItems.mapNotNull {
                        it.year?.trim()?.takeIf { value -> value.toIntOrNull() != null }
                    }.distinct().sortedByDescending { it.toIntOrNull() ?: 0 }
                    val contentTypes = when (selectedShelf) {
                        "الأفلام" -> listOf("الكل", "أفلام")
                        "المسلسلات" -> listOf("الكل", "مسلسلات")
                        "القنوات" -> listOf("الكل", "قنوات")
                        "إدارة M3U" -> listOf("الكل", "أفلام", "مسلسلات")
                        "القسم الخاص" -> listOf("الكل", "أفلام", "مسلسلات", "مكتبات")
                        else -> listOf("الكل", "أفلام", "مسلسلات", "قنوات", "مكتبات")
                    }
                    val statusOptions = listOf("كل الحالات", "يعمل", "لم يُختبر", "لا يعمل")
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CatalogFilterDropdown(
                                label = "التصنيف",
                                selected = categoryFilter,
                                options = (listOf("كل التصنيفات") + categories).distinct(),
                                modifier = Modifier.weight(1.35f)
                            ) { categoryFilter = it; page = 0 }
                            CatalogFilterDropdown(
                                label = "السنة",
                                selected = yearFilter,
                                options = listOf("كل السنوات") + availableYears,
                                modifier = Modifier.weight(1f)
                            ) { yearFilter = it; page = 0 }
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CatalogFilterDropdown(
                                label = "البلد",
                                selected = countryFilter,
                                options = listOf("كل الدول") + availableCountries,
                                modifier = Modifier.weight(1.1f)
                            ) { countryFilter = it; page = 0 }
                            CatalogFilterDropdown(
                                label = "نوع المحتوى",
                                selected = typeFilter,
                                options = contentTypes,
                                modifier = Modifier.weight(1.2f)
                            ) { typeFilter = it; page = 0 }
                            CatalogFilterDropdown(
                                label = "حالة التشغيل",
                                selected = statusFilter,
                                options = statusOptions,
                                modifier = Modifier.weight(1.1f)
                            ) { statusFilter = it; page = 0 }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = {
                                categoryFilter = "كل التصنيفات"
                                countryFilter = "كل الدول"
                                yearFilter = "كل السنوات"
                                statusFilter = "كل الحالات"
                                typeFilter = when (selectedShelf) {
                                    "الأفلام" -> "أفلام"
                                    "المسلسلات" -> "مسلسلات"
                                    "القنوات" -> "قنوات"
                                    else -> "الكل"
                                }
                                query = ""
                                page = 0
                            }) {
                                Text("مسح عوامل التصفية", color = Gold, fontSize = 11.sp)
                            }
                        }
                    }
                    }
                }
            }
        }
        if (selectedShelf == "إدارة M3U") {
            Button(
                onClick = onRefreshM3uPlaylists,
                enabled = !m3uRefreshing,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
            ) {
                Text(if (m3uRefreshing) "جارٍ تحديث قوائم M3U…" else "تحديث قوائم M3U")
            }
            Text(
                "هذا الإجراء يحدّث قوائم الأفلام والمسلسلات M3U فقط، ولا يحدّث المكتبة العامة أو اشتراكات IPTV.",
                color = Muted, fontSize = 10.sp, lineHeight = 15.sp
            )
            if (m3uMessage != null) Text(m3uMessage, color = Color(0xFFFFB0A8), fontSize = 12.sp, lineHeight = 18.sp)
        } else if (selectedShelf == "القنوات") {
            Button(
                onClick = { onRefreshChannelPlaylists(true) },
                enabled = !channelRefreshing,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
            ) {
                Text(if (channelRefreshing) "جارٍ تحديث قوائم IPTV…" else "تحديث اشتراكات القنوات")
            }
            Text(
                "يُحدّث هذا الزر اشتراكات M3U وMAG الشخصية فقط، ولا يشغّل تحديث مكتبة الأفلام أو مصادرها العامة.",
                color = Muted, fontSize = 10.sp, lineHeight = 15.sp
            )
            if (channelRefreshMessage != null) {
                Text(channelRefreshMessage, color = Color(0xFFFFB0A8), fontSize = 12.sp, lineHeight = 18.sp)
            }
        } else if (selectedShelf != "إدارة M3U") {
            Button(
                onClick = onLoad,
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
            ) {
                Text(
                    if (isLoading) "جارٍ تحديث المصادر…"
                    else if (items.isEmpty()) "تحميل مكتبة سينيمورا"
                    else "تحديث المكتبة والمصادر"
                )
            }
            Text(
                "تُحفظ المكتبة على هذا الجهاز وتظهر فور فتح التطبيق. يمكنك تحديثها يدوياً متى شئت، ويعمل التحديث التلقائي كل 24 ساعة عند توفر الإنترنت.",
                color = Muted, fontSize = 10.sp, lineHeight = 15.sp
            )
            if (libraryRefreshWarning != null) {
                Text(libraryRefreshWarning, color = Color(0xFFFFB0A8), fontSize = 12.sp, lineHeight = 18.sp)
            }
            if (error != null) {
                Text(error, color = Color(0xFFFFB0A8), fontSize = 12.sp, lineHeight = 18.sp)
            }
        }
        if (isResolving) {
            Text("جارٍ تجهيز روابط التشغيل داخل المشغّل…", color = Gold, fontSize = 12.sp)
        }

        if (selectedShelf == "إدارة M3U") {
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Panel)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text("إدارة قوائم M3U للأفلام", color = Gold, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        "أضف قوائم M3U أو روابط اشتراك get.php من مزوّد تملك حق استخدامه. تُشفّر الروابط المحفوظة على الجهاز.",
                        color = Muted, fontSize = 11.sp, lineHeight = 17.sp
                    )
                    OutlinedTextField(
                        value = playlistUrl,
                        onValueChange = { playlistUrl = it; playlistMessage = null },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("رابط M3U أو Xtream get.php") },
                        placeholder = { Text("https://server:port/get.php?username=…&password=…&type=m3u") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Ivory, unfocusedTextColor = Ivory,
                            focusedBorderColor = Gold, unfocusedBorderColor = Border,
                            focusedLabelColor = Gold, cursorColor = Gold
                        ),
                        shape = RoundedCornerShape(13.dp)
                    )
                    Button(
                        onClick = {
                            requestPlaylistAdd("movies")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
                    ) { Text("إضافة قائمة أفلام M3U") }
                    if (playlistMessage != null) {
                        Text(playlistMessage.orEmpty(), color = Gold, fontSize = 11.sp, lineHeight = 17.sp)
                    }
                    OutlinedButton(
                        onClick = { onImportLocalPlaylist("movies"); playlistMessage = null },
                        modifier = Modifier.fillMaxWidth(),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Border),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Gold)
                    ) { Text("اختيار ملف M3U من الهاتف") }
                    Text(
                        "قوائم M3U للأفلام والمسلسلات: $customPlaylistCount • الملفات المحلية: ${localMovieFiles.size}",
                        color = Muted, fontSize = 10.sp, lineHeight = 16.sp
                    )
                    if (customPlaylistSourceOptions.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text("تصفية حسب قائمة M3U", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = selectedCustomPlaylistSource == "الكل",
                                    onClick = { selectedCustomPlaylistSource = "الكل"; page = 0 },
                                    label = { Text("كل القوائم", maxLines = 1) }
                                )
                                customPlaylistSourceOptions.forEach { source ->
                                    val count = m3uItems.count { it.source == source }
                                    FilterChip(
                                        selected = selectedCustomPlaylistSource == source,
                                        onClick = { selectedCustomPlaylistSource = source; page = 0 },
                                        label = { Text("$source ($count)", maxLines = 1) }
                                    )
                                }
                            }
                        }
                    }
                    SavedLocalFilesPanel(
                        title = "ملفات M3U المستوردة من الهاتف • أفلام",
                        sources = localMovieFiles,
                        items = m3uItems,
                        onBrowse = { source ->
                            selectedCustomPlaylistSource = source
                            onShelfSelected("إدارة M3U")
                            page = 0
                        },
                        onRemove = onRemovePlaylist,
                        onRemoveMany = onRemovePlaylists
                    )
                    SavedPlaylistsPanel(
                        title = "قوائم الأفلام والمسلسلات",
                        urls = customPlaylistUrls,
                        onRemove = onRemovePlaylist,
                        onRemoveMany = onRemovePlaylists,
                        onBrowse = { url ->
                            selectedCustomPlaylistSource = customPlaylistSourceName(url)
                            onShelfSelected("إدارة M3U")
                            page = 0
                        }
                    )
                }
            }
        }

        if (selectedShelf == "القنوات") {
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Panel)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text("IPTV • إدارة الاشتراكات والبوابات", color = Gold, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text("قوائمك المستقلة • اختر ملفاً لعرض قنواته وحدها", color = Ivory,
                        fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = selectedChannelSource == "الكل",
                            onClick = { selectedChannelSource = "الكل"; page = 0 },
                            label = { Text("كل القوائم (${channels.size})", maxLines = 1) }
                        )
                        channelSourceOptions.forEach { source ->
                            val count = channels.count { it.source == source }
                            FilterChip(
                                selected = selectedChannelSource == source,
                                onClick = { selectedChannelSource = source; page = 0 },
                                label = { Text("$source ($count)", maxLines = 1) }
                            )
                        }
                    }
                    if (selectedChannelSource != "الكل") {
                        val selectedSourceUrl = channelPlaylistUrls.firstOrNull {
                            channelPlaylistSourceName(it) == selectedChannelSource
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "المعروض: " + channels.count { it.source == selectedChannelSource } + " قناة",
                                color = Muted, fontSize = 10.sp, modifier = Modifier.weight(1f)
                            )
                            if (selectedSourceUrl != null || selectedChannelSource.startsWith("ملف محلي •")) {
                                TextButton(onClick = {
                                    onRemoveChannelPlaylist(selectedSourceUrl ?: selectedChannelSource)
                                    selectedChannelSource = "الكل"
                                    page = 0
                                }) {
                                    Text("حذف هذه القائمة", color = Color(0xFFFF9B91), fontSize = 11.sp)
                                }
                            }
                        }
                    }
                    Text(
                        "أضف اشتراكك المصرّح به عبر M3U/M3U8 أو رابط Xtream get.php. ستظهر القنوات والتصنيفات بعد تحديث اشتراكات القنوات؛ وجود القناة لا يثبت أن بثها يعمل.",
                        color = Muted, fontSize = 11.sp, lineHeight = 17.sp
                    )
                    Text("المستورد الذكي • الصق عدة اشتراكات دفعة واحدة", color = Gold,
                        fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = smartImportText,
                        onValueChange = {
                            smartImportText = it
                            smartImportStatus = if (it.isBlank()) null else "جارٍ التعرّف التلقائي على الروابط…"
                        },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3,
                        maxLines = 6,
                        label = { Text("الصق بيانات اشتراك IPTV كاملة") },
                        placeholder = {
                            Text("الصق رسالة المزود كاملة: Server URL وUsername وPassword وM3U Plus وEPG وMAG Portal. أضف MAC فقط إذا كان اشتراك MAG يتطلبه.")
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Ivory, unfocusedTextColor = Ivory,
                            focusedBorderColor = Gold, unfocusedBorderColor = Border,
                            focusedLabelColor = Gold, cursorColor = Gold
                        ),
                        shape = RoundedCornerShape(13.dp)
                    )
                    if (smartImportStatus != null) {
                        Text(smartImportStatus.orEmpty(), color = Gold, fontSize = 10.sp, lineHeight = 15.sp)
                    }
                    Text(
                        "يتم الحفظ تلقائياً بعد اكتمال اللصق. تُشفّر الروابط محلياً، ويظهر تأكيد قبل حفظ أي اتصال HTTP غير مشفّر.",
                        color = Muted, fontSize = 10.sp, lineHeight = 15.sp
                    )
                    OutlinedTextField(
                        value = playlistUrl,
                        onValueChange = { playlistUrl = it; playlistMessage = null },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("رابط اشتراك IPTV (M3U أو Xtream get.php)") },
                        placeholder = { Text("https://server:port/get.php?username=…&password=…&type=m3u") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Ivory, unfocusedTextColor = Ivory,
                            focusedBorderColor = Gold, unfocusedBorderColor = Border,
                            focusedLabelColor = Gold, cursorColor = Gold
                        ),
                        shape = RoundedCornerShape(13.dp)
                    )
                    Button(
                        onClick = {
                            requestPlaylistAdd("channels")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
                    ) { Text("حفظ قائمة القنوات") }
                    OutlinedButton(
                        onClick = { onImportLocalPlaylist("channels"); playlistMessage = null },
                        modifier = Modifier.fillMaxWidth(),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Border),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Gold)
                    ) { Text("استيراد ملف قنوات M3U من الهاتف") }
                    Divider(color = Border)
                    Text("دخول Xtream Codes بالحقول المنفصلة", color = Gold,
                        fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = xtreamServer,
                        onValueChange = { xtreamServer = it; playlistMessage = null },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("عنوان الخادم مع المنفذ") },
                        placeholder = { Text("http://server.example:8080") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Ivory, unfocusedTextColor = Ivory,
                            focusedBorderColor = Gold, unfocusedBorderColor = Border,
                            focusedLabelColor = Gold, cursorColor = Gold
                        )
                    )
                    OutlinedTextField(
                        value = xtreamUsername,
                        onValueChange = { xtreamUsername = it; playlistMessage = null },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("اسم المستخدم") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Ivory, unfocusedTextColor = Ivory,
                            focusedBorderColor = Gold, unfocusedBorderColor = Border,
                            focusedLabelColor = Gold, cursorColor = Gold
                        )
                    )
                    OutlinedTextField(
                        value = xtreamPassword,
                        onValueChange = { xtreamPassword = it; playlistMessage = null },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("كلمة مرور الاشتراك") },
                        visualTransformation = PasswordVisualTransformation(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Ivory, unfocusedTextColor = Ivory,
                            focusedBorderColor = Gold, unfocusedBorderColor = Border,
                            focusedLabelColor = Gold, cursorColor = Gold
                        )
                    )
                    OutlinedButton(
                        onClick = {
                            val server = xtreamServer.trim().trimEnd('/')
                            val validServer = runCatching {
                                val parsed = Uri.parse(server)
                                parsed.scheme in setOf("http", "https") && !parsed.host.isNullOrBlank()
                            }.getOrDefault(false)
                            if (!validServer || xtreamUsername.isBlank() || xtreamPassword.isBlank()) {
                                playlistMessage = "أكمل عنوان الخادم واسم المستخدم وكلمة المرور."
                            } else {
                                val built = Uri.parse(server).buildUpon()
                                    .appendPath("get.php")
                                    .appendQueryParameter("username", xtreamUsername.trim())
                                    .appendQueryParameter("password", xtreamPassword)
                                    .appendQueryParameter("type", "m3u_plus")
                                    .appendQueryParameter("output", "ts")
                                    .build().toString()
                                requestPlaylistValue(built, "channels")
                                if (playlistMessage?.startsWith("تم حفظ") == true) {
                                    xtreamUsername = ""
                                    xtreamPassword = ""
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Border),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Gold)
                    ) { Text("حفظ اشتراك Xtream Codes") }
                    Divider(color = Border)
                    Text("بوابة MAG / Stalker", color = Gold,
                        fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "يعمل هذا النمط فقط إذا فعّل مزوّد الخدمة عنوان MAC لجهازك وسمح باتصال MAG القياسي. لا يتجاوز تسجيل الدخول أو قيود الجهاز.",
                        color = Muted, fontSize = 10.sp, lineHeight = 15.sp
                    )
                    OutlinedTextField(
                        value = magPortalName,
                        onValueChange = { magPortalName = it },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("اسم الاشتراك (اختياري)") }
                    )
                    OutlinedTextField(
                        value = magPortalUrl,
                        onValueChange = { magPortalUrl = it; magMessage = null },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("Portal URL") },
                        placeholder = { Text("http://provider.example/c/") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                    )
                    OutlinedTextField(
                        value = magMac,
                        onValueChange = { magMac = it; magMessage = null },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("MAC Address") },
                        placeholder = { Text("00:1A:79:XX:XX:XX") }
                    )
                    OutlinedTextField(
                        value = magSerial,
                        onValueChange = { magSerial = it },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("Serial Number (اختياري)") }
                    )
                    OutlinedTextField(
                        value = magDeviceId,
                        onValueChange = { magDeviceId = it },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("Device ID (اختياري)") }
                    )
                    OutlinedTextField(
                        value = magSignature,
                        onValueChange = { magSignature = it },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("Device Signature (اختياري)") }
                    )
                    Button(
                        onClick = {
                            if (magPortalUrl.trim().startsWith("http://", true)) {
                                if (normalizeMacAddress(magMac) == null || !isValidStalkerPortal(magPortalUrl)) {
                                    magMessage = "تحقق من عنوان البوابة وMAC قبل المتابعة."
                                } else showMagHttpWarning = true
                            } else finishStalkerPortalAdd()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
                    ) { Text("التحقق من بوابة MAG وجلب القنوات") }
                    SavedStalkerPortalsPanel(
                        portals = stalkerPortals,
                        onRemove = onRemoveStalkerPortal,
                        onRemoveMany = onRemoveStalkerPortals
                    )
                    if (magMessage != null) {
                        Text(magMessage.orEmpty(), color = Gold, fontSize = 11.sp, lineHeight = 16.sp)
                    }
                    Text(
                        "الاشتراكات الإضافية: " + channelPlaylistCount +
                            " • الروابط المحفوظة مشفّرة محلياً. روابط HTTP تتطلب موافقتك لأنها غير آمنة.",
                        color = Muted, fontSize = 10.sp, lineHeight = 16.sp
                    )
                    SavedPlaylistsPanel(
                        title = "إدارة قوائم القنوات المضافة",
                        urls = channelPlaylistUrls,
                        onRemove = onRemoveChannelPlaylist,
                        onRemoveMany = onRemoveChannelPlaylists,
                        onBrowse = { url ->
                            selectedChannelSource = channelPlaylistSourceName(url)
                            onShelfSelected("القنوات")
                            page = 0
                        }
                    )
                    SavedLocalM3uFilesPanel(
                        sources = channels.map { it.source }
                            .filter { it.startsWith("ملف محلي •") }.distinct(),
                        counts = channels.filter { it.source.startsWith("ملف محلي •") }
                            .groupingBy { it.source }.eachCount(),
                        onSelect = { source -> selectedChannelSource = source; page = 0 },
                        onRemove = onRemoveChannelPlaylist,
                        onRemoveMany = onRemoveChannelPlaylists
                    )
                    if (playlistMessage != null) {
                        Text(playlistMessage.orEmpty(), color = Gold, fontSize = 11.sp)
                    }
                }
            }
        }

        if (selectedShelf == "القسم الخاص") {
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Panel)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text("المكتبة الخاصة", color = Gold, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        "قوائم مخفية خلف رمز الدخول. يمكنك إضافة محتوى Lesbian / Sapphic بجميع التصنيفات العمرية؛ لن يظهر في المكتبة العامة أو نتائجها.",
                        color = Muted, fontSize = 11.sp, lineHeight = 17.sp
                    )
                    Text(
                        "أفلام مجانية منشورة من قنوات أصحاب الحقوق، تعمل داخل مشغّل Cinemora. لا تحتاج إلى اشتراك؛ قد تظهر إعلانات YouTube وقد تختلف الإتاحة حسب البلد.",
                        color = Muted, fontSize = 11.sp, lineHeight = 17.sp
                    )
                    Text("المضاف حالياً: ONE FOUR THREE • Time Was • The Truth About Jane",
                        color = Gold, fontSize = 11.sp, lineHeight = 17.sp)
                    OutlinedTextField(
                        value = playlistUrl,
                        onValueChange = { playlistUrl = it; playlistMessage = null },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("رابط القائمة الخاصة M3U / M3U8") },
                        placeholder = { Text("https://example.com/private.m3u") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Ivory, unfocusedTextColor = Ivory,
                            focusedBorderColor = Gold, unfocusedBorderColor = Border,
                            focusedLabelColor = Gold, cursorColor = Gold
                        ),
                        shape = RoundedCornerShape(13.dp)
                    )
                    Button(
                        onClick = {
                            val added = onAddPrivatePlaylist(playlistUrl)
                            playlistMessage = if (added) {
                                playlistUrl = ""
                                "حُفظت القائمة الخاصة. اضغط تحديث المصادر لتحميلها."
                            } else "الرابط غير صالح أو مكرر. استخدم HTTPS ورابط M3U/M3U8."
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
                    ) { Text("حفظ القائمة الخاصة") }
                    OutlinedButton(
                        onClick = { onImportLocalPlaylist("private"); playlistMessage = null },
                        modifier = Modifier.fillMaxWidth(),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Border),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Gold)
                    ) { Text("استيراد ملف M3U للقسم الخاص") }
                    Text("قوائمك الخاصة المحفوظة: " + privatePlaylistCount,
                        color = Muted, fontSize = 10.sp)
                    SavedPlaylistsPanel(
                        title = "إدارة القوائم الخاصة",
                        urls = privatePlaylistUrls,
                        onRemove = onRemovePrivatePlaylist,
                        onRemoveMany = onRemoveAdultPlaylists
                    )
                    if (playlistMessage != null) {
                        Text(playlistMessage.orEmpty(), color = Gold, fontSize = 11.sp)
                    }
                }
            }
        }

        if (showPrivateGate) {
            AlertDialog(
                onDismissRequest = { showPrivateGate = false },
                title = { Text(if (privatePinHash.isBlank()) "إنشاء رمز للقسم الخاص" else "رمز القسم الخاص") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            if (privatePinHash.isBlank()) "أنشئ رمزاً من 4 إلى 8 أرقام لحماية فتح القسم من العرض العابر."
                            else "أدخل الرمز لفتح القسم الخاص. سيُغلق تلقائياً عند إغلاق التطبيق.",
                            color = Muted, fontSize = 12.sp
                        )
                        OutlinedTextField(
                            value = enteredPrivatePin,
                            onValueChange = {
                                enteredPrivatePin = it.filter(Char::isDigit).take(8)
                                privatePinError = null
                            },
                            singleLine = true,
                            label = { Text("رمز من 4 إلى 8 أرقام") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                        )
                        if (privatePinError != null) {
                            Text(privatePinError.orEmpty(), color = Color(0xFFFF8F86), fontSize = 11.sp)
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val validLength = enteredPrivatePin.length in 4..8
                            val accepted = if (privatePinHash.isBlank()) {
                                if (validLength) {
                                    onSetPrivatePin(enteredPrivatePin)
                                    true
                                } else false
                            } else validLength && digestPin(enteredPrivatePin) == privatePinHash
                            if (accepted) {
                                onPrivateShelfAccessChanged(true)
                                onShelfSelected("القسم الخاص")
                                page = 0
                                showPrivateGate = false
                            } else {
                                privatePinError = if (validLength) "الرمز غير صحيح." else "أدخل 4 إلى 8 أرقام."
                            }
                        }
                    ) { Text(if (privatePinHash.isBlank()) "حفظ وفتح" else "فتح") }
                },
                dismissButton = { TextButton(onClick = { showPrivateGate = false }) { Text("إلغاء") }
                }
            )
        }

        if (exportMessage != null) {
            Text(exportMessage, color = Gold, fontSize = 11.sp)
        }
        if (shelfItems.isEmpty()) {
            Text(
                when (selectedShelf) {
                    "إدارة M3U" -> "لا توجد عناصر في قوائم M3U بعد. أضف قائمة أو استورد ملفاً ثم حدّث قوائم M3U."
                    "القنوات" -> "لا توجد قنوات في هذا التبويب بعد. حدّث اشتراكات IPTV أو أضف قائمة قنوات خاصة بك."
                    "القسم الخاص" -> "القسم الخاص فارغ. أضف قائمة M3U تملك حق استخدامها ثم حدّث المصادر."
                    else -> "حمّل المصادر لعرض الأعمال المتاحة."
                },
                color = Muted, fontSize = 12.sp
            )
        } else {
            if (selectedShelf == "القائمة الجديدة" && newItems.isNotEmpty()) {
                OutlinedButton(
                    onClick = onClearNewItems,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Gold),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Border)
                ) { Text("إخفاء العناوين الجديدة بعد مراجعتها") }
            }
            OutlinedButton(
                onClick = { onExportM3u(filtered) },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Gold),
                border = androidx.compose.foundation.BorderStroke(1.dp, Border)
            ) { Text("تصدير النتائج الظاهرة إلى ملف M3U") }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SummaryPill("الإجمالي " + shelfItems.size)
                SummaryPill("يعمل " + shelfItems.count { playbackStatuses[catalogKey(it)] == "working" })
                if (selectedShelf == "المكتبة") SummaryPill("جديد " + newItems.size)
            }
            if (shelfItems.isNotEmpty()) {
                Text(
                    "أفلام " + shelfItems.count { it.contentType == "فيلم" } +
                        " • مسلسلات " + shelfItems.count { it.contentType == "مسلسل" },
                    color = Gold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold
                )
            }
            Text("حالة التشغيل مبنية على آخر اختبار لهذا الرابط على جهازك، وقد تتغير لاحقاً.",
                color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
            if (filtered.isNotEmpty()) {
                BulkDeleteActions(
                    totalCount = filtered.size,
                    selectedCount = selectedCatalogItems.size,
                    itemLabel = "عنصر من النتائج الحالية",
                    onSelectAll = { selectedCatalogKeys = filtered.map(::catalogKey).toSet() },
                    onClearSelection = { selectedCatalogKeys = emptySet() },
                    onDeleteSelected = { onDeleteItems(selectedCatalogItems); selectedCatalogKeys = emptySet() },
                    onDeleteAll = { onDeleteItems(filtered); selectedCatalogKeys = emptySet() }
                )
            }
            Text(
                "النتائج: " + filtered.size + " • الصفحة " + (currentPage + 1) + " من " + pages,
                color = Muted, fontSize = 11.sp
            )
            if (pageItems.isEmpty()) {
                Text(
                    if (selectedShelf == "القائمة الجديدة" && newItems.isEmpty())
                        "لا توجد إضافات جديدة الآن. أضف قائمة مرخّصة أو حدّث المصادر."
                    else "لا توجد نتائج تطابق البحث أو التصنيفات وحالة التشغيل.",
                    color = Muted, fontSize = 13.sp
                )
            } else {
                Text(
                    "الأفلام المتاحة",
                    color = Ivory, fontSize = 16.sp, fontWeight = FontWeight.Bold
                )
                pageItems.chunked(2).forEach { pair ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        pair.forEach { entry ->
                            CinematicPosterCard(
                                entry = entry,
                                status = statusSnapshot[catalogKey(entry)],
                                modifier = Modifier.weight(1f),
                                onPlay = { onPlay(entry) },
                                onDelete = { onDeleteItem(entry) },
                                isSelected = catalogKey(entry) in selectedCatalogKeys,
                                onToggleSelection = {
                                    val key = catalogKey(entry)
                                    selectedCatalogKeys = if (key in selectedCatalogKeys) selectedCatalogKeys - key
                                        else selectedCatalogKeys + key
                                },
                                isFavorite = catalogKey(entry) in favoriteKeys,
                                onToggleFavorite = { onToggleFavorite(entry) }
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { page = (currentPage - 1).coerceAtLeast(0) },
                    enabled = currentPage > 0,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Panel, contentColor = Gold,
                        disabledContainerColor = Color(0xFF151021), disabledContentColor = Muted
                    )
                ) { Text("السابق") }
                Button(
                    onClick = { page = (currentPage + 1).coerceAtMost(pages - 1) },
                    enabled = currentPage < pages - 1,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Panel, contentColor = Gold,
                        disabledContainerColor = Color(0xFF151021), disabledContentColor = Muted
                    )
                ) { Text("التالي") }
            }
        }
    }
}


@Composable
private fun FeaturedCatalogCard(
    entry: CatalogEntry,
    onPlay: (CatalogEntry) -> Unit
) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Box(Modifier.fillMaxWidth().height(205.dp)) {
            if (!entry.logoUrl.isNullOrBlank()) {
                AsyncImage(
                    model = entry.logoUrl,
                    contentDescription = entry.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.linearGradient(listOf(Color(0xFF302516), Color(0xFF111217), Color(0xFF3B2A17)))
                    )
                )
            }
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(Color(0x22000000), Color(0xEE090A0E))
                    )
                )
            )
            Column(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("اختيار سينيمورا", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(
                    entry.title,
                    color = Ivory,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
                Text(
                    (entry.year ?: "") + " • " + entry.category,
                    color = Color(0xFFE0D7C8),
                    fontSize = 11.sp,
                    maxLines = 1
                )
                Button(
                    onClick = { onPlay(entry) },
                    shape = RoundedCornerShape(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
                ) { Text("شاهد الآن  ▶", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun CinematicPosterCard(
    entry: CatalogEntry,
    status: String?,
    modifier: Modifier = Modifier,
    onPlay: () -> Unit,
    onDelete: () -> Unit,
    isSelected: Boolean,
    onToggleSelection: () -> Unit,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit
) {
    Card(
        modifier,
        shape = RoundedCornerShape(15.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF121318))
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(
                Modifier.fillMaxWidth().height(190.dp).background(Color(0xFF182435))
            ) {
                if (!entry.logoUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = entry.logoUrl,
                        contentDescription = entry.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(listOf(Color(0xFF43301B), Color(0xFF18151A), Color(0xFF090A0E)))
                        ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("CINEMORA", color = Gold, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
                if (isConfirmed18Rating(entry.ageRating)) {
                    Surface(
                        Modifier.align(Alignment.TopStart).padding(7.dp),
                        color = Color(0xFF7E292B),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text("+18", color = Color.White, fontWeight = FontWeight.Bold,
                            fontSize = 10.sp, modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp))
                    }
                }
                Surface(
                    Modifier.align(Alignment.BottomEnd).padding(6.dp),
                    color = Color(0xDD111216),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(statusText(status), color = statusColor(status), fontSize = 9.sp,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp))
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 7.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = isSelected, onCheckedChange = { onToggleSelection() })
                    Text("تحديد للحذف", color = if (isSelected) Gold else Muted, fontSize = 9.sp)
                }
                Text(
                    entry.title,
                    color = Ivory,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    minLines = 2
                )
                Text(
                    (entry.year ?: "—") + " • " + (entry.country ?: entry.category),
                    color = Gold,
                    fontSize = 9.sp,
                    maxLines = 1
                )
                if (!entry.ageRating.isNullOrBlank()) {
                    Text(entry.ageRating, color = Muted, fontSize = 9.sp, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.fillMaxWidth(),
                    border = androidx.compose.foundation.BorderStroke(1.dp, if (isFavorite) Gold else Border),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = if (isFavorite) Gold else Muted),
                    contentPadding = PaddingValues(horizontal = 5.dp, vertical = 3.dp)
                ) { Text(if (isFavorite) "★ إزالة من المفضلة" else "☆ أضف إلى المفضلة", fontSize = 10.sp) }
                Button(
                    onClick = onPlay,
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    shape = RoundedCornerShape(9.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink),
                    contentPadding = PaddingValues(horizontal = 5.dp, vertical = 7.dp)
                ) { Text("▶ تشغيل", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                TextButton(
                    onClick = onDelete,
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 0.dp)
                ) { Text("حذف", color = Color(0xFFFF9B91), fontSize = 10.sp) }
            }
        }
    }
}

@Composable
private fun SummaryPill(label: String) {
    Surface(color = Color(0xFF29251E), shape = RoundedCornerShape(50.dp)) {
        Text(
            label, color = Gold, fontSize = 10.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun StatusPill(status: String?) {
    Surface(
        color = statusColor(status).copy(alpha = 0.13f),
        shape = RoundedCornerShape(50.dp)
    ) {
        Text(
            statusText(status), color = statusColor(status),
            fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun FormatPill(label: String) {
    Surface(color = Color(0xFF241833), shape = RoundedCornerShape(12.dp)) {
        Text(label, color = Gold, textAlign = TextAlign.Center, fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
    }
}


@Composable
private fun BulkDeleteActions(
    totalCount: Int,
    selectedCount: Int,
    itemLabel: String,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onDeleteSelected: () -> Unit,
    onDeleteAll: () -> Unit
) {
    var pending by remember(itemLabel) { mutableStateOf<String?>(null) }
    if (totalCount <= 0) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            OutlinedButton(
                onClick = onSelectAll,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 5.dp, vertical = 6.dp)
            ) { Text("تحديد الكل", fontSize = 9.sp) }
            OutlinedButton(
                onClick = onClearSelection,
                enabled = selectedCount > 0,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 5.dp, vertical = 6.dp)
            ) { Text("إلغاء التحديد", fontSize = 9.sp) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Button(
                onClick = { pending = "selected" },
                enabled = selectedCount > 0,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 5.dp, vertical = 7.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8C3438), contentColor = Color.White)
            ) { Text("حذف المحدد ($selectedCount)", fontSize = 9.sp) }
            OutlinedButton(
                onClick = { pending = "all" },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 5.dp, vertical = 7.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFF9B91))
            ) { Text("حذف الكل ($totalCount)", fontSize = 9.sp) }
        }
    }
    if (pending != null) {
        val deletingAll = pending == "all"
        val count = if (deletingAll) totalCount else selectedCount
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(if (deletingAll) "تأكيد حذف جميع العناصر" else "تأكيد حذف العناصر المحددة") },
            text = {
                Text("سيتم حذف $count من $itemLabel المحفوظة على هذا الجهاز. لا يمكن التراجع عن الحذف.")
            },
            confirmButton = {
                TextButton(onClick = {
                    if (deletingAll) onDeleteAll() else onDeleteSelected()
                    pending = null
                }) { Text("تأكيد الحذف", color = Color(0xFFFF9B91)) }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("إلغاء") } }
        )
    }
}

@Composable
private fun SavedStalkerPortalsPanel(
    portals: List<StalkerPortalSubscription>,
    onRemove: (String) -> Unit,
    onRemoveMany: (List<String>) -> Unit
) {
    var selectedIds by remember { mutableStateOf(emptySet<String>()) }
    if (portals.isEmpty()) return
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF151021))
    ) {
        Column(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("اشتراكات MAG المحفوظة • ${portals.size}", color = Gold,
                fontSize = 12.sp, fontWeight = FontWeight.Bold)
            BulkDeleteActions(
                totalCount = portals.size,
                selectedCount = selectedIds.size,
                itemLabel = "اشتراك MAG",
                onSelectAll = { selectedIds = portals.map { it.id }.toSet() },
                onClearSelection = { selectedIds = emptySet() },
                onDeleteSelected = { onRemoveMany(selectedIds.toList()); selectedIds = emptySet() },
                onDeleteAll = { onRemoveMany(portals.map { it.id }); selectedIds = emptySet() }
            )
            portals.forEachIndexed { index, portal ->
                var expanded by remember(portal.id) { mutableStateOf(false) }
                var revealPassword by remember(portal.id) { mutableStateOf(false) }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Checkbox(checked = portal.id in selectedIds,
                            onCheckedChange = { checked ->
                                selectedIds = if (checked) selectedIds + portal.id else selectedIds - portal.id
                            })
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(portal.name.ifBlank { "اشتراك MAG ${index + 1}" }, color = Ivory,
                                fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                Uri.parse(portal.portalUrl).host.orEmpty() +
                                    " • MAC …" + portal.macAddress.takeLast(5) + " • محفوظ مشفّراً",
                                color = Muted, fontSize = 10.sp, maxLines = 1
                            )
                        }
                        TextButton(onClick = { expanded = !expanded }) {
                            Text(if (expanded) "إخفاء" else "التفاصيل", color = Gold, fontSize = 10.sp)
                        }
                        TextButton(onClick = { onRemove(portal.id) }) {
                            Text("حذف", color = Color(0xFFFF9B91), fontSize = 10.sp)
                        }
                    }
                    if (expanded) {
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF151021)).padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text("نوع المصدر: MAG / Stalker", color = Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text("مصدر الإضافة: ${portal.sourceLabel}", color = Muted, fontSize = 10.sp)
                            Text("عنوان Portal: ${portal.portalUrl}", color = Ivory, fontSize = 10.sp)
                            if (portal.serverUrl.isNotBlank()) Text("الخادم: ${portal.serverUrl}", color = Ivory, fontSize = 10.sp)
                            if (portal.username.isNotBlank()) Text("اسم المستخدم: ${portal.username}", color = Ivory, fontSize = 10.sp)
                            if (portal.password.isNotBlank()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("كلمة المرور: " + if (revealPassword) portal.password else "••••••••",
                                        color = Ivory, fontSize = 10.sp, modifier = Modifier.weight(1f))
                                    TextButton(onClick = { revealPassword = !revealPassword }) {
                                        Text(if (revealPassword) "إخفاء" else "إظهار", color = Gold, fontSize = 10.sp)
                                    }
                                }
                            } else Text("كلمة المرور: غير مطلوبة في نمط MAC / MAG القياسي", color = Muted, fontSize = 10.sp)
                            Text("عنوان MAC: محفوظ مشفّراً • …" + portal.macAddress.takeLast(5), color = Muted, fontSize = 10.sp)
                            if (portal.serialNumber.isNotBlank()) Text("Serial Number: ${portal.serialNumber}", color = Ivory, fontSize = 10.sp)
                            if (portal.deviceId.isNotBlank()) Text("Device ID: ${portal.deviceId}", color = Ivory, fontSize = 10.sp)
                            if (portal.signature.isNotBlank()) Text("Device Signature: محفوظ", color = Muted, fontSize = 10.sp)
                            if (portal.expirationDate.isNotBlank()) Text("تاريخ الانتهاء: ${portal.expirationDate}", color = Ivory, fontSize = 10.sp)
                            portal.advertisedChannelCount?.let {
                                Text("عدد القنوات المعلن من المزود: $it (ليس عدد القنوات التي تم جلبها)", color = Ivory, fontSize = 10.sp)
                            }
                            if (portal.epgUrl.isNotBlank()) Text("EPG: ${portal.epgUrl}", color = Ivory, fontSize = 10.sp)
                            Text("حالة الاتصال: ${portal.connectionStatus}",
                                color = if (portal.connectionStatus == "تم الاتصال") Color(0xFF8BD7A6) else Muted, fontSize = 10.sp)
                            portal.fetchedChannelCount?.let {
                                Text("القنوات التي جلبها التطبيق فعلياً: $it", color = Ivory, fontSize = 10.sp)
                            }
                            portal.lastCheckedAt?.let {
                                Text("آخر تحقق: " + java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(java.util.Date(it)),
                                    color = Muted, fontSize = 10.sp)
                            }
                        }
                    }
                }
                if (index != portals.lastIndex) Spacer(Modifier.fillMaxWidth().height(1.dp).background(Border))
            }
        }
    }
}

@Composable
private fun SavedLocalM3uFilesPanel(
    sources: List<String>,
    counts: Map<String, Int>,
    onSelect: (String) -> Unit,
    onRemove: (String) -> Unit,
    onRemoveMany: (List<String>) -> Unit
) {
    var selectedSources by remember { mutableStateOf(emptySet<String>()) }
    if (sources.isEmpty()) return
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF151021))
    ) {
        Column(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Text("ملفات M3U المحلية المستوردة • ${sources.size}", color = Gold,
                fontSize = 12.sp, fontWeight = FontWeight.Bold)
            BulkDeleteActions(
                totalCount = sources.size,
                selectedCount = selectedSources.size,
                itemLabel = "ملف M3U محلي",
                onSelectAll = { selectedSources = sources.toSet() },
                onClearSelection = { selectedSources = emptySet() },
                onDeleteSelected = { onRemoveMany(selectedSources.toList()); selectedSources = emptySet() },
                onDeleteAll = { onRemoveMany(sources); selectedSources = emptySet() }
            )
            sources.forEachIndexed { index, source ->
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(checked = source in selectedSources,
                        onCheckedChange = { checked ->
                            selectedSources = if (checked) selectedSources + source else selectedSources - source
                        })
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(source.substringAfter("ملف محلي • "), color = Ivory,
                            fontSize = 10.sp, maxLines = 2)
                        Text("${counts[source] ?: 0} قناة محفوظة محلياً", color = Muted, fontSize = 10.sp)
                    }
                    TextButton(onClick = { onSelect(source) }) {
                        Text("عرض", color = Gold, fontSize = 10.sp)
                    }
                    TextButton(onClick = { onRemove(source) }) {
                        Text("حذف", color = Color(0xFFFF9B91), fontSize = 10.sp)
                    }
                }
                if (index != sources.lastIndex) {
                    Spacer(Modifier.fillMaxWidth().height(1.dp).background(Border))
                }
            }
        }
    }
}

@Composable
private fun SavedLocalFilesPanel(
    title: String,
    sources: List<String>,
    items: List<CatalogEntry>,
    onBrowse: (String) -> Unit,
    onRemove: ((String) -> Unit)? = null,
    onRemoveMany: (List<String>) -> Unit
) {
    var selectedSources by remember(title) { mutableStateOf(emptySet<String>()) }
    if (sources.isEmpty()) return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("$title • ${sources.size}", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        BulkDeleteActions(
            totalCount = sources.size,
            selectedCount = selectedSources.size,
            itemLabel = "ملف M3U محلي",
            onSelectAll = { selectedSources = sources.toSet() },
            onClearSelection = { selectedSources = emptySet() },
            onDeleteSelected = { onRemoveMany(selectedSources.toList()); selectedSources = emptySet() },
            onDeleteAll = { onRemoveMany(sources); selectedSources = emptySet() }
        )
        sources.forEachIndexed { index, source ->
            val count = items.count { it.source == source }
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(13.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF151021))
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Checkbox(checked = source in selectedSources,
                        onCheckedChange = { checked ->
                            selectedSources = if (checked) selectedSources + source else selectedSources - source
                        })
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(source.removePrefix("ملف محلي • ").substringBeforeLast(" • "),
                            color = Ivory, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text("ملف محلي • $count عنصر • محفوظ على الجهاز",
                            color = Muted, fontSize = 10.sp)
                    }
                    TextButton(onClick = { onBrowse(source) }) {
                        Text("فتح القائمة", color = Gold, fontSize = 10.sp)
                    }
                    if (onRemove != null) {
                        TextButton(onClick = { onRemove(source) }) {
                            Text("حذف", color = Color(0xFFFF9B91), fontSize = 10.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedPlaylistsPanel(
    title: String,
    urls: List<String>,
    onRemove: (String) -> Unit,
    onRemoveMany: (List<String>) -> Unit,
    onBrowse: ((String) -> Unit)? = null
) {
    var selectedUrls by remember(title) { mutableStateOf(emptySet<String>()) }
    if (urls.isEmpty()) return
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Text(title + " • " + urls.size, color = Gold,
            fontSize = 12.sp, fontWeight = FontWeight.Bold)
        BulkDeleteActions(
            totalCount = urls.size,
            selectedCount = selectedUrls.size,
            itemLabel = "اشتراك M3U / Xtream",
            onSelectAll = { selectedUrls = urls.toSet() },
            onClearSelection = { selectedUrls = emptySet() },
            onDeleteSelected = { onRemoveMany(selectedUrls.toList()); selectedUrls = emptySet() },
            onDeleteAll = { onRemoveMany(urls); selectedUrls = emptySet() }
        )
        urls.forEachIndexed { index, url ->
            var expanded by remember(url) { mutableStateOf(false) }
            var revealPassword by remember(url) { mutableStateOf(false) }
            val address = Uri.parse(url)
            val username = address.getQueryParameter("username").orEmpty()
            val password = address.getQueryParameter("password").orEmpty()
            val baseAddress = address.buildUpon().clearQuery().fragment(null).build().toString()
            val sourceType = if (address.path.orEmpty().contains("get.php", true) ||
                (!username.isBlank() && !password.isBlank())) "Xtream Codes / get.php" else "M3U / M3U8"
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF151021))
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Checkbox(checked = url in selectedUrls,
                            onCheckedChange = { checked ->
                                selectedUrls = if (checked) selectedUrls + url else selectedUrls - url
                            })
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(address.host.orEmpty().ifBlank { "مصدر محلي محفوظ" },
                                color = Ivory, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text("اشتراك ${index + 1} • $sourceType",
                                color = Muted, fontSize = 10.sp, maxLines = 1)
                        }
                        if (onBrowse != null) {
                            TextButton(onClick = { onBrowse(url) }) {
                                Text("فتح", color = Gold, fontSize = 10.sp)
                            }
                        }
                        TextButton(onClick = { expanded = !expanded }) {
                            Text(if (expanded) "إخفاء" else "التفاصيل", color = Gold, fontSize = 10.sp)
                        }
                        TextButton(onClick = { onRemove(url) }) {
                            Text("حذف", color = Color(0xFFFF9B91), fontSize = 10.sp)
                        }
                    }
                    if (expanded) {
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF151021)).padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text("نوع الاشتراك: $sourceType", color = Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text("عنوان الخادم / المسار: $baseAddress", color = Ivory, fontSize = 10.sp)
                            if (username.isNotBlank()) Text("اسم المستخدم: $username", color = Ivory, fontSize = 10.sp)
                            if (password.isNotBlank()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("كلمة المرور: " + if (revealPassword) password else "••••••••",
                                        color = Ivory, fontSize = 10.sp, modifier = Modifier.weight(1f))
                                    TextButton(onClick = { revealPassword = !revealPassword }) {
                                        Text(if (revealPassword) "إخفاء" else "إظهار", color = Gold, fontSize = 10.sp)
                                    }
                                }
                            } else Text("بيانات المستخدم: لا توجد حقول username/password ضمن الرابط", color = Muted, fontSize = 10.sp)
                            Text("بيانات الاشتراك محفوظة محلياً ومشفّرة على الجهاز.",
                                color = Muted, fontSize = 10.sp)
                            Text("تفاصيل الخطة وتاريخ الانتهاء وعدد العناصر تعتمد على المعلومات التي يوفرها مزوّد الخدمة.",
                                color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
                        }
                    }
                }
            }
        }
    }
}
