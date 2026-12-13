package com.linxyi.lsmusic.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.linxyi.lsmusic.R

@Composable
internal fun PendingListensAccountDialog(
    validation: ListenBrainzTokenValidationUiState,
    onResult: (ListenBrainzTokenValidationUiState, Boolean) -> Unit,
) {
    if (!validation.confirmPendingListens) return
    AlertDialog(
        onDismissRequest = { onResult(validation, false) },
        title = { Text(stringResource(R.string.listenbrainz_confirm_account_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                validation.message?.let { Text(it.resolve(LocalResources.current)) }
                Text(stringResource(R.string.listenbrainz_confirm_account_body))
            }
        },
        confirmButton = {
            TextButton(onClick = { onResult(validation, true) }) {
                Text(stringResource(R.string.listenbrainz_confirm_account_action))
            }
        },
        dismissButton = {
            TextButton(onClick = { onResult(validation, false) }) { Text(stringResource(R.string.cancel)) }
        },
    )
}
