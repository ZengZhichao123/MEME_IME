package com.memeime.ui.keyboard

import android.view.inputmethod.InputConnection
import androidx.lifecycle.ViewModel
import com.memeime.ime.PinyinEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class KeyboardViewModel(
    private val pinyinEngine: PinyinEngine
) : ViewModel() {

    private val _composingText = MutableStateFlow("")
    val composingText: StateFlow<String> = _composingText.asStateFlow()

    private val _candidates = MutableStateFlow<List<String>>(emptyList())
    val candidates: StateFlow<List<String>> = _candidates.asStateFlow()

    fun onKeyPress(char: String) {
        if (char.length == 1 && char[0] in 'a'..'z') {
            _composingText.value += char
            updateCandidates()
        }
    }

    fun onDelete() {
        val current = _composingText.value
        if (current.isNotEmpty()) {
            _composingText.value = current.dropLast(1)
            updateCandidates()
        }
    }

    fun onCandidateSelected(word: String, inputConnection: InputConnection?) {
        inputConnection?.finishComposingText()
        inputConnection?.commitText(word, 1)
        clearComposing()
    }

    fun clearComposing() {
        _composingText.value = ""
        _candidates.value = emptyList()
    }

    private fun updateCandidates() {
        val text = _composingText.value
        if (text.isEmpty()) {
            _candidates.value = emptyList()
        } else {
            _candidates.value = pinyinEngine.getCandidates(text)
        }
    }
}
