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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import com.memeime.ui.keyboard.MemeImeColors
import com.memeime.ui.keyboard.MemeImeDimens

enum class FunctionKeyType {
    Delete,
    Space,
    Enter,
    Shift,
    SwitchToNumbers,
    SwitchToLetters,
    Comma,
    Period,
}

@Composable
fun FunctionKey(
    type: FunctionKeyType,
    modifier: Modifier = Modifier,
    onPress: (FunctionKeyType) -> Unit,
    isShifted: Boolean = false,
) {
    var isPressed by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.92f else 1.0f,
        animationSpec = if (isPressed)
            tween(80, easing = FastOutSlowInEasing)
        else
            spring(dampingRatio = 0.4f, stiffness = 400f),
        label = "fnKeyScale"
    )

    val bgColor by animateColorAsState(
        targetValue = when {
            type == FunctionKeyType.Shift && isShifted ->
                MemeImeColors.accent.copy(alpha = 0.4f)
            isPressed ->
                MemeImeColors.keyBgPressed
            else ->
                MemeImeColors.keyBgSpecial
        },
        animationSpec = tween(60),
        label = "fnKeyBgColor"
    )

    val icon: ImageVector? = when (type) {
        FunctionKeyType.Delete -> Icons.AutoMirrored.Filled.Backspace
        FunctionKeyType.Enter -> Icons.AutoMirrored.Filled.KeyboardReturn
        FunctionKeyType.Shift -> Icons.Filled.KeyboardArrowUp
        else -> null
    }

    val label: String? = when (type) {
        FunctionKeyType.Space -> "空格"
        FunctionKeyType.SwitchToNumbers -> "?123"
        FunctionKeyType.SwitchToLetters -> "ABC"
        FunctionKeyType.Comma -> ","
        FunctionKeyType.Period -> "."
        else -> null
    }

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
            .pointerInput(type) {
                detectTapGestures(
                    onPress = {
                        isPressed = true
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        tryAwaitRelease()
                        isPressed = false
                        onPress(type)
                    }
                )
            }
    ) {
        when {
            icon != null -> Icon(
                imageVector = icon,
                contentDescription = type.name,
                tint = MemeImeColors.keyText,
                modifier = Modifier.size(MemeImeDimens.functionKeyIconSize)
            )
            label != null -> Text(
                text = label,
                color = MemeImeColors.keyText,
                fontSize = MemeImeDimens.functionKeyFontSize,
                fontWeight = FontWeight.Normal
            )
        }
    }
}

@Preview
@Composable
private fun FunctionKeyDeletePreview() {
    FunctionKey(
        type = FunctionKeyType.Delete,
        onPress = {}
    )
}

@Preview
@Composable
private fun FunctionKeySpacePreview() {
    FunctionKey(
        type = FunctionKeyType.Space,
        onPress = {}
    )
}

@Preview
@Composable
private fun FunctionKeyShiftPreview() {
    FunctionKey(
        type = FunctionKeyType.Shift,
        isShifted = true,
        onPress = {}
    )
}
