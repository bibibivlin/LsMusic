package com.linxyi.lsmusic

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.provider.Settings
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.linxyi.lsmusic.backup.StorageStartup
import com.linxyi.lsmusic.playback.PlaybackNotificationIntent
import com.linxyi.lsmusic.playback.VolumeDirection
import com.linxyi.lsmusic.ui.AppDestination
import com.linxyi.lsmusic.ui.AppPreferencesStore
import com.linxyi.lsmusic.ui.ExitStatus
import com.linxyi.lsmusic.ui.LsMusicApp
import com.linxyi.lsmusic.ui.LsMusicViewModel
import com.linxyi.lsmusic.ui.galleryScreenKey
import com.linxyi.lsmusic.ui.hasMultipleGalleryScreens
import com.linxyi.lsmusic.ui.resolve
import com.linxyi.lsmusic.ui.resolvesToDarkTheme
import com.linxyi.lsmusic.ui.theme.LsMusicTheme

private const val STATE_PENDING_PLAYBACK = "pending_playback"

class MainActivity : ComponentActivity() {
    private val viewModel: LsMusicViewModel by viewModels()
    private var appliedDarkTheme = false
    private var initialized = false
    private var pendingPlaybackIntent = false
    private val handledVolumeKeys = mutableSetOf<Int>()
    private val displayManager by lazy { getSystemService(DisplayManager::class.java) }
    private val galleryDisplayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = updateGalleryScreen()
        override fun onDisplayRemoved(displayId: Int) = updateGalleryScreen()
        override fun onDisplayChanged(displayId: Int) = Unit
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingPlaybackIntent = savedInstanceState?.getBoolean(STATE_PENDING_PLAYBACK)
            ?: (intent?.action == PlaybackNotificationIntent.ACTION_OPEN_NOW_PLAYING)
        val startup = (application as LsMusicApplication).storageStartup
        if (startup.state.value != StorageStartup.Phase.READY) {
            setContent { StartupScreen(startup) }
        }
        lifecycleScope.launch {
            startup.state.first { it == StorageStartup.Phase.READY }
            if (!isFinishing) initializeApp()
        }
    }

    @SuppressLint("InlinedApi")
    private fun initializeApp() {
        val startupPreferences = AppPreferencesStore(this).load()
        appliedDarkTheme = resolvesToDarkTheme(
            mode = startupPreferences.themeMode,
            systemUsesDarkTheme = resources.configuration.usesDarkTheme,
        )
        val startupDynamicColor = startupPreferences.useDynamicColor
        val startupPresetPalette = startupPreferences.presetPalette
        setTheme(
            if (appliedDarkTheme) R.style.LsMusicPlatformThemeDark
            else R.style.LsMusicPlatformThemeLight,
        )
        initialized = true
        updateGalleryScreen()
        consumePlaybackIntent()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    val requestedDarkTheme = resolvesToDarkTheme(
                        mode = state.preferences.themeMode,
                        systemUsesDarkTheme = resources.configuration.usesDarkTheme,
                    )
                    if (requestedDarkTheme != appliedDarkTheme && !isFinishing) {
                        appliedDarkTheme = requestedDarkTheme
                        recreate()
                        return@collect
                    }
                    if (state.exitStatus == ExitStatus.COMPLETE && !isFinishing) {
                        state.exitWarning?.let {
                            Toast.makeText(this@MainActivity, it.resolve(this@MainActivity), Toast.LENGTH_LONG).show()
                        }
                        finishAndRemoveTask()
                    }
                }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                var lastToast: Toast? = null
                viewModel.queueAddedEvents.collect { count ->
                    lastToast?.cancel()
                    lastToast = Toast.makeText(
                        this@MainActivity,
                        resources.getQuantityString(R.plurals.tracks_added_to_queue, count, count),
                        Toast.LENGTH_SHORT,
                    ).also { it.show() }
                }
            }
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
            navigationBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
        )
        setContent {
            var hasLocalNetworkPermission by remember {
                mutableStateOf(
                    Build.VERSION.SDK_INT < 37 ||
                        checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED,
                )
            }
            var needsSettings by rememberSaveable { mutableStateOf(false) }
            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission(),
            ) {
                hasLocalNetworkPermission = viewModel.syncLocalNetworkAccess()
                needsSettings = !hasLocalNetworkPermission &&
                    !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_LOCAL_NETWORK)
            }
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                hasLocalNetworkPermission = viewModel.syncLocalNetworkAccess()
                if (hasLocalNetworkPermission) needsSettings = false
            }
            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission(),
            ) {}

            LaunchedEffect(hasLocalNetworkPermission) {
                if (
                    hasLocalNetworkPermission &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            if (hasLocalNetworkPermission) {
                LsMusicApp(viewModel)
            } else {
                LsMusicTheme(
                    darkTheme = appliedDarkTheme,
                    dynamicColor = startupDynamicColor,
                    presetPalette = startupPresetPalette,
                ) {
                    LocalNetworkPermissionScreen(needsSettings) {
                        if (needsSettings) {
                            try {
                                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri()))
                            } catch (_: ActivityNotFoundException) {
                                Toast.makeText(this, R.string.permission_settings_unavailable, Toast.LENGTH_LONG).show()
                                needsSettings = false
                            }
                        } else {
                            permissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        displayManager.registerDisplayListener(galleryDisplayListener, Handler(mainLooper))
        updateGalleryScreen()
    }

    override fun onStop() {
        displayManager.unregisterDisplayListener(galleryDisplayListener)
        if (initialized) viewModel.dismissPlaybackVolume()
        super.onStop()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val direction = when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> VolumeDirection.RAISE
            KeyEvent.KEYCODE_VOLUME_DOWN -> VolumeDirection.LOWER
            else -> return super.onKeyDown(keyCode, event)
        }
        if (event.repeatCount == 0) handledVolumeKeys.remove(keyCode)
        if (initialized && !event.isCanceled && hasWindowFocus() && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
            viewModel.adjustRemotePlaybackVolume(direction)
        ) {
            handledVolumeKeys.add(keyCode)
        }
        return keyCode in handledVolumeKeys || super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
        handledVolumeKeys.remove(keyCode) || super.onKeyUp(keyCode, event)

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateGalleryScreen()
    }

    private fun updateGalleryScreen() {
        if (!initialized) return
        val bounds = windowManager.maximumWindowMetrics.bounds
        viewModel.setGalleryScreen(
            screenKey = galleryScreenKey(bounds.width(), bounds.height()),
            hasMultipleScreens = hasMultipleGalleryScreens(),
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == PlaybackNotificationIntent.ACTION_OPEN_NOW_PLAYING) {
            pendingPlaybackIntent = true
            if (initialized) consumePlaybackIntent()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(STATE_PENDING_PLAYBACK, pendingPlaybackIntent)
        super.onSaveInstanceState(outState)
    }

    private fun consumePlaybackIntent() {
        if (pendingPlaybackIntent) {
            pendingPlaybackIntent = false
            viewModel.setDestination(AppDestination.NOW_PLAYING)
        }
    }
}

private val Configuration.usesDarkTheme: Boolean
    get() = uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

@Composable
private fun LocalNetworkPermissionScreen(needsSettings: Boolean, onRequestPermission: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
            Icon(
                Icons.Rounded.Devices,
                null,
                modifier = Modifier.padding(24.dp).size(48.dp),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Spacer(Modifier.height(24.dp))
        Text(stringResource(R.string.permission_title), style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        Text(
            stringResource(R.string.permission_body),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(28.dp))
        Button(onClick = onRequestPermission) {
            Text(stringResource(if (needsSettings) R.string.permission_open_app_settings else R.string.permission_allow_local_network))
        }
    }
}

@Composable
private fun StartupScreen(startup: StorageStartup) {
    val state by startup.state.collectAsState()
    LsMusicTheme {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (state == StorageStartup.Phase.FAILED) {
                Text(stringResource(R.string.storage_startup_failed), textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                Button(onClick = startup::retry) { Text(stringResource(R.string.retry)) }
            } else {
                CircularProgressIndicator()
            }
        }
    }
}
