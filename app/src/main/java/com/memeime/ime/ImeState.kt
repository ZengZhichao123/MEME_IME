package com.memeime.ime

enum class KeyboardMode {
    Letters,
    Numbers,
}

data class ImeState(
    val keyboardMode: KeyboardMode = KeyboardMode.Letters,
    val isShifted: Boolean = false,
    val composingText: String = "",
    val candidates: List<String> = emptyList(),
)
