package com.memeime.ui.keyboard

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.memeime.ui.candidate.CandidateBar
import com.memeime.ui.keyboard.keys.FunctionKeyType

@Composable
fun KeyboardRoot(
    viewModel: KeyboardViewModel,
    isShifted: Boolean,
    isNumberMode: Boolean,
    onKeyPress: (String) -> Unit,
    onFunctionKey: (FunctionKeyType) -> Unit,
    onCandidateClick: (String) -> Unit,
    onCandidateLongPress: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val candidates by viewModel.candidates.collectAsState()

    Column(
        modifier = modifier.fillMaxWidth()
    ) {
        CandidateBar(
            candidates = candidates,
            onCandidateClick = onCandidateClick,
            onCandidateLongPress = onCandidateLongPress,
        )

        KeyboardView(
            isShifted = isShifted,
            isNumberMode = isNumberMode,
            onKeyPress = {
                viewModel.onKeyPress(it)
                onKeyPress(it)
            },
            onFunctionKey = onFunctionKey,
        )
    }
}
