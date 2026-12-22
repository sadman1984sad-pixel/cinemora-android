package com.cinemora.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val AI_PREFS = "cinemora-film-ai"
private const val AI_KEY_CIPHER = "gemini_key_cipher"
private const val AI_KEY_ALIAS = "cinemora_film_ai_key_v1"
private const val AI_CIPHER_PREFIX = "cinemora-ai:v1:"
private const val AI_MODEL = "gemini-3.8-flash"

private data class FilmInterviewMessage(val role: String, val text: String)

private fun aiEncryptionKey(): SecretKey {
    val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (store.getKey(AI_KEY_ALIAS, null) as? SecretKey)?.let { return it }
    val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
    generator.init(
        KeyGenParameterSpec.Builder(
            AI_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true)
            .build()
    )
    return generator.generateKey()
}

private fun encryptAiKey(value: String): String {
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, aiEncryptionKey())
    val packed = cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8))
    return AI_CIPHER_PREFIX + Base64.encodeToString(packed, Base64.NO_WRAP)
}

private fun decryptAiKey(value: String): String {
    require(value.startsWith(AI_CIPHER_PREFIX))
    val packed = Base64.decode(value.removePrefix(AI_CIPHER_PREFIX), Base64.NO_WRAP)
    require(packed.size > 12)
    val iv = packed.copyOfRange(0, 12)
    val payload = packed.copyOfRange(12, packed.size)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.DECRYPT_MODE, aiEncryptionKey(), GCMParameterSpec(128, iv))
    return String(cipher.doFinal(payload), Charsets.UTF_8)
}

private fun readAiKey(context: Context): String =
    runCatching {
        val encoded = context.getSharedPreferences(AI_PREFS, Context.MODE_PRIVATE)
            .getString(AI_KEY_CIPHER, null) ?: return ""
        decryptAiKey(encoded)
    }.getOrDefault("")

private fun saveAiKey(context: Context, value: String) {
    val prefs = context.getSharedPreferences(AI_PREFS, Context.MODE_PRIVATE)
    if (value.isBlank()) prefs.edit().remove(AI_KEY_CIPHER).apply()
    else prefs.edit().putString(AI_KEY_CIPHER, encryptAiKey(value.trim())).apply()
}

private suspend fun requestGeminiFilmDetective(
    apiKey: String,
    history: List<FilmInterviewMessage>,
    searchEvidence: String
): Pair<String, String?> = withContext(Dispatchers.IO) {
    val systemPrompt = """
You are CINEMORA's conversational film detective. Talk naturally in Arabic unless the user asks otherwise.
The user may remember only scenes, fragments of dialogue, actors, clothes, locations, approximate years, language, or how a film made them feel.
Your job is to interview them patiently, not behave like a keyword search box:
- Keep the full conversation context and connect details across turns.
- Ask exactly ONE useful, discriminating follow-up question when the evidence is insufficient. Avoid repeating questions already answered.
- When there are plausible candidates, present a short ranked list, explain which clues match and which remain uncertain, and ask which detail distinguishes them.
- Never invent a film, cast member, scene, year, source, or playback link. Clearly label hypotheses.
- Convert established clues into compact multilingual search phrases (original title, alternate spellings, year, actors/director, scene descriptions, and translations).
- Distinguish a directory/article from an actual video page. A page appearing in search does not prove playback.
- Respect law, age restrictions, provider terms and regional access; do not suggest bypassing them.
- Do not claim that you have personally watched, opened, or verified a page.
At the end of EVERY response, add exactly one machine-readable final line:
[[CINEMORA_SEARCH: concise search query]]
If there is not yet enough information to search use [[CINEMORA_SEARCH:]].
Keep the normal Arabic response useful and conversational. Do not output any other machine-readable markers.
""".trimIndent()

    val conversation = buildString {
        history.takeLast(16).forEach { message ->
            append(if (message.role == "assistant") "المحقق الذكي: " else "المستخدم: ")
            append(message.text.take(2400))
            append("\n\n")
        }
        if (searchEvidence.isNotBlank()) {
            append("نتائج البحث الحالية من فهارس عامة (قد تكون غير دقيقة وليست إثباتاً للتشغيل). حلّلها وقارنها بقرائن الحوار، واذكر أقرب الاحتمالات وما ينقص للتحقق:\n")
            append(searchEvidence.take(9000))
        }
    }.take(24_000)

    // Stateless Interactions requests keep the conversation context on-device
    // while explicitly opting out of server-side interaction storage.
    val body = JSONObject()
        .put("model", AI_MODEL)
        .put("store", false)
        .put("system_instruction", systemPrompt)
        .put("input", conversation)
        .put("generation_config", JSONObject().put("thinking_level", "low").put("max_output_tokens", 650))
    val endpoint = "https://generativelanguage.googleapis.com/v1beta/interactions"
    val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 12000
        readTimeout = 35000
        doOutput = true
        setRequestProperty("Content-Type", "application/json; charset=utf-8")
        setRequestProperty("Api-Revision", "2026-05-20")
        setRequestProperty("x-goog-api-key", apiKey)
        setRequestProperty("Accept", "application/json")
    }
    try {
        connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText().take(500_000) }.orEmpty()
        if (code !in 200..299) {
            val reason = runCatching { JSONObject(raw).optJSONObject("error")?.optString("message") }.getOrNull()
            error(
                when (code) {
                    400, 401, 403 -> "رفضت خدمة Gemini المفتاح أو الطلب. راجع مفتاح API وصلاحياته."
                    404 -> "نموذج الذكاء الاصطناعي غير متاح لهذا المفتاح أو المشروع حالياً."
                    429 -> "وصلت إلى حد الطلبات أو الحصة المتاحة في خدمة الذكاء الاصطناعي."
                    else -> "تعذر الاتصال بخدمة الذكاء الاصطناعي (HTTP $code)." +
                        reason?.takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()
                }
            )
        }
        val root = JSONObject(raw)
        val answerFromRoot = root.optString("output_text").trim()
        val steps = root.optJSONArray("steps")
        val answer = if (answerFromRoot.isNotBlank()) answerFromRoot else buildString {
            for (index in 0 until (steps?.length() ?: 0)) {
                val step = steps?.optJSONObject(index) ?: continue
                if (step.optString("type") != "model_output") continue
                val blocks = step.optJSONArray("content") ?: continue
                for (blockIndex in 0 until blocks.length()) {
                    val block = blocks.optJSONObject(blockIndex) ?: continue
                    if (block.optString("type") == "text") append(block.optString("text"))
                }
            }
        }.trim()
        if (answer.isBlank()) error("لم يصل رد نصي من خدمة الذكاء الاصطناعي.")
        val marker = Regex("""(?s)\[\[CINEMORA_SEARCH:(.*?)]]\s*$""").find(answer)
        val searchQuery = marker?.groupValues?.get(1)?.trim()?.takeIf { it.length >= 3 }
        val visible = if (marker != null) answer.removeRange(marker.range).trim() else answer
        Pair(visible, searchQuery)
    } finally {
        connection.disconnect()
    }
}

@Composable
internal fun AiFilmInterviewerPanel(
    initialClue: String,
    searchEvidence: String,
    onSearchClues: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var apiKey by remember { mutableStateOf(readAiKey(context)) }
    var draftKey by rememberSaveable { mutableStateOf("") }
    var messageText by rememberSaveable { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var nextSearchQuery by remember { mutableStateOf<String?>(null) }
    var showSettings by rememberSaveable { mutableStateOf(apiKey.isBlank()) }
    val messages = remember {
        mutableStateListOf(
            FilmInterviewMessage(
                "assistant",
                "أنا محقق CINEMORA السينمائي. احكِ لي ما تتذكره، حتى لو كانت مشاهد متفرقة أو تفاصيل غير مؤكدة. سأطرح سؤالاً واحداً في كل مرة وأضيّق الاحتمالات معك."
            )
        )
    }
    var seededClue by rememberSaveable { mutableStateOf("") }
    androidx.compose.runtime.LaunchedEffect(initialClue) {
        val clue = initialClue.trim()
        if (clue.length >= 2 && clue != seededClue) {
            if (messages.none { it.role == "user" }) {
                messages.add(FilmInterviewMessage("user", "القرينة الأولى التي أبدأ منها: $clue"))
            }
            seededClue = clue
        }
    }

    fun send(text: String, evidence: String = "") {
        val clean = text.trim()
        if (clean.isBlank() || loading) return
        if (apiKey.isBlank()) {
            showSettings = true
            errorText = "أضف مفتاح Gemini API أولاً لتفعيل الحوار الذكي."
            return
        }
        messages.add(FilmInterviewMessage("user", clean))
        messageText = ""
        loading = true
        errorText = null
        nextSearchQuery = null
        val history = messages.toList()
        scope.launch {
            try {
                val reply = requestGeminiFilmDetective(apiKey, history, evidence)
                messages.add(FilmInterviewMessage("assistant", reply.first))
                nextSearchQuery = reply.second
            } catch (error: Exception) {
                errorText = error.message ?: "تعذر الحصول على رد من خدمة الذكاء الاصطناعي."
                messages.add(FilmInterviewMessage("assistant", "تعذر إكمال هذه الخطوة. يمكنك إعادة المحاولة بعد التحقق من الاتصال وإعدادات الخدمة."))
            } finally {
                loading = false
            }
        }
    }

    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF171B24))
    ) {
        Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("CINEMORA AI • المحقق السينمائي", color = Color(0xFFE0BC7A),
                        fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                    Text("حوار تفاعلي لفهم القصة وتجميع القرائن", color = Color(0xFF9AA8B8), fontSize = 10.sp)
                }
                TextButton(onClick = { showSettings = !showSettings }) {
                    Text(if (showSettings) "إخفاء الإعدادات" else "إعداد الذكاء الاصطناعي", color = Color(0xFFE0BC7A), fontSize = 10.sp)
                }
            }

            if (showSettings) {
                Column(
                    Modifier.fillMaxWidth().background(Color(0xFF101722), RoundedCornerShape(12.dp)).padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Text("مفتاح Gemini API", color = Color(0xFFEEF2F7), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = draftKey,
                        onValueChange = { draftKey = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("الصق مفتاح API الخاص بك") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                    )
                    Text(
                        "لا يضيف هذا الخيار أي نموذج إلى الهاتف. تُرسل رسائل المحادثة إلى Google Gemini عبر الإنترنت، وقد تنطبق حدود استخدام أو رسوم بحسب حسابك وخطتك. يُخزّن المفتاح مشفّراً في Android Keystore، لكن استخدام مفتاح مباشر داخل تطبيق على جهازك ليس بديلاً عن خادم وسيط آمن إذا كان المفتاح حساساً.",
                        color = Color(0xFF9AA8B8), fontSize = 9.sp, lineHeight = 14.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Button(
                            onClick = {
                                if (draftKey.trim().isNotBlank()) {
                                    runCatching { saveAiKey(context, draftKey.trim()) }
                                        .onSuccess {
                                            apiKey = draftKey.trim()
                                            draftKey = ""
                                            showSettings = false
                                            errorText = null
                                        }
                                        .onFailure { errorText = "تعذر تشفير المفتاح على هذا الجهاز." }
                                }
                            },
                            enabled = draftKey.trim().isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE0BC7A), contentColor = Color(0xFF101722))
                        ) { Text("حفظ وتفعيل", fontSize = 10.sp) }
                        if (apiKey.isNotBlank()) {
                            OutlinedButton(onClick = {
                                saveAiKey(context, "")
                                apiKey = ""
                                draftKey = ""
                                showSettings = true
                            }) { Text("حذف المفتاح", fontSize = 10.sp) }
                        }
                    }
                    TextButton(onClick = {
                        openAiKeyInstructions(context)
                    }) { Text("كيفية إنشاء مفتاح في Google AI Studio", color = Color(0xFF9AA8B8), fontSize = 9.sp) }
                }
            }

            if (initialClue.isNotBlank() && messages.size == 1) {
                Text("بداية من وصفك: $initialClue", color = Color(0xFFEEF2F7), fontSize = 10.sp, lineHeight = 15.sp)
            }

            messages.takeLast(10).forEach { message ->
                val isAssistant = message.role == "assistant"
                Column(
                    Modifier.fillMaxWidth()
                        .background(
                            if (isAssistant) Color(0xFF222A36) else Color(0xFF2D281F),
                            RoundedCornerShape(12.dp)
                        )
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(if (isAssistant) "المحقق الذكي" else "أنت",
                        color = if (isAssistant) Color(0xFFE0BC7A) else Color(0xFFCFB17A),
                        fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    Text(message.text, color = Color(0xFFEEF2F7), fontSize = 11.sp, lineHeight = 17.sp)
                }
            }

            if (nextSearchQuery != null) {
                Button(
                    onClick = {
                        val query = nextSearchQuery ?: return@Button
                        onSearchClues(query)
                        nextSearchQuery = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE0BC7A), contentColor = Color(0xFF101722))
                ) { Text("ابحث بالقرائن التي استنتجها الذكاء الاصطناعي", fontSize = 10.sp) }
            }

            if (searchEvidence.isNotBlank()) {
                OutlinedButton(
                    onClick = { send("حلّل نتائج البحث التي وصلتنا الآن، قارنها بكل قرائن الحوار، وحدد أفضل المرشحين وما الذي ينبغي التحقق منه.", searchEvidence) },
                    enabled = apiKey.isNotBlank() && !loading,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("حلّل نتائج البحث بالذكاء الاصطناعي", fontSize = 10.sp) }
            }

            OutlinedTextField(
                value = messageText,
                onValueChange = { messageText = it },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                maxLines = 4,
                label = { Text("احكِ مشهداً أو أجب عن السؤال") },
                placeholder = { Text("مثلاً: أتذكر باباً خشبياً ورجلاً يحمل زجاجات الحليب...") }
            )
            Button(
                onClick = { send(messageText) },
                enabled = messageText.isNotBlank() && apiKey.isNotBlank() && !loading,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE0BC7A), contentColor = Color(0xFF101722))
            ) {
                if (loading) {
                    CircularProgressIndicator(Modifier.size(15.dp), color = Color(0xFF101722), strokeWidth = 2.dp)
                    Spacer(Modifier.size(7.dp))
                }
                Text(if (loading) "المحقق يحلل القرائن…" else "أرسل للمحقق", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            if (errorText != null) Text(errorText.orEmpty(), color = Color(0xFFFF9B91), fontSize = 10.sp)
            if (apiKey.isBlank()) {
                Text("الحوار الذكي جاهز للربط، لكنه لن يرسل طلبات حتى تضيف مفتاح الخدمة. البحث متعدد المصادر الحالي يظل متاحاً دون مفتاح.",
                    color = Color(0xFFFFD68A), fontSize = 9.sp, lineHeight = 14.sp)
            }
        }
    }
}

private fun openAiKeyInstructions(context: Context) {
    runCatching {
        val intent = android.content.Intent(
            android.content.Intent.ACTION_VIEW,
            android.net.Uri.parse("https://aistudio.google.com/app/apikey")
        )
        intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
