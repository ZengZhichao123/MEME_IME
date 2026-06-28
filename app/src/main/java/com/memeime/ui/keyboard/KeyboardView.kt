package com.memeime.ui.keyboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.memeime.ui.keyboard.keys.AlphaKey
import com.memeime.ui.keyboard.keys.FunctionKey
import com.memeime.ui.keyboard.keys.FunctionKeyType

sealed class KeyDef {
    data class Alpha(val char: String) : KeyDef()
    data class Function(val type: FunctionKeyType) : KeyDef()
}

private val letterKeys = listOf(
    // Row 1: QWERTY
    listOf(
        KeyDef.Alpha("q"), KeyDef.Alpha("w"), KeyDef.Alpha("e"),
        KeyDef.Alpha("r"), KeyDef.Alpha("t"), KeyDef.Alpha("y"),
        KeyDef.Alpha("u"), KeyDef.Alpha("i"), KeyDef.Alpha("o"),
        KeyDef.Alpha("p"),
    ),
    // Row 2: ASDFG
    listOf(
        KeyDef.Alpha("a"), KeyDef.Alpha("s"), KeyDef.Alpha("d"),
        KeyDef.Alpha("f"), KeyDef.Alpha("g"), KeyDef.Alpha("h"),
        KeyDef.Alpha("j"), KeyDef.Alpha("k"), KeyDef.Alpha("l"),
    ),
    // Row 3: Shift + ZXCVB + Delete
    listOf(
        KeyDef.Function(FunctionKeyType.Shift),
        KeyDef.Alpha("z"), KeyDef.Alpha("x"), KeyDef.Alpha("c"),
        KeyDef.Alpha("v"), KeyDef.Alpha("b"), KeyDef.Alpha("n"),
        KeyDef.Alpha("m"),
        KeyDef.Function(FunctionKeyType.Delete),
    ),
    // Row 4: Number switch + Comma + Space + Period + Enter
    listOf(
        KeyDef.Function(FunctionKeyType.SwitchToNumbers),
        KeyDef.Function(FunctionKeyType.Comma),
        KeyDef.Function(FunctionKeyType.Space),
        KeyDef.Function(FunctionKeyType.Period),
        KeyDef.Function(FunctionKeyType.Enter),
    ),
)

private val numberKeys = listOf(
    // Row 1
    listOf(
        KeyDef.Alpha("1"), KeyDef.Alpha("2"), KeyDef.Alpha("3"),
        KeyDef.Alpha("4"), KeyDef.Alpha("5"), KeyDef.Alpha("6"),
        KeyDef.Alpha("7"), KeyDef.Alpha("8"), KeyDef.Alpha("9"),
        KeyDef.Alpha("0"),
    ),
    // Row 2
    listOf(
        KeyDef.Alpha("@"), KeyDef.Alpha("#"), KeyDef.Alpha("$"),
        KeyDef.Alpha("%"), KeyDef.Alpha("&"), KeyDef.Alpha("*"),
        KeyDef.Alpha("-"), KeyDef.Alpha("+"), KeyDef.Alpha("("),
        KeyDef.Alpha(")"),
    ),
    // Row 3
    listOf(
        KeyDef.Function(FunctionKeyType.Shift),
        KeyDef.Alpha("!"), KeyDef.Alpha("\""), KeyDef.Alpha("'"),
        KeyDef.Alpha(":"), KeyDef.Alpha(";"), KeyDef.Alpha("/"),
        KeyDef.Alpha("?"),
        KeyDef.Function(FunctionKeyType.Delete),
    ),
    // Row 4
    listOf(
        KeyDef.Function(FunctionKeyType.SwitchToLetters),
        KeyDef.Function(FunctionKeyType.Comma),
        KeyDef.Function(FunctionKeyType.Space),
        KeyDef.Function(FunctionKeyType.Period),
        KeyDef.Function(FunctionKeyType.Enter),
    ),
)

@Composable
fun KeyboardView(
    isShifted: Boolean,
    isNumberMode: Boolean,
    onKeyPress: (String) -> Unit,
    onFunctionKey: (FunctionKeyType) -> Unit,
    modifier: Modifier = Modifier,
) {
    val keys = if (isNumberMode) numberKeys else letterKeys

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MemeImeColors.keyboardBg)
            .padding(
                horizontal = MemeImeDimens.keyboardHorizontalPad,
            )
            .padding(bottom = MemeImeDimens.keyboardBottomPadding)
    ) {
        keys.forEach { rowKeys ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                rowKeys.forEach { keyDef ->
                    when (keyDef) {
                        is KeyDef.Alpha -> AlphaKey(
                            char = if (isShifted) keyDef.char.uppercase() else keyDef.char,
                            onPress = onKeyPress,
                            modifier = Modifier.weight(1f)
                        )
                        is KeyDef.Function -> FunctionKey(
                            type = keyDef.type,
                            isShifted = isShifted,
                            onPress = onFunctionKey,
                            modifier = when (keyDef.type) {
                                FunctionKeyType.Space -> Modifier.weight(4f)
                                FunctionKeyType.Shift,
                                FunctionKeyType.Delete,
                                FunctionKeyType.SwitchToNumbers,
                                FunctionKeyType.SwitchToLetters,
                                FunctionKeyType.Enter -> Modifier.weight(1.5f)
                                else -> Modifier.weight(1f)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun KeyboardViewLettersPreview() {
    KeyboardView(
        isShifted = false,
        isNumberMode = false,
        onKeyPress = {},
        onFunctionKey = {},
    )
}

@Preview
@Composable
private fun KeyboardViewNumbersPreview() {
    KeyboardView(
        isShifted = false,
        isNumberMode = true,
        onKeyPress = {},
        onFunctionKey = {},
    )
}
