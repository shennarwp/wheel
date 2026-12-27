package com.shennarwp.wheel.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.ui.theme.WheelIcons

/** Takes the place of the title while searching. */
@Composable
internal fun SearchBar(
    label: String,
    placeholder: String,
    text: String,
    onText: (String) -> Unit,
    onClose: () -> Unit,
    takesFocus: Boolean,
    onFocused: () -> Unit,
    isScrolling: Boolean,
) {
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    BackHandler(onBack = onClose)
    LaunchedEffect(Unit) {
        if (takesFocus) focus.requestFocus()
        onFocused()
    }
    // The keyboard would cover the list.
    LaunchedEffect(isScrolling) { if (isScrolling) focusManager.clearFocus() }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        WheelTextField(
            label,
            text,
            onText,
            Modifier.weight(1f).focusRequester(focus),
            placeholder = placeholder,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
            showsLabel = false,
        )
        IconKeyTray { IconKey(WheelIcons.Close, "Close search", onClose) }
    }
}
