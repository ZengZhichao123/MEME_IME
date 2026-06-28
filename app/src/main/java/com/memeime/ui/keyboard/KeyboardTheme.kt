package com.memeime.ui.keyboard

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object MemeImeColors {
    val keyboardBg = Color(0xCC1A1A2E)
    val keyBg = Color(0x33FFFFFF)
    val keyBgPressed = Color(0x55FFFFFF)
    val keyBgSpecial = Color(0x22FFFFFF)
    val cardBg = Color(0xDD1E1E3F)
    val candidateBarBg = Color(0xBB12122A)

    val keyText = Color(0xFFE8E8E8)
    val keyTextSecondary = Color(0xFF9999AA)
    val candidateText = Color(0xFFFFFFFF)
    val candidateHighlight = Color(0xFF6C63FF)

    val accent = Color(0xFF6C63FF)
    val accentSecondary = Color(0xFFFF6584)
    val success = Color(0xFF43E97B)

    val divider = Color(0x22FFFFFF)
    val keyStroke = Color(0x15FFFFFF)
}

object MemeImeDimens {
    val keyHeight = 46.dp
    val keyCornerRadius = 10.dp
    val keyHorizontalPadding = 3.dp
    val keyVerticalPadding = 5.dp
    val keyboardHorizontalPad = 4.dp
    val keyboardBottomPadding = 20.dp

    val candidateBarHeight = 40.dp
    val candidateFontSize = 16.sp
    val candidateItemPadding = 12.dp
    val candidateBarHorizontalPadding = 8.dp
    val candidateDividerHeight = 18.dp
    val candidateDividerWidth = 1.dp

    val keyFontSize = 17.sp
    val functionKeyFontSize = 14.sp
    val functionKeyIconSize = 24.dp

    val memeBarHeight = 88.dp
    val memeCardWidth = 80.dp
    val memeCardHeight = 72.dp
    val memeCardCorner = 12.dp
    val memeBarPadding = 8.dp

    val slangCardCorner = 20.dp
    val slangCardPadding = 20.dp
    val slangSectionSpacing = 14.dp
}
