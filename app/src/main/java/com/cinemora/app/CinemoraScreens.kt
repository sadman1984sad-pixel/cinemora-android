package com.cinemora.app

import android.net.Uri
import androidx.compose.foundation.background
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.CompositionLocalProvider

private val Ink = Color(0xFF090A0E)
private val Panel = Color(0xFF171920)
private val Gold = Color(0xFFD8B77A)
private val Ivory = Color(0xFFF3F0E9)
private val Muted = Color(0xFFAAA7A0)
private val Border = Color(0xFF34343B)

@Composable
fun CinemoraRoot() {
    var streamUrl by rememberSaveable { mutableStateOf("") }
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    var validationMessage by rememberSaveable { mutableStateOf<String?>(null) }

    if (showPlayer) {
        CinemoraPlayerScreen(
            url = streamUrl.trim(),
            onBack = { showPlayer = false }
        )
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
            }
        )
    }
}

@Composable
private fun CinemoraHomeScreen(
    streamUrl: String,
    onStreamUrlChange: (String) -> Unit,
    validationMessage: String?,
    onPlay: () -> Unit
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
                    text = "الإصدار 0.1",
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
