package com.aptv.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.cast.MediaRouteButton
import androidx.media3.common.util.UnstableApi
import com.aptv.app.CastRuntime

object AptvColors {
    val Background = Color(0xFF070B16)
    val BackgroundAlt = Color(0xFF0D1424)
    val Card = Color(0xFF121D32)
    val CardHigh = Color(0xFF1B2A47)
    val Blue = Color(0xFF1685FF)
    val BlueLight = Color(0xFF00B7FF)
    val Turquoise = Color(0xFF19D4C5)
    val TextMain = Color(0xFFFFFFFF)
    val TextMuted = Color(0xFF9AA8BB)
}

@Composable
fun AptvLogo(modifier: Modifier = Modifier, logoSize: Dp = 36.dp) {
    Canvas(modifier = modifier.size(logoSize)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.18f, h * 0.10f)
            lineTo(w * 0.92f, h * 0.50f)
            lineTo(w * 0.18f, h * 0.90f)
            close()
        }
        drawPath(
            path = path,
            brush = Brush.linearGradient(
                listOf(AptvColors.BlueLight, AptvColors.Blue, AptvColors.Turquoise)
            )
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
fun AptvTopBar(
    items: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    tvMode: Boolean = false
 ) {
    val initialFocusRequester = remember { FocusRequester() }
    LaunchedEffect(tvMode) {
        if (tvMode) withFrameNanos { initialFocusRequester.requestFocus() }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(AptvColors.BackgroundAlt, AptvColors.Background)
                )
            )
            .padding(horizontal = if (tvMode) 30.dp else 18.dp, vertical = if (tvMode) 16.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AptvLogo(logoSize = if (tvMode) 46.dp else 34.dp)
        Spacer(Modifier.width(10.dp))
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = AptvColors.TextMain)) { append("AP") }
                withStyle(SpanStyle(color = AptvColors.Blue)) { append("TV") }
            },
            fontSize = if (tvMode) 29.sp else 22.sp,
            fontWeight = FontWeight.Black
        )
        Spacer(Modifier.width(18.dp))
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { index, label ->
                AptvNavItem(
                    label = label,
                    selected = index == selected,
                    onClick = { onSelect(index) },
                    tvMode = tvMode,
                    focusRequester = if (tvMode && index == 0) initialFocusRequester else null
                )
            }
        }
        if (!tvMode && CastRuntime.isInitialized) {
            Spacer(Modifier.width(8.dp))
            MediaRouteButton(modifier = Modifier.size(40.dp))
        }
    }
}

@Composable
private fun AptvNavItem(label: String, selected: Boolean, onClick: () -> Unit, tvMode: Boolean, focusRequester: FocusRequester?) {
    var focused by remember { mutableStateOf(false) }
    val background by animateColorAsState(
        targetValue = when {
            selected -> AptvColors.Blue
            focused -> AptvColors.CardHigh
            else -> Color.Transparent
        },
        label = "navBackground"
    )
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(background)
            .border(
                width = if (focused) 2.dp else 0.dp,
                color = if (focused) AptvColors.Turquoise else Color.Transparent,
                shape = shape
            )
            .onFocusChanged { focused = it.isFocused }
            .semantics { contentDescription = label; role = Role.Button; stateDescription = if (selected) "Selected" else "Not selected" }
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .graphicsLayer {
                val scale = if (focused && tvMode) 1.06f else 1f
                scaleX = scale
                scaleY = scale
            }
            .clickable(onClick = onClick)
            .padding(horizontal = if (tvMode) 18.dp else 14.dp, vertical = if (tvMode) 13.dp else 9.dp)
    ) {
        Text(
            text = label,
            color = if (selected) AptvColors.TextMain else AptvColors.TextMuted,
            fontSize = if (tvMode) 17.sp else 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}
