package com.example.ui.player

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.OnboardingStore
import com.example.ui.theme.LocalPlayerTheme

private data class OnboardingPage(
    val icon: ImageVector,
    val title: String,
    val body: String
)

private val pages = listOf(
    OnboardingPage(
        Icons.Rounded.AutoAwesome,
        "Welcome to MuZik",
        "Great Sage Audio plays your downloaded songs and online music " +
            "in one place — in sequence, the way you queued them. " +
            "Shuffle only happens when you turn it on."
    ),
    OnboardingPage(
        Icons.Rounded.Cast,
        "Bridge Anywhere",
        "Play and control MuZik from your laptop on any network — " +
            "phone on mobile data, laptop on Wi-Fi. Open Bridge from " +
            "Home or Profile, scan the QR, approve on your phone. " +
            "The connection is end-to-end encrypted."
    ),
    OnboardingPage(
        Icons.Rounded.Swipe,
        "Gestures & Sage Tools",
        "Swipe the artwork for next or previous, double-tap its " +
            "sides to jump 10 seconds. Everything else — sleep timer, " +
            "equalizer, A-B loop, queue, Living Canvas background — " +
            "lives in the labelled Sage Tools button on the player."
    ),
    OnboardingPage(
        Icons.Rounded.Lock,
        "Permissions, only if you ask",
        "MuZik asks for nothing up front. Device-music access, " +
            "microphone for voice, and the floating song popup are " +
            "each opt-in from inside the app, explained before the " +
            "system prompt appears."
    )
)

/**
 * First-run onboarding (Phase 3): 4 skippable pages, shown once.
 * Uses the current theme — no redesign. [onFinish] fires on Skip and
 * on the last page's Start; the caller persists "seen".
 */
@Composable
fun OnboardingOverlay(onFinish: () -> Unit) {
    val theme = LocalPlayerTheme.current
    var page by remember { mutableIntStateOf(0) }
    val current = pages[page]
    val last = OnboardingStore.isLastPage(page, pages.size)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 28.dp, vertical = 20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "MuZik · Great Sage Audio",
                color = theme.textSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Text(
                "Skip",
                color = theme.primary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clickable { onFinish() }
                    .semantics { contentDescription = "Skip onboarding" }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            )
        }

        Spacer(Modifier.weight(1f))

        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(CircleShape)
                .background(theme.primary.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                current.icon,
                contentDescription = null,
                tint = theme.primary,
                modifier = Modifier.size(42.dp)
            )
        }
        Spacer(Modifier.height(28.dp))
        Text(
            current.title,
            color = theme.textPrimary,
            fontSize = 30.sp,
            lineHeight = 36.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(14.dp))
        Text(
            current.body,
            color = theme.textSecondary,
            fontSize = 16.sp,
            lineHeight = 24.sp
        )

        Spacer(Modifier.weight(1f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pages.indices.forEach { index ->
                    Box(
                        modifier = Modifier
                            .size(if (index == page) 22.dp else 8.dp, 8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                if (index == page) theme.primary else theme.surface
                            )
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(theme.primary)
                    .clickable {
                        if (last) onFinish()
                        else page = OnboardingStore.nextPage(page, pages.size)
                    }
                    .semantics {
                        contentDescription =
                            if (last) "Start using MuZik" else "Next onboarding page"
                    }
                    .padding(vertical = 15.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (last) "Start listening" else "Next",
                    color = Color.Black,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
