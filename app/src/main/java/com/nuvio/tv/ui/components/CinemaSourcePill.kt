package com.nuvio.tv.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nuvio.tv.ui.screens.home.cinema.CinemaPill
import com.nuvio.tv.ui.theme.CinemaTokens

@Composable
internal fun SourcePill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    inset: Dp = 13.dp,
    content: @Composable (ink: Color) -> Unit
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val pressed by source.collectIsPressedAsState()
    CinemaPill(
        highlighted = focused,
        pressed = pressed,
        fill = if (selected) Color.White.copy(alpha = 0.26f) else CinemaTokens.GlassControl,
        modifier = modifier
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = inset),
        content = content
    )
}
