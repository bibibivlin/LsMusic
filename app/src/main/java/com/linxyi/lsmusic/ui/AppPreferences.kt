package com.linxyi.lsmusic.ui

import android.content.Context
import android.content.SharedPreferences
import com.linxyi.lsmusic.dlna.DlnaDevice
import com.linxyi.lsmusic.dlna.DlnaDeviceKind
import com.linxyi.lsmusic.lyrics.LyricsProviderId
import com.linxyi.lsmusic.lyrics.LyricsTranslationMode
import com.linxyi.lsmusic.lyrics.normalizedProviderOrder
import com.linxyi.lsmusic.playback.cast.SystemAudioFormat
import java.util.Locale

enum class GallerySize(val minCellSize: Int) {
    COMPACT(96),
    STANDARD(160),
    LARGE(216),
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

internal fun resolvesToDarkTheme(mode: ThemeMode, systemUsesDarkTheme: Boolean): Boolean = when (mode) {
    ThemeMode.SYSTEM -> systemUsesDarkTheme
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

enum class PresetPalette(
    val seedArgb: Long,
) {
    MIST(0xFF5F7C74),
    VIOLET(0xFF6750A4),
    ROSE(0xFFB3265E),
    ORANGE(0xFF8B5000),
    GREEN(0xFF386A20),
    TEAL(0xFF006B5F),
    BLUE(0xFF005FAF),
}

data class AppPreferences(
    // Retained as the default for screens without an override, including older backups.
    val gallerySize: GallerySize = GallerySize.STANDARD,
    val gallerySizesByScreen: Map<String, GallerySize> = emptyMap(),
    val useGridByDefault: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val useDynamicColor: Boolean = true,
    val presetPalette: PresetPalette = PresetPalette.MIST,
    val enqueueWhilePlaying: Boolean = false,
    val miniPlayerEnabled: Boolean = true,
    val clearQueueOnPlay: Boolean = true,
    val volumeControlEnabled: Boolean = false,
    val systemAudioEnabled: Boolean = false,
    val systemAudioSourceSelected: Boolean = false,
    val systemAudioFormat: SystemAudioFormat = SystemAudioFormat.LPCM,
    val systemAudioMutePhone: Boolean = false,
    val systemAudioLowLatency: Boolean = true,
    val sleepTimerMinutes: Int = 30,
    val sleepTimerFinishTrack: Boolean = false,
    val lyricsEnabled: Boolean = false,
    val lyricsProviderOrder: List<LyricsProviderId> = LyricsProviderId.entries,
    val lyricsTranslationMode: LyricsTranslationMode = LyricsTranslationMode.ORIGINAL,
    val lyricsSourceVisible: Boolean = true,
    val lyricsEffectsEnabled: Boolean = true,
    val lyricsFontSizeSp: Int = 28,
    val listenBrainzEnabled: Boolean = false,
    val listenBrainzToken: String = "",
    val listenBrainzMinimumSeconds: Int = 240,
    val listenBrainzMinimumPercent: Int = 50,
) {
    fun gallerySizeForScreen(screenKey: String?): GallerySize = gallerySizesByScreen[screenKey] ?: gallerySize

    fun withGallerySizeForScreen(screenKey: String, size: GallerySize): AppPreferences =
        copy(gallerySizesByScreen = gallerySizesByScreen + (screenKey to size))
}

/**
 * Use the activity's maximum window bounds in pixels, before insets, rather than its
 * current window size or density. Rotation and split-screen must share a preference;
 * foldable panels can share a display ID while having different full-screen bounds.
 */
internal fun galleryScreenKey(widthPixels: Int, heightPixels: Int): String {
    require(widthPixels > 0 && heightPixels > 0)
    return "${minOf(widthPixels, heightPixels)}x${maxOf(widthPixels, heightPixels)}"
}

internal const val GALLERY_SIZE_BY_SCREEN_PREFIX = "gallery_size_by_screen_"

internal fun readScreenGallerySizes(values: Map<String, *>): Map<String, GallerySize> =
    values.entries.mapNotNull { (key, value) ->
        if (!key.startsWith(GALLERY_SIZE_BY_SCREEN_PREFIX)) return@mapNotNull null
        val screenKey = key.removePrefix(GALLERY_SIZE_BY_SCREEN_PREFIX).takeIf { it.isNotBlank() }
            ?: return@mapNotNull null
        val size = GallerySize.entries.firstOrNull { it.name == value } ?: return@mapNotNull null
        screenKey to size
    }.toMap()

internal fun parseLyricsProviderOrder(value: String?): List<LyricsProviderId> = normalizedProviderOrder(
    value?.split(',')
        ?.mapNotNull { name -> LyricsProviderId.entries.firstOrNull { it.name == name } }
        .orEmpty(),
)

internal fun normalizedLyricsFontSizeSp(value: Int): Int = value.coerceIn(18, 40).let { it - it % 2 }

internal class ServerAlbumSortPreferences(
    private val readValue: (String) -> String?,
    private val writeValue: (String, String) -> Unit,
) {
    fun load(serverId: String?): AlbumSort {
        val key = preferenceKey(serverId) ?: return AlbumSort.SERVER_DEFAULT
        val storedValue = readValue(key) ?: return AlbumSort.SERVER_DEFAULT
        return AlbumSort.entries.firstOrNull { it.name == storedValue } ?: AlbumSort.SERVER_DEFAULT
    }

    fun save(serverId: String?, sort: AlbumSort) {
        val key = preferenceKey(serverId) ?: return
        writeValue(key, sort.name)
    }

    private fun preferenceKey(serverId: String?): String? = serverId
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?.lowercase(Locale.ROOT)
        ?.let { "$KEY_PREFIX$it" }

    private companion object {
        const val KEY_PREFIX = "album_sort_by_server_"
    }
}

class AppPreferencesStore(context: Context) {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    private val secrets = context.getSharedPreferences(SECRETS_NAME, Context.MODE_PRIVATE)
    private val serverAlbumSortPreferences = ServerAlbumSortPreferences(
        readValue = { key -> preferences.getString(key, null) },
        writeValue = { key, value -> preferences.edit().putString(key, value).apply() },
    )

    fun load(): AppPreferences = readPreferences(preferences.all, secrets.all)

    internal fun backupPreferences(): Map<String, Any> = preferences.all.mapValues { requireNotNull(it.value) }

    internal fun backupSecrets(): Map<String, Any> = secrets.all.mapValues { requireNotNull(it.value) }

    internal fun validateBackup(values: Map<String, Any>, secretValues: Map<String, Any>?) {
        require(KEY_LISTENBRAINZ_TOKEN !in values)
        readPreferences(values, secretValues.orEmpty())
        listOf(
            KEY_LAST_SERVER_ID, KEY_LAST_SERVER_NAME, KEY_LAST_SERVER_MANUFACTURER, KEY_LAST_SERVER_MODEL,
            KEY_LAST_RENDERER_ID, KEY_LAST_RENDERER_NAME, KEY_LAST_RENDERER_MANUFACTURER, KEY_LAST_RENDERER_MODEL,
        ).forEach { key -> require(key !in values || values[key] is String) }
        values.filterKeys { it.startsWith("album_sort_by_server_") }.values.forEach { require(it is String) }
        values.filterKeys { it.startsWith(GALLERY_SIZE_BY_SCREEN_PREFIX) }.values.forEach { require(it is String) }
    }

    internal fun tokenFromBackup(secretValues: Map<String, Any>?): String =
        secretValues?.get(KEY_LISTENBRAINZ_TOKEN) as? String ?: ""

    /** All ordinary keys participate automatically, including per-server and future settings. */
    internal fun replaceFromBackup(values: Map<String, Any>, secretValues: Map<String, Any>?) {
        validateBackup(values, secretValues)
        preferences.replaceValues(values)
        if (secretValues != null) secrets.replaceValues(secretValues)
    }

    private fun SharedPreferences.replaceValues(values: Map<String, Any>) {
        val editor = edit().clear()
        values.forEach { (key, value) ->
            when (value) {
                is String -> editor.putString(key, value)
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Float -> editor.putFloat(key, value)
                is Set<*> -> editor.putStringSet(key, value.map { it as String }.toSet())
                else -> error("Unsupported preference type")
            }
        }
        check(editor.commit()) { "Unable to save preferences" }
    }

    private fun readPreferences(preferences: Map<String, *>, secrets: Map<String, *>): AppPreferences = AppPreferences(
        gallerySize = preferences.enumValue(KEY_GALLERY_SIZE, GallerySize.STANDARD),
        gallerySizesByScreen = readScreenGallerySizes(preferences),
        useGridByDefault = preferences.getBoolean(KEY_GRID_DEFAULT, true),
        themeMode = preferences.enumValue(KEY_THEME_MODE, ThemeMode.SYSTEM),
        useDynamicColor = preferences.getBoolean(KEY_DYNAMIC_COLOR, true),
        presetPalette = preferences.enumValue(KEY_PRESET_PALETTE, PresetPalette.MIST),
        enqueueWhilePlaying = preferences.getBoolean(KEY_ENQUEUE_WHILE_PLAYING, false),
        miniPlayerEnabled = preferences.getBoolean(KEY_MINI_PLAYER_ENABLED, true),
        clearQueueOnPlay = preferences.getBoolean(KEY_CLEAR_QUEUE_ON_PLAY, true),
        volumeControlEnabled = preferences.getBoolean(KEY_VOLUME_CONTROL_ENABLED, false),
        systemAudioEnabled = preferences.getBoolean(KEY_SYSTEM_AUDIO_ENABLED, false),
        systemAudioSourceSelected = preferences.getBoolean(KEY_SYSTEM_AUDIO_SOURCE, false),
        systemAudioFormat = preferences.enumValue(KEY_SYSTEM_AUDIO_FORMAT, SystemAudioFormat.LPCM),
        systemAudioMutePhone = preferences.getBoolean(KEY_SYSTEM_AUDIO_MUTE_PHONE, false),
        systemAudioLowLatency = preferences.getBoolean(KEY_SYSTEM_AUDIO_LOW_LATENCY, true),
        sleepTimerMinutes = preferences.getInt(KEY_SLEEP_TIMER_MINUTES, 30).coerceIn(1, 180),
        sleepTimerFinishTrack = preferences.getBoolean(KEY_SLEEP_TIMER_FINISH_TRACK, false),
        lyricsEnabled = preferences.getBoolean(KEY_LYRICS_ENABLED, false),
        lyricsProviderOrder = parseLyricsProviderOrder(preferences.getString(KEY_LYRICS_PROVIDER_ORDER, null)),
        lyricsTranslationMode = preferences.enumValue(
            KEY_LYRICS_TRANSLATION_MODE,
            LyricsTranslationMode.ORIGINAL,
        ),
        lyricsSourceVisible = preferences.getBoolean(KEY_LYRICS_SOURCE_VISIBLE, true),
        lyricsEffectsEnabled = preferences.getBoolean(KEY_LYRICS_EFFECTS_ENABLED, true),
        lyricsFontSizeSp = normalizedLyricsFontSizeSp(preferences.getInt(KEY_LYRICS_FONT_SIZE_SP, 28)),
        listenBrainzEnabled = preferences.getBoolean(KEY_LISTENBRAINZ_ENABLED, false),
        listenBrainzToken = secrets.getString(KEY_LISTENBRAINZ_TOKEN, "").orEmpty(),
        listenBrainzMinimumSeconds = preferences.getInt(KEY_LISTENBRAINZ_MINIMUM_SECONDS, 240)
            .coerceIn(30, 600),
        listenBrainzMinimumPercent = preferences.getInt(KEY_LISTENBRAINZ_MINIMUM_PERCENT, 50)
            .coerceIn(10, 100),
    )

    fun lastServer(): DlnaDevice? = loadLastDevice(
        idKey = KEY_LAST_SERVER_ID,
        nameKey = KEY_LAST_SERVER_NAME,
        manufacturerKey = KEY_LAST_SERVER_MANUFACTURER,
        modelKey = KEY_LAST_SERVER_MODEL,
        kind = DlnaDeviceKind.MEDIA_SERVER,
    )

    fun lastRenderer(): DlnaDevice? = loadLastDevice(
        idKey = KEY_LAST_RENDERER_ID,
        nameKey = KEY_LAST_RENDERER_NAME,
        manufacturerKey = KEY_LAST_RENDERER_MANUFACTURER,
        modelKey = KEY_LAST_RENDERER_MODEL,
        kind = DlnaDeviceKind.MEDIA_RENDERER,
    )

    fun saveLastServer(device: DlnaDevice) = saveLastDevice(
        device = device,
        idKey = KEY_LAST_SERVER_ID,
        nameKey = KEY_LAST_SERVER_NAME,
        manufacturerKey = KEY_LAST_SERVER_MANUFACTURER,
        modelKey = KEY_LAST_SERVER_MODEL,
    )

    fun saveLastRenderer(device: DlnaDevice) = saveLastDevice(
        device = device,
        idKey = KEY_LAST_RENDERER_ID,
        nameKey = KEY_LAST_RENDERER_NAME,
        manufacturerKey = KEY_LAST_RENDERER_MANUFACTURER,
        modelKey = KEY_LAST_RENDERER_MODEL,
    )

    fun albumSort(serverId: String?): AlbumSort = serverAlbumSortPreferences.load(serverId)

    fun saveAlbumSort(serverId: String?, sort: AlbumSort) = serverAlbumSortPreferences.save(serverId, sort)

    fun save(value: AppPreferences) {
        preferences.edit()
            .apply {
                preferences.all.keys.filter { it.startsWith(GALLERY_SIZE_BY_SCREEN_PREFIX) }.forEach { remove(it) }
                value.gallerySizesByScreen.forEach { (screenKey, size) ->
                    putString("$GALLERY_SIZE_BY_SCREEN_PREFIX$screenKey", size.name)
                }
            }
            .putString(KEY_GALLERY_SIZE, value.gallerySize.name)
            .putBoolean(KEY_GRID_DEFAULT, value.useGridByDefault)
            .putString(KEY_THEME_MODE, value.themeMode.name)
            .putBoolean(KEY_DYNAMIC_COLOR, value.useDynamicColor)
            .putString(KEY_PRESET_PALETTE, value.presetPalette.name)
            .putBoolean(KEY_ENQUEUE_WHILE_PLAYING, value.enqueueWhilePlaying)
            .putBoolean(KEY_MINI_PLAYER_ENABLED, value.miniPlayerEnabled)
            .putBoolean(KEY_CLEAR_QUEUE_ON_PLAY, value.clearQueueOnPlay)
            .putBoolean(KEY_VOLUME_CONTROL_ENABLED, value.volumeControlEnabled)
            .putBoolean(KEY_SYSTEM_AUDIO_ENABLED, value.systemAudioEnabled)
            .putBoolean(KEY_SYSTEM_AUDIO_SOURCE, value.systemAudioSourceSelected)
            .putString(KEY_SYSTEM_AUDIO_FORMAT, value.systemAudioFormat.name)
            .putBoolean(KEY_SYSTEM_AUDIO_MUTE_PHONE, value.systemAudioMutePhone)
            .putBoolean(KEY_SYSTEM_AUDIO_LOW_LATENCY, value.systemAudioLowLatency)
            .putInt(KEY_SLEEP_TIMER_MINUTES, value.sleepTimerMinutes.coerceIn(1, 180))
            .putBoolean(KEY_SLEEP_TIMER_FINISH_TRACK, value.sleepTimerFinishTrack)
            .putBoolean(KEY_LYRICS_ENABLED, value.lyricsEnabled)
            .putString(
                KEY_LYRICS_PROVIDER_ORDER,
                normalizedProviderOrder(value.lyricsProviderOrder).joinToString(",", transform = LyricsProviderId::name),
            )
            .putString(KEY_LYRICS_TRANSLATION_MODE, value.lyricsTranslationMode.name)
            .putBoolean(KEY_LYRICS_SOURCE_VISIBLE, value.lyricsSourceVisible)
            .putBoolean(KEY_LYRICS_EFFECTS_ENABLED, value.lyricsEffectsEnabled)
            .putInt(KEY_LYRICS_FONT_SIZE_SP, normalizedLyricsFontSizeSp(value.lyricsFontSizeSp))
            .putBoolean(KEY_LISTENBRAINZ_ENABLED, value.listenBrainzEnabled)
            .putInt(KEY_LISTENBRAINZ_MINIMUM_SECONDS, value.listenBrainzMinimumSeconds)
            .putInt(KEY_LISTENBRAINZ_MINIMUM_PERCENT, value.listenBrainzMinimumPercent)
            .apply()
        secrets.edit().putString(KEY_LISTENBRAINZ_TOKEN, value.listenBrainzToken).apply()
    }

    private fun Map<String, *>.getString(key: String, default: String?): String? =
        if (containsKey(key)) get(key) as String else default

    private fun Map<String, *>.getBoolean(key: String, default: Boolean): Boolean =
        if (containsKey(key)) get(key) as Boolean else default

    private fun Map<String, *>.getInt(key: String, default: Int): Int =
        if (containsKey(key)) get(key) as Int else default

    private inline fun <reified T : Enum<T>> Map<String, *>.enumValue(
        key: String,
        default: T,
    ): T = getString(key, null)?.let { value -> enumValues<T>().firstOrNull { it.name == value } } ?: default

    private fun loadLastDevice(
        idKey: String,
        nameKey: String,
        manufacturerKey: String,
        modelKey: String,
        kind: DlnaDeviceKind,
    ): DlnaDevice? {
        val id = preferences.getString(idKey, null)?.takeIf { it.isNotBlank() } ?: return null
        return DlnaDevice(
            id = id,
            name = preferences.getString(nameKey, "").orEmpty(),
            manufacturer = preferences.getString(manufacturerKey, "").orEmpty(),
            model = preferences.getString(modelKey, "").orEmpty(),
            kind = kind,
        )
    }

    private fun saveLastDevice(
        device: DlnaDevice,
        idKey: String,
        nameKey: String,
        manufacturerKey: String,
        modelKey: String,
    ) {
        preferences.edit()
            .putString(idKey, device.id)
            .putString(nameKey, device.name)
            .putString(manufacturerKey, device.manufacturer)
            .putString(modelKey, device.model)
            .apply()
    }

    internal companion object {
        const val KEY_ENQUEUE_WHILE_PLAYING = "enqueue_while_playing"
        const val KEY_MINI_PLAYER_ENABLED = "mini_player_enabled"
        const val KEY_CLEAR_QUEUE_ON_PLAY = "clear_queue_on_play"
        const val KEY_VOLUME_CONTROL_ENABLED = "volume_control_enabled"
        const val KEY_SYSTEM_AUDIO_ENABLED = "system_audio_enabled"
        const val KEY_SYSTEM_AUDIO_SOURCE = "system_audio_source_selected"
        const val KEY_SYSTEM_AUDIO_FORMAT = "system_audio_format"
        const val KEY_SYSTEM_AUDIO_MUTE_PHONE = "system_audio_mute_phone"
        const val KEY_SYSTEM_AUDIO_LOW_LATENCY = "system_audio_low_latency"
        const val KEY_SLEEP_TIMER_MINUTES = "sleep_timer_minutes"
        const val KEY_SLEEP_TIMER_FINISH_TRACK = "sleep_timer_finish_track"
        const val PREFERENCES_NAME = "ls_music_preferences"
        const val SECRETS_NAME = "ls_music_secrets"
        const val KEY_LAST_SERVER_ID = "last_server_id"
        const val KEY_LAST_SERVER_NAME = "last_server_name"
        const val KEY_LAST_SERVER_MANUFACTURER = "last_server_manufacturer"
        const val KEY_LAST_SERVER_MODEL = "last_server_model"
        const val KEY_LAST_RENDERER_ID = "last_renderer_id"
        const val KEY_LAST_RENDERER_NAME = "last_renderer_name"
        const val KEY_LAST_RENDERER_MANUFACTURER = "last_renderer_manufacturer"
        const val KEY_LAST_RENDERER_MODEL = "last_renderer_model"
        const val KEY_GALLERY_SIZE = "gallery_size"
        const val KEY_GRID_DEFAULT = "grid_default"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_DYNAMIC_COLOR = "dynamic_color"
        const val KEY_PRESET_PALETTE = "preset_palette"
        const val KEY_LYRICS_ENABLED = "lyrics_enabled"
        const val KEY_LYRICS_PROVIDER_ORDER = "lyrics_provider_order"
        const val KEY_LYRICS_TRANSLATION_MODE = "lyrics_translation_mode"
        const val KEY_LYRICS_SOURCE_VISIBLE = "lyrics_source_visible"
        const val KEY_LYRICS_EFFECTS_ENABLED = "lyrics_effects_enabled"
        const val KEY_LYRICS_FONT_SIZE_SP = "lyrics_font_size_sp"
        const val KEY_LISTENBRAINZ_ENABLED = "listenbrainz_enabled"
        const val KEY_LISTENBRAINZ_TOKEN = "listenbrainz_token"
        const val KEY_LISTENBRAINZ_MINIMUM_SECONDS = "listenbrainz_minimum_seconds"
        const val KEY_LISTENBRAINZ_MINIMUM_PERCENT = "listenbrainz_minimum_percent"
    }
}
