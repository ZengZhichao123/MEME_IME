package com.memeime.ui.candidate

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.memeime.ui.keyboard.MemeImeColors
import com.memeime.ui.keyboard.MemeImeDimens

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CandidateBar(
    candidates: List<String>,
    onCandidateClick: (String) -> Unit,
    onCandidateLongPress: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier
            .height(MemeImeDimens.candidateBarHeight)
            .fillMaxWidth()
            .background(MemeImeColors.candidateBarBg),
        verticalAlignment = Alignment.CenterVertically,
        contentPadding = PaddingValues(horizontal = MemeImeDimens.candidateBarHorizontalPadding),
    ) {
        items(candidates.size) { index ->
            val word = candidates[index]
            Text(
                text = word,
                color = if (index == 0)
                    MemeImeColors.candidateHighlight
                else
                    MemeImeColors.candidateText,
                fontSize = MemeImeDimens.candidateFontSize,
                modifier = Modifier
                    .padding(horizontal = MemeImeDimens.candidateItemPadding)
                    .combinedClickable(
                        onClick = { onCandidateClick(word) },
                        onLongClick = { onCandidateLongPress(word) }
                    )
            )
            if (index != candidates.lastIndex) {
                Box(
                    modifier = Modifier
                        .height(MemeImeDimens.candidateDividerHeight)
                        .width(MemeImeDimens.candidateDividerWidth)
                        .background(MemeImeColors.divider)
                )
            }
        }
    }
}

@Preview
@Composable
private fun CandidateBarPreview() {
    CandidateBar(
        candidates = listOf("我们", "我", "喔", "握", "卧"),
        onCandidateClick = {},
        onCandidateLongPress = {},
    )
}

@Preview
@Composable
private fun CandidateBarEmptyPreview() {
    CandidateBar(
        candidates = emptyList(),
        onCandidateClick = {},
        onCandidateLongPress = {},
    )
}
