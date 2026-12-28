package com.reflection.dashcam.ui.guide

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reflection.dashcam.ui.theme.AccentCyan
import com.reflection.dashcam.ui.theme.BgObsidian
import com.reflection.dashcam.ui.theme.SurfaceCard
import com.reflection.dashcam.ui.theme.TextPrimary
import com.reflection.dashcam.ui.theme.TextSecondary

@Composable
fun GuideScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgObsidian)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Mount & Troubleshooting Guide", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = TextPrimary)

        GuideCard(
            title = "1. Orientation & Placement",
            bullets = listOf(
                "Mount horizontally (landscape). Camera sensors are natively landscape — portrait wastes pixels on sky/hood and cuts off adjacent lanes.",
                "Best spot: upper-center, just behind or below the rearview mirror for a symmetric view and light tint shade.",
                "Place the lens inside the windshield wiper sweep so rain doesn't blind recordings.",
                "Keep the lens close to the glass to minimize dashboard reflections.",
                "Check in Onboarding / Framing Preview that the mount clamp doesn't clip the ultra-wide lens."
            )
        )
        GuideCard(
            title = "2. Heat & Battery Health",
            bullets = listOf(
                "Direct sun + charging + video encoding creates significant heat. Enable your phone's 80% charge limit or bypass charging if available.",
                "Use OLED Blackout / Cool Mode while driving to cut display heat and power draw.",
                "In hot summers, switch to the Eco / Hot Climate preset (720p HEVC ~2.5 Mbps)."
            )
        )
        GuideCard(
            title = "3. Android 14/15+ Auto-Start Notes",
            bullets = listOf(
                "Stock Android 14/15 restricts silent background camera starts from broadcasts.",
                "Reflection tries the starter activity when allowed, and reliably posts a high-priority 1-tap 'Start Recording' notification as fallback.",
                "You can also use the Dashcam Quick Settings tile or trigger com.reflection.dashcam.engine.StarterActivity from Samsung Modes & Routines / Tasker / MacroDroid.",
                "Exempt Reflection from battery optimization so Bluetooth/charging listeners stay responsive."
            )
        )
        GuideCard(
            title = "4. Storage Privacy",
            bullets = listOf(
                "Loop and Locked clips are stored in app-private external storage so Google Photos / OneDrive never auto-upload gigabytes of driving footage.",
                "Use the Export icon on any clip to copy it to Movies/ReflectionDashcam in your Gallery."
            )
        )
    }
}

@Composable
private fun GuideCard(title: String, bullets: List<String>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = SurfaceCard)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, color = AccentCyan, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            bullets.forEach { b ->
                Text("• $b", color = TextSecondary, fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
    }
}
