package com.nuvio.tv.ui.screens.settings

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.core.player.MpvConfigIssue
import com.nuvio.tv.core.player.MpvConfigStatus
import com.nuvio.tv.core.player.MpvConfigValidation
import com.nuvio.tv.core.player.MpvUserConfig
import com.nuvio.tv.core.player.MpvUserConfigStore
import com.nuvio.tv.ui.components.NuvioDialog
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun MpvConfigEditorDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    var text by remember { mutableStateOf(MpvUserConfigStore.readRaw(context)) }
    var restoreHint by remember { mutableStateOf(false) }
    var fieldFocused by remember { mutableStateOf(false) }
    val validation = remember(text) { MpvUserConfig.validate(text) }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    NuvioDialog(
        onDismiss = onDismiss,
        title = stringResource(R.string.mpv_config_title),
        subtitle = stringResource(R.string.mpv_config_subtitle),
        width = 840.dp,
        contentSpacing = NuvioTheme.spacing.sm
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(NuvioTheme.colors.BackgroundElevated)
                .border(
                    width = NuvioTheme.spacing.hairline,
                    color = if (fieldFocused) NuvioTheme.colors.Primary else NuvioTheme.colors.Border,
                    shape = RoundedCornerShape(10.dp)
                )
                .padding(horizontal = 14.dp, vertical = NuvioTheme.spacing.md)
        ) {
            BasicTextField(
                value = text,
                onValueChange = {
                    text = it
                    restoreHint = false
                },
                modifier = Modifier
                    .fillMaxSize()
                    .focusRequester(focusRequester)
                    .onFocusChanged { fieldFocused = it.isFocused }
                    .onKeyEvent { event ->
                        val native = event.nativeKeyEvent
                        native.action == KeyEvent.ACTION_DOWN &&
                            (native.keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                                native.keyCode == KeyEvent.KEYCODE_ENTER)
                    },
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = NuvioTheme.colors.TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                ),
                cursorBrush = SolidColor(NuvioTheme.colors.Primary),
                decorationBox = { innerTextField ->
                    if (text.isEmpty()) {
                        Text(
                            text = stringResource(R.string.mpv_config_placeholder),
                            style = MaterialTheme.typography.bodyMedium,
                            color = NuvioTheme.colors.TextTertiary
                        )
                    }
                    innerTextField()
                }
            )
        }

        MpvConfigProblems(validation = validation)

        if (restoreHint) {
            Text(
                text = stringResource(R.string.mpv_config_restore_hint),
                style = MaterialTheme.typography.labelMedium,
                color = NuvioTheme.colors.TextSecondary
            )
        }

        Row(modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = {
                    scope.launch {
                        val saved = withContext(Dispatchers.IO) {
                            MpvUserConfigStore.save(context, text)
                        }
                        if (!saved.hasErrors) onDismiss()
                    }
                },
                enabled = !validation.hasErrors,
                colors = ButtonDefaults.colors(
                    containerColor = NuvioTheme.colors.BackgroundCard,
                    contentColor = NuvioTheme.colors.TextPrimary
                )
            ) { Text(stringResource(R.string.action_save)) }
            Spacer(modifier = Modifier.width(NuvioTheme.spacing.sm))
            Button(
                onClick = {
                    text = ""
                    restoreHint = true
                },
                colors = ButtonDefaults.colors(
                    containerColor = NuvioTheme.colors.BackgroundElevated,
                    contentColor = NuvioTheme.colors.TextPrimary
                )
            ) { Text(stringResource(R.string.mpv_config_restore)) }
            Spacer(modifier = Modifier.width(NuvioTheme.spacing.sm))
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.colors(
                    containerColor = NuvioTheme.colors.BackgroundElevated,
                    contentColor = NuvioTheme.colors.TextPrimary
                )
            ) { Text(stringResource(R.string.action_cancel)) }
        }
    }
}

@Composable
private fun MpvConfigProblems(validation: MpvConfigValidation) {
    val problems = validation.lines.filter {
        it.status == MpvConfigStatus.ERROR || it.issue != null
    }
    if (problems.isEmpty()) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 64.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        problems.forEach { line ->
            val issue = line.issue ?: return@forEach
            Text(
                text = stringResource(
                    R.string.mpv_config_problem_line,
                    line.number,
                    stringResource(issue.descriptionRes())
                ),
                style = MaterialTheme.typography.labelMedium,
                color = if (line.status == MpvConfigStatus.ERROR) {
                    NuvioTheme.colors.Error
                } else {
                    NuvioTheme.colors.Warning
                }
            )
        }
    }
}

private fun MpvConfigIssue.descriptionRes(): Int = when (this) {
    MpvConfigIssue.INVALID_SYNTAX -> R.string.mpv_config_issue_syntax
    MpvConfigIssue.NOT_SUPPORTED -> R.string.mpv_config_issue_not_supported
    MpvConfigIssue.APP_MANAGED -> R.string.mpv_config_issue_app_managed
    MpvConfigIssue.BLOCKED -> R.string.mpv_config_issue_blocked
    MpvConfigIssue.INVALID_VALUE -> R.string.mpv_config_issue_invalid_value
    MpvConfigIssue.DUPLICATE_KEY -> R.string.mpv_config_issue_duplicate
    MpvConfigIssue.CACHE_DISABLED -> R.string.mpv_config_issue_cache_disabled
    MpvConfigIssue.CACHE_TOO_SMALL -> R.string.mpv_config_issue_cache_too_small
    MpvConfigIssue.CACHE_TOO_LARGE -> R.string.mpv_config_issue_cache_too_large
}
