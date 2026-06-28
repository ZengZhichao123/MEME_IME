package com.memeime.ime

import android.inputmethodservice.InputMethodService
import android.util.Log
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import com.memeime.ui.keyboard.KeyboardRoot
import com.memeime.ui.keyboard.KeyboardViewModel
import com.memeime.ui.keyboard.keys.FunctionKeyType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

class MemeInputMethodService : InputMethodService(), LifecycleOwner, SavedStateRegistryOwner {

    companion object {
        private const val TAG = "MemeIME"
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val lifecycleRegistry = LifecycleRegistry(this)
    private lateinit var keyboardViewModel: KeyboardViewModel

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry

    init {
        savedStateRegistryController.performRestore(null)
    }

    private var isShifted by mutableStateOf(false)
    private var isNumberMode by mutableStateOf(false)
    private var composeView: ComposeView? = null
    private var contentSet = false

    override fun onCreate() {
        Log.e(TAG, "=== onCreate ===")
        super.onCreate()
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
        val pinyinEngine = PinyinEngine(this)
        keyboardViewModel = KeyboardViewModel(pinyinEngine)
        Log.e(TAG, "onCreate done, dict_size=${pinyinEngine.getCandidates("wo").size}")
    }

    override fun onCreateInputView(): View {
        Log.e(TAG, "=== onCreateInputView called ===")
        lifecycleRegistry.currentState = Lifecycle.State.STARTED
        contentSet = false
        return ComposeView(this).also {
            composeView = it
            Log.e(TAG, "ComposeView created (content deferred to onWindowShown)")
        }
    }

    override fun onWindowShown() {
        super.onWindowShown()
        Log.e(TAG, "=== onWindowShown ===")
        setupCompose()
    }

    private fun setupCompose() {
        val cv = composeView ?: return
        if (contentSet) return

        val root = cv.rootView
        Log.e(TAG, "rootView = ${root.javaClass.simpleName}")

        // Set VTL/VTS owners on the IME window's root view
        // This is where Compose looks for them during recomposer creation
        val vtlId = resources.getIdentifier(
            "view_tree_lifecycle_owner", "id", packageName
        )
        if (vtlId != 0) {
            root.setTag(vtlId, this)
            Log.e(TAG, "VTL tag set on root, id=$vtlId")
        }
        val vtsId = resources.getIdentifier(
            "view_tree_saved_state_registry_owner", "id", packageName
        )
        if (vtsId != 0) {
            root.setTag(vtsId, this)
            Log.e(TAG, "VTS tag set on root, id=$vtsId")
        }

        cv.setViewCompositionStrategy(
            ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed
        )

        Log.e(TAG, "Calling setContent...")
        contentSet = true

        cv.setContent {
            Log.e(TAG, "Compose rendering!")
            KeyboardRoot(
                viewModel = keyboardViewModel,
                isShifted = isShifted,
                isNumberMode = isNumberMode,
                onKeyPress = { char ->
                    currentInputConnection?.let { ic ->
                        if (isNumberMode) {
                            ic.commitText(char, 1)
                        } else {
                            ic.setComposingText(
                                keyboardViewModel.composingText.value, 1
                            )
                            if (isShifted) {
                                isShifted = false
                            }
                        }
                    }
                },
                onFunctionKey = { type -> handleFunctionKey(type) },
                onCandidateClick = { word -> handleCandidateSelected(word) },
                onCandidateLongPress = { /* Phase 3 */ },
            )
        }
    }

    private fun handleFunctionKey(type: FunctionKeyType) {
        val ic = currentInputConnection
        when (type) {
            FunctionKeyType.Delete -> {
                if (keyboardViewModel.composingText.value.isNotEmpty()) {
                    keyboardViewModel.onDelete()
                    ic?.setComposingText(
                        keyboardViewModel.composingText.value, 1
                    )
                } else {
                    ic?.deleteSurroundingText(1, 0)
                }
                if (isShifted) {
                    isShifted = false
                }
            }
            FunctionKeyType.Space -> {
                val composing = keyboardViewModel.composingText.value
                keyboardViewModel.clearComposing()
                if (composing.isNotEmpty()) {
                    ic?.commitText("$composing ", 1)
                } else {
                    ic?.commitText(" ", 1)
                }
                if (isShifted) isShifted = false
            }
            FunctionKeyType.Enter -> {
                val composing = keyboardViewModel.composingText.value
                keyboardViewModel.clearComposing()
                if (composing.isNotEmpty()) {
                    ic?.commitText(composing, 1)
                } else {
                    ic?.commitText("\n", 1)
                }
                if (isShifted) isShifted = false
            }
            FunctionKeyType.Shift -> {
                isShifted = !isShifted
            }
            FunctionKeyType.SwitchToNumbers -> {
                isNumberMode = true
                isShifted = false
            }
            FunctionKeyType.SwitchToLetters -> {
                isNumberMode = false
                isShifted = false
            }
            FunctionKeyType.Comma -> {
                val composing = keyboardViewModel.composingText.value
                keyboardViewModel.clearComposing()
                if (composing.isNotEmpty()) {
                    ic?.commitText("$composing,", 1)
                } else {
                    ic?.commitText(",", 1)
                }
                if (isShifted) isShifted = false
            }
            FunctionKeyType.Period -> {
                val composing = keyboardViewModel.composingText.value
                keyboardViewModel.clearComposing()
                if (composing.isNotEmpty()) {
                    ic?.commitText("$composing.", 1)
                } else {
                    ic?.commitText(".", 1)
                }
                if (isShifted) isShifted = false
            }
        }
    }

    private fun handleCandidateSelected(word: String) {
        val ic = currentInputConnection
        // commitText replaces the composing span with the candidate word
        ic?.commitText(word, 1)
        keyboardViewModel.clearComposing()
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        Log.e(TAG, "onStartInputView restarting=$restarting")
        super.onStartInputView(info, restarting)
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        Log.e(TAG, "onFinishInputView finishing=$finishingInput")
        super.onFinishInputView(finishingInput)
        keyboardViewModel.clearComposing()
        isShifted = false
        isNumberMode = false
    }

    override fun onDestroy() {
        Log.e(TAG, "onDestroy")
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        super.onDestroy()
        serviceScope.cancel()
    }
}
