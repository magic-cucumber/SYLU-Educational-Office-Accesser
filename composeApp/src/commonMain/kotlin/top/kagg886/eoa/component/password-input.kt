package top.kagg886.eoa.component

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType

/**
 * ================================================
 * Author:     iveou
 * Created on: 2026/12/10 16:59
 * ================================================
 */

@Composable
fun OutlinedSecureTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    keyboardOptions: KeyboardOptions = SecureTextFieldKeyboardOptions,
    onKeyboardAction: () -> Unit = {},
    passwordVisible: Boolean = false,
) {
    val state = rememberTextFieldState(value)
    val editedText = state.text.toString()
    var previousValue by remember { mutableStateOf(value) }
    var reportedText by remember { mutableStateOf(value) }
    val lastReportedText = reportedText

    // 给调用方一次重组来接受或转换编辑值，再同步最终的 value。
    SideEffect {
        when {
            previousValue != value -> {
                previousValue = value
                reportedText = value
                if (!state.text.contentEquals(value)) state.setTextAndPlaceCursorAtEnd(value)
            }
            !state.text.contentEquals(editedText) -> Unit
            editedText != lastReportedText -> {
                reportedText = editedText
                onValueChange(editedText)
            }
            editedText != value -> {
                reportedText = value
                state.setTextAndPlaceCursorAtEnd(value)
            }
        }
    }

    OutlinedSecureTextField(
        state = state,
        modifier = modifier,
        enabled = enabled,
        label = if (label == null) null else { { label() } },
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        supportingText = supportingText,
        isError = isError,
        textObfuscationMode = if (passwordVisible) TextObfuscationMode.Visible else TextObfuscationMode.System,
        keyboardOptions = SecureTextFieldKeyboardOptions.copy(
            capitalization = keyboardOptions.capitalization,
            keyboardType = SecureTextFieldKeyboardOptions.keyboardType,
            autoCorrectEnabled = SecureTextFieldKeyboardOptions.autoCorrectEnabled,
            imeAction = keyboardOptions.imeAction,
            platformImeOptions = keyboardOptions.platformImeOptions,
            showKeyboardOnFocus = keyboardOptions.showKeyboardOnFocus,
            hintLocales = keyboardOptions.hintLocales,
        ),
        onKeyboardAction = { performDefaultAction ->
            onKeyboardAction()
            performDefaultAction()
        },
    )
}

private val SecureTextFieldKeyboardOptions =
    KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password)
