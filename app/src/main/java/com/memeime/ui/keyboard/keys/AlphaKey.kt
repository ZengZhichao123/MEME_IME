package com.memeime.ui.keyboard.keys

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import com.memeime.ui.keyboard.MemeImeColors
import com.memeime.ui.keyboard.MemeImeDimens

@Composable
fun AlphaKey(
    char: String,
    modifier: Modifier = Modifier,
    onPress: (String) -> Unit,
) {
    var isPressed by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.92f else 1.0f,
        animationSpec = if (isPressed)
            tween(80, easing = FastOutSlowInEasing)
        else
            spring(dampingRatio = 0.4f, stiffness = 400f),
        label = "keyScale"
    )

    val bgColor by animateColorAsState(
        targetValue = if (isPressed) MemeImeColors.keyBgPressed else MemeImeColors.keyBg,
        animationSpec = tween(60),
        label = "keyBgColor"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(MemeImeDimens.keyHeight)
            .padding(
                horizontal = MemeImeDimens.keyHorizontalPadding,
                vertical = MemeImeDimens.keyVerticalPadding
            )
            .scale(scale)
            .clip(RoundedCornerShape(MemeImeDimens.keyCornerRadius))
            .background(bgColor)
            .pointerInput(char) {
                detectTapGestures(
                    onPress = {
                        isPressed = true
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        tryAwaitRelease()
                        isPressed = false
                        onPress(char)
                    }
                )
            }
    ) {
        Text(
            text = char,
            color = MemeImeColors.keyText,
            fontSize = MemeImeDimens.keyFontSize,
            fontWeight = FontWeight.Normal
        )
    }
}

@Preview
@Composable
private fun AlphaKeyPreview() {
    AlphaKey(
        char = "A",
        onPress = {}
    )
}
