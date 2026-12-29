package io.github.deanalvero.peace.internal

import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType

internal data class InputOptions(
    val keyboard: Int,
    val ime: Int,
    val flags: Int,
    val limit: Int,
    val filter: Int,
    val hintId: Int,
    val contentType: Int
) {
    val secure get() = keyboard == 7 || keyboard == 8
    val sensitive get() = secure || contentType != 0
    val singleLine get() = secure || flags and 1 != 0
    val commitOnDone get() = flags and 2 != 0

    fun autofillType(): ContentType? = when (contentType) {
        1 -> ContentType.PersonFullName
        2 -> ContentType.PersonFirstName
        3 -> ContentType.PersonLastName
        4 -> ContentType.EmailAddress
        5 -> ContentType.PhoneNumber
        6 -> ContentType.Username
        7 -> ContentType.Password
        8 -> ContentType.NewPassword
        9 -> ContentType.SmsOtpCode
        10 -> ContentType.PostalAddress
        11 -> ContentType.PostalCode
        12 -> ContentType.CreditCardNumber
        13 -> ContentType.CreditCardExpirationDate
        14 -> ContentType.CreditCardSecurityCode
        else -> null
    }

    fun filterInput(text: String): String {
        val accepted = text.filter { ch ->
            when {
                singleLine && (ch == '\r' || ch == '\n') -> false
                filter == 1 -> ch in '0'..'9'
                filter == 2 -> ch in '0'..'9' || ch in ".,-"
                filter == 3 -> ch.isLetterOrDigit()
                filter == 4 -> ch in '0'..'9' || ch in 'A'..'F' || ch in 'a'..'f'
                else -> true
            }
        }
        if (limit == 0 || accepted.length <= limit) return accepted
        val end = if (accepted[limit - 1].isHighSurrogate()) limit - 1 else limit
        return accepted.take(end)
    }

    fun keyboardOptions() = KeyboardOptions(
        capitalization = when {
            flags and 8 != 0 -> KeyboardCapitalization.Characters
            flags and 16 != 0 -> KeyboardCapitalization.Words
            flags and 32 != 0 -> KeyboardCapitalization.Sentences
            else -> KeyboardCapitalization.None
        },
        autoCorrectEnabled = !secure && flags and 4 != 0,
        keyboardType = when (keyboard) {
            2 -> KeyboardType.Ascii
            3 -> KeyboardType.Number
            4 -> KeyboardType.Phone
            5 -> KeyboardType.Uri
            6 -> KeyboardType.Email
            7 -> KeyboardType.Password
            8 -> KeyboardType.NumberPassword
            9 -> KeyboardType.Decimal
            else -> KeyboardType.Text
        },
        imeAction = when (ime) {
            0 -> ImeAction.None
            2 -> ImeAction.Go
            3 -> ImeAction.Search
            4 -> ImeAction.Send
            5 -> ImeAction.Previous
            6 -> ImeAction.Next
            7 -> ImeAction.Done
            else -> if (singleLine) ImeAction.Done else ImeAction.Default
        }
    )
}

internal fun Wire.inputOptions(): InputOptions {
    val fields = mutableMapOf<Int, Int>()
    repeat(count(short(), 7)) {
        val key = byte()
        if (key !in 1..7 || key in fields) fail("Invalid text input field $key")
        fields[key] = int()
    }
    fun field(key: Int) = fields[key] ?: 0
    if (field(4) < 0) fail("Negative input limit")
    return InputOptions(field(1), field(2), field(3), field(4), field(5), field(6), field(7))
}

@Composable
internal fun Renderer.Editor(id: Int, modifier: Modifier, style: TextStyle = TextStyle(color = Color.Black)) {
    val options = input?.input ?: return
    val text = player.text(id).orEmpty()
    val hint = options.hintId.takeIf { it != 0 }?.let(player::text)
    if (probe) {
        BasicText(if (options.secure) "" else text.ifEmpty { hint.orEmpty() }, modifier, style)
        return
    }
    val enabled = interactive && player.replay == null
    val state = remember(player, id, player.revision, enabled) { TextFieldState(text) }
    var focused by remember(state) { mutableStateOf(false) }
    LaunchedEffect(state, text) {
        if (state.text.toString() != text) state.setTextAndPlaceCursorAtEnd(text)
    }
    if (enabled && !options.commitOnDone) {
        LaunchedEffect(state) {
            snapshotFlow { state.text.toString() }.collect { value ->
                if (player.text(id).orEmpty() != value) player.write(id, value)
            }
        }
    }
    fun commit() {
        if (enabled && options.commitOnDone && text != state.text.toString()) player.write(id, state.text.toString())
    }
    val type = if (enabled) options.autofillType() else null
    val semantics = if (type == null) modifier else modifier.semantics { contentType = type }
    val field = semantics.onFocusChanged {
        if (focused && !it.isFocused) commit()
        focused = it.isFocused
    }
    val action = KeyboardActionHandler { performDefault ->
        commit()
        performDefault()
    }
    val transform = remember(options) {
        InputTransformation {
            val attempted = asCharSequence().toString()
            val filtered = options.filterInput(attempted)
            if (attempted != filtered) replace(0, length, filtered)
        }
    }
    val decoration = TextFieldDecorator { inner ->
        if (!hint.isNullOrEmpty() && state.text.isEmpty()) {
            BasicText(hint, style = style.copy(color = style.color.copy(alpha = 0.45f)), maxLines = 1)
        }
        inner()
    }
    val keyboard = remember(options) { options.keyboardOptions() }
    if (options.secure) {
        BasicSecureTextField(
            state = state,
            enabled = enabled,
            modifier = field,
            inputTransformation = transform,
            textStyle = style,
            keyboardOptions = keyboard,
            onKeyboardAction = action,
            cursorBrush = SolidColor(style.color),
            decorator = decoration
        )
    } else {
        BasicTextField(
            state = state,
            enabled = enabled,
            modifier = field,
            inputTransformation = transform,
            textStyle = style,
            keyboardOptions = keyboard,
            onKeyboardAction = action,
            lineLimits = if (options.singleLine) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(),
            cursorBrush = SolidColor(style.color),
            decorator = decoration
        )
    }
}
