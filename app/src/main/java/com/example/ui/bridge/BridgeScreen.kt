package com.example.ui.bridge

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.bridge.BridgeManager
import com.example.data.MusicPlayerManager
import com.example.ui.theme.LocalPlayerTheme
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/**
 * MuZik Bridge screen: one-time QR/PIN pairing with countdown, connected
 * devices with revoke, and plain-words security state.
 */
@Composable
fun BridgeScreen(onBack: () -> Unit) {
    val theme = LocalPlayerTheme.current
    val context = LocalContext.current
    val isRunning by BridgeManager.isRunning.collectAsState()
    val url by BridgeManager.url.collectAsState()
    val alternateUrls by BridgeManager.alternateUrls.collectAsState()
    val diagnostic by BridgeManager.diagnostic.collectAsState()
    val qrContent by BridgeManager.qrContent.collectAsState()
    val pin by BridgeManager.pin.collectAsState()
    val secondsLeft by BridgeManager.secondsLeft.collectAsState()
    val error by BridgeManager.error.collectAsState()
    val devices by BridgeManager.devices.collectAsState()
    val remoteOwnerName by MusicPlayerManager.remoteOwnerName.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(
                    Icons.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = theme.textPrimary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "MuZik Bridge",
                    color = theme.textPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Play and control on your laptop or another device — " +
                        "no account, nothing to install there.",
                    color = theme.textSecondary,
                    fontSize = 13.sp
                )
            }
            Icon(
                Icons.Rounded.Cast,
                contentDescription = null,
                tint = if (isRunning) theme.primary else theme.textSecondary,
                modifier = Modifier.size(30.dp)
            )
        }

        Spacer(Modifier.height(18.dp))

        // On/off card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(theme.cardBg)
                .border(1.dp, theme.surface, RoundedCornerShape(16.dp))
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    if (isRunning) "Bridge is on" else "Bridge is off",
                    color = theme.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    if (isRunning) {
                        "Your phone is hosting the web player on this Wi-Fi."
                    } else {
                        "Off by default. Turn it on only while you cross-play."
                    },
                    color = theme.textSecondary,
                    fontSize = 13.sp
                )
            }
            Switch(
                checked = isRunning,
                onCheckedChange = { on ->
                    if (on) BridgeManager.start(context) else BridgeManager.stop()
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.Black,
                    checkedTrackColor = theme.primary,
                    uncheckedThumbColor = theme.textSecondary,
                    uncheckedTrackColor = theme.surface
                ),
                modifier = Modifier.semantics {
                    contentDescription = "MuZik Bridge on or off"
                }
            )
        }

        error?.let { message ->
            Spacer(Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFFE22134).copy(alpha = 0.14f))
                    .border(1.dp, Color(0xFFE22134).copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                    .padding(16.dp)
            ) {
                Text(message, color = theme.textPrimary, fontSize = 14.sp)
            }
        }

        if (isRunning) {
            Spacer(Modifier.height(18.dp))

            // One-time QR card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(theme.cardBg)
                    .border(1.dp, theme.surface, RoundedCornerShape(16.dp))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = theme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "One-time code · expires in 0:%02d".format(secondsLeft.coerceAtLeast(0)),
                        color = theme.primary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Scan with your laptop camera, or open the address below " +
                        "and type the PIN. Each code works once, then it is gone — " +
                        "a screenshot of an old code cannot pair.",
                    color = theme.textSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(18.dp))
                val qrBitmap = remember(qrContent) {
                    qrContent?.let { generateQrBitmap(it, 640) }
                }
                if (qrBitmap != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White)
                            .padding(14.dp)
                    ) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "One-time MuZik Bridge pairing QR code",
                            modifier = Modifier.size(240.dp)
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    "Type exactly this in your laptop browser (http, not https):",
                    color = theme.textSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    url ?: "",
                    color = theme.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                if (alternateUrls.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "If that doesn't load, try: " +
                            alternateUrls.joinToString("  ·  "),
                        color = theme.textSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }
                diagnostic?.let { line ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        line,
                        color = theme.textSecondary,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "PIN  ${pin ?: "------"}",
                    color = theme.textPrimary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 4.sp
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .border(1.dp, theme.surface, RoundedCornerShape(999.dp))
                        .clickable { BridgeManager.refreshPairingCode() }
                        .semantics { contentDescription = "Generate a new one-time code" }
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = theme.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "New code",
                        color = theme.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    "After scanning, compare the verification code on both " +
                        "screens and approve here. Only approve your own device.",
                    color = theme.textSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            }

            if (remoteOwnerName != null) {
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(theme.primary.copy(alpha = 0.14f))
                        .border(1.dp, theme.primary.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Laptop,
                        contentDescription = null,
                        tint = theme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "Playing on $remoteOwnerName",
                        color = theme.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "Bring back",
                        color = theme.primary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { BridgeManager.bringBackFromPhone() }
                            .semantics { contentDescription = "Bring playback back to phone" }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            Spacer(Modifier.height(22.dp))
            Text(
                "Connected devices",
                color = theme.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            if (devices.isEmpty()) {
                Text(
                    "No devices paired yet. Pairing is encrypted end to end " +
                        "on your Wi-Fi — state and controls never travel in plain text.",
                    color = theme.textSecondary,
                    fontSize = 13.sp
                )
            } else {
                devices.forEach { device ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(theme.cardBg)
                            .border(1.dp, theme.surface, RoundedCornerShape(14.dp))
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(theme.surface),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Laptop,
                                contentDescription = null,
                                tint = theme.textPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                device.name + if (device.isOwner) " · playing" else "",
                                color = theme.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Encrypted session · ${device.ip} · code ${device.verificationCode}",
                                color = theme.textSecondary,
                                fontSize = 12.sp
                            )
                        }
                        IconButton(
                            onClick = { BridgeManager.kick(device.id) },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Disconnect ${device.name}",
                                tint = Color(0xFFE22134)
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(22.dp))

        // Plain-words security card (always visible)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(theme.cardBg)
                .border(1.dp, theme.surface, RoundedCornerShape(16.dp))
                .padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.Security,
                    contentDescription = null,
                    tint = theme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "How Bridge stays secure",
                    color = theme.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(10.dp))
            listOf(
                "One-time QR/PIN: expires in 60 seconds, works once, then rotates. " +
                    "Never share a screenshot of it.",
                "You approve every device here, after comparing the verification " +
                    "code on both screens.",
                "Controls, queue and likes are AES-256-GCM encrypted with replay " +
                    "protection. Keys exist only in memory and die when Bridge turns off.",
                "Audio itself travels on your Wi-Fi behind a short-lived, " +
                    "single-track token — a browser player cannot decrypt audio, " +
                    "so treat your Wi-Fi password as part of the lock.",
                "Same Wi-Fi only, private addresses only, off by default. " +
                    "Turn Bridge off when you are done."
            ).forEach { line ->
                Row(modifier = Modifier.padding(vertical = 4.dp)) {
                    Text("•  ", color = theme.primary, fontSize = 14.sp)
                    Text(
                        line,
                        color = theme.textSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Spacer(Modifier.height(28.dp))
    }
}

private fun generateQrBitmap(content: String, size: Int): Bitmap? {
    return try {
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 1,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        for (x in 0 until size) {
            for (y in 0 until size) {
                bitmap.setPixel(
                    x, y,
                    if (matrix[x, y]) android.graphics.Color.BLACK
                    else android.graphics.Color.WHITE
                )
            }
        }
        bitmap
    } catch (e: Exception) {
        null
    }
}
