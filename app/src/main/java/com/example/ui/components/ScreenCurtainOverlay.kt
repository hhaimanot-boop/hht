package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brightness2
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R

/**
 * Pure OLED black battery-saving overlay for blind listeners.
 * Keeps audio playing while turning off almost every display pixel.
 * Double-tap anywhere or press Back to wake the screen.
 */
@Composable
fun ScreenCurtainOverlay(
    stationName: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onDismiss)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("screen_curtain_overlay")
            .semantics {
                contentDescription = "Screen curtain active, playing $stationName. Double tap anywhere or press back to wake screen."
                customActions = listOf(
                    CustomAccessibilityAction("Wake screen") {
                        onDismiss()
                        true
                    },
                )
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { onDismiss() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Brightness2,
                contentDescription = null,
                tint = Color(0xFF424242),
                modifier = Modifier.size(36.dp),
            )
            Text(
                text = stationName,
                style = MaterialTheme.typography.titleMedium,
                color = Color(0xFF5A5A5A),
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.curtain_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF3E3E3E),
                textAlign = TextAlign.Center,
            )
        }
    }
}
