package com.linxyi.lsmusic.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.linxyi.lsmusic.R

/** Keep the launchers registered across navigation and match each result to its original session. */
@Composable
internal fun rememberStartSystemAudioCast(viewModel: LsMusicViewModel, session: SystemAudioCastSession?): () -> Unit {
    val context = LocalContext.current
    var pendingId by rememberSaveable { mutableStateOf<String?>(null) }
    val projection = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        pendingId?.let { viewModel.authorizeSystemAudio(it, result.data.takeIf { result.resultCode == Activity.RESULT_OK }) }
        pendingId = null
    }
    fun requestProjection(id: String) {
        if (viewModel.uiState.value.systemAudioCast?.id != id) {
            pendingId = null
            return
        }
        try {
            val manager = context.getSystemService(MediaProjectionManager::class.java)
            val consent = if (Build.VERSION.SDK_INT >= 34) {
                manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
            } else manager.createScreenCaptureIntent()
            projection.launch(consent)
        } catch (_: RuntimeException) {
            pendingId = null
            viewModel.authorizeSystemAudio(id, null, permissionDenied = true)
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        pendingId?.let { id ->
            if (granted) requestProjection(id) else {
                pendingId = null
                viewModel.authorizeSystemAudio(id, null, permissionDenied = true)
            }
        }
    }
    LaunchedEffect(session?.id, session?.phase, pendingId) {
        if (session?.phase == SystemAudioCastPhase.CONSENT && pendingId == null) {
            pendingId = session.id
            if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                requestProjection(session.id)
            } else permission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    return { if (pendingId == null) viewModel.requestSystemAudioConsent() }
}

@Composable
internal fun SystemAudioCastControls(state: LsMusicUiState, onStart: () -> Unit, onStop: () -> Unit) {
    val phase = state.systemAudioCast?.phase
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = when (phase) {
                SystemAudioCastPhase.CONSENT -> stringResource(R.string.system_audio_awaiting_consent)
                SystemAudioCastPhase.CHECKING_FORMAT, SystemAudioCastPhase.PREPARING,
                SystemAudioCastPhase.CONNECTING -> stringResource(R.string.system_audio_connecting)
                SystemAudioCastPhase.CASTING -> stringResource(R.string.system_audio_casting, state.castRenderer?.name.orEmpty())
                null -> stringResource(when {
                    state.castRenderer == null -> R.string.system_audio_choose_renderer
                    state.preferences.systemAudioMutePhone -> R.string.system_audio_ready_muted
                    else -> R.string.system_audio_ready
                })
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        Button(
            onClick = if (phase == null) onStart else onStop,
            enabled = phase != null || state.castRenderer != null,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(if (phase == null) R.string.system_audio_start else R.string.system_audio_stop))
        }
    }
}

@Composable
internal fun SystemAudioScreen(
    state: LsMusicUiState,
    onSelectServer: (String) -> Unit,
    onSelectRenderer: (String) -> Unit,
    onSelectSystemAudio: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    bottomPadding: Dp,
) {
    val list = rememberLazyListState()
    LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize().protectTopEdge(list),
        contentPadding = PaddingValues(20.dp, LocalContentTopInset.current + 24.dp, 20.dp, bottomPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { Text(stringResource(R.string.system_audio), style = MaterialTheme.typography.headlineLarge) }
        item { DeviceStrip(state, onSelectServer, onSelectRenderer, onSelectSystemAudio) }
        item { SystemAudioCastControls(state, onStart, onStop) }
    }
}
