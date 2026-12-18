package dev.daybrief.ui

import android.Manifest
import android.content.Intent
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalConfiguration
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.genai.common.DownloadStatus
import dev.daybrief.R
import dev.daybrief.data.AiBrief
import dev.daybrief.data.AiEngine
import dev.daybrief.data.CloudBrief
import dev.daybrief.data.Background
import dev.daybrief.data.BirthdayStyle
import dev.daybrief.data.CalendarSource
import dev.daybrief.data.FlightMarkerStyle
import dev.daybrief.data.FlightProvider
import dev.daybrief.data.GlassStyle
import dev.daybrief.data.NanoAvailability
import dev.daybrief.data.NowPlaying
import dev.daybrief.data.NowPlayingListener
import dev.daybrief.data.SecretStore
import dev.daybrief.data.Settings
import dev.daybrief.data.SettingsStore
import dev.daybrief.data.SnapshotStore
import dev.daybrief.data.BriefMode
import dev.daybrief.data.SummaryLength
import dev.daybrief.data.TempUnit
import dev.daybrief.data.AppLanguage
import dev.daybrief.data.DeviceLocation
import dev.daybrief.data.Lang
import dev.daybrief.data.LocationMode
import dev.daybrief.widget.DayBriefWidget
import dev.daybrief.widget.GlassBackdrop
import dev.daybrief.work.RefreshWorker
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.roundToInt

private val OuterRadius = 24.dp
private val InnerRadius = 4.dp

@Composable
fun DayBriefTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    MaterialTheme(colorScheme = colorScheme, content = content)
}

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val settings by SettingsStore.flow(context).collectAsStateWithLifecycle(initialValue = Settings())
    var hasCalendar by remember { mutableStateOf(CalendarSource.hasPermission(context)) }
    var hasNotificationAccess by remember { mutableStateOf(NowPlayingListener.hasPermission(context)) }
    var activeNowPlaying by remember { mutableStateOf<NowPlaying?>(SnapshotStore.load(context).nowPlaying) }
    var lastSyncedAt by remember { mutableLongStateOf(SnapshotStore.load(context).at) }
    var nanoStatus by remember { mutableStateOf<NanoAvailability?>(null) }
    var nanoProgressText by remember { mutableStateOf<String?>(null) }
    var isDownloadingNano by remember { mutableStateOf(false) }
    var flightKeyHint by remember {
        mutableStateOf(SecretStore.maskedHint(SecretStore.getFlightKey(context)))
    }

    fun refreshNanoStatus() {
        scope.launch {
            nanoStatus = AiBrief.checkStatus()
        }
    }

    LaunchedEffect(Unit) { refreshNanoStatus() }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasCalendar = CalendarSource.hasPermission(context)
        hasNotificationAccess = NowPlayingListener.hasPermission(context)
        val snap = SnapshotStore.load(context)
        lastSyncedAt = snap.at
        activeNowPlaying = snap.nowPlaying?.takeIf {
            (System.currentTimeMillis() - it.detectedAt) in 0L..SnapshotStore.NOW_PLAYING_MAX_AGE_MS
        }
        flightKeyHint = SecretStore.maskedHint(SecretStore.getFlightKey(context))
        refreshNanoStatus()
    }

    val askCalendar = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCalendar = granted
        if (granted) {
            RefreshWorker.runNow(context, forceAi = true)
            scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.snack_calendar_connected)) }
        }
    }

    fun updateSettings(change: (Settings) -> Settings) {
        scope.launch {
            val updated = SettingsStore.update(context, change)
            if (updated.showNowPlaying) NowPlayingListener.requestSync()
            DayBriefWidget.refreshAll(context)
            RefreshWorker.schedule(context, updated.refreshHours)
            RefreshWorker.runNow(context)
        }
    }

    fun startNanoDownload() {
        if (isDownloadingNano) return
        isDownloadingNano = true
        nanoStatus = NanoAvailability.DOWNLOADING
        nanoProgressText = context.getString(R.string.nano_starting)
        scope.launch {
            try {
                AiBrief.download().collect { dl ->
                    when (dl) {
                        is DownloadStatus.DownloadStarted -> {
                            val totalMb = dl.bytesToDownload / (1024 * 1024)
                            nanoProgressText = if (totalMb > 0) context.getString(R.string.nano_downloading_total, totalMb.toInt()) else context.getString(R.string.nano_downloading)
                        }
                        is DownloadStatus.DownloadProgress -> {
                            val mb = dl.totalBytesDownloaded / (1024 * 1024)
                            nanoProgressText = context.getString(R.string.nano_downloading_progress, mb.toInt())
                        }
                        DownloadStatus.DownloadCompleted -> {
                            nanoProgressText = null
                            nanoStatus = NanoAvailability.AVAILABLE
                            RefreshWorker.runNow(context, forceAi = true)
                            snackbarHostState.showSnackbar(context.getString(R.string.snack_nano_ready))
                        }
                        is DownloadStatus.DownloadFailed -> {
                            nanoProgressText = null
                            nanoStatus = AiBrief.checkStatus()
                            snackbarHostState.showSnackbar(context.getString(R.string.snack_download_failed, dl.e.message ?: context.getString(R.string.snack_try_later)))
                        }
                    }
                }
            } catch (t: Throwable) {
                nanoProgressText = null
                nanoStatus = AiBrief.checkStatus()
                snackbarHostState.showSnackbar(context.getString(R.string.snack_download_failed, t.message ?: context.getString(R.string.snack_error)))
            } finally {
                isDownloadingNano = false
            }
        }
    }

    SettingsContent(
        settings = settings,
        hasCalendar = hasCalendar,
        hasNotificationAccess = hasNotificationAccess,
        activeNowPlaying = activeNowPlaying,
        lastSyncedAt = lastSyncedAt,
        nanoStatus = nanoStatus,
        nanoProgressText = nanoProgressText,
        flightKeyHint = flightKeyHint,
        snackbarHostState = snackbarHostState,
        onRequestCalendar = { askCalendar.launch(Manifest.permission.READ_CALENDAR) },
        onOpenNotificationAccess = {
            context.startActivity(
                Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        },
        onRefreshNow = {
            RefreshWorker.runNow(context, forceAi = true)
            lastSyncedAt = System.currentTimeMillis()
            scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.snack_refreshing)) }
        },
        onNanoAction = {
            when (nanoStatus) {
                NanoAvailability.DOWNLOADABLE -> startNanoDownload()
                NanoAvailability.AVAILABLE -> {
                    RefreshWorker.runNow(context, forceAi = true)
                    scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.snack_regenerating_nano)) }
                }
                else -> refreshNanoStatus()
            }
        },
        onSaveFlightApi = { provider, newKey ->
            updateSettings { it.copy(flightProvider = provider) }
            if (newKey != null) {
                SecretStore.setFlightKey(context, newKey)
                flightKeyHint = SecretStore.maskedHint(newKey)
            }
            RefreshWorker.runNow(context, forceAi = true)
            scope.launch {
                val msg = when {
                    newKey == "" -> context.getString(R.string.snack_flight_key_removed)
                    newKey != null -> context.getString(R.string.snack_flight_key_saved, provider.label)
                    else -> context.getString(R.string.snack_flight_provider_set, provider.label)
                }
                snackbarHostState.showSnackbar(msg)
            }
        },
        onUpdate = ::updateSettings,
    )
}

private enum class ActiveDialog {
    BACKGROUND,
    SOLID_THEME_TONE,
    SOLID_COLOR,
    GLASS_STYLE,
    GLASS_COLOR,
    DOT_COLOR,
    BIRTHDAY_STYLE,
    BIRTHDAY_COLOR,
    FLIGHT_STYLE,
    FLIGHT_COLOR,
    FLIGHT_API_KEY,
    TEMP_UNIT,
    SUMMARY,
    BRIEF_MODE,
    AI_ENGINE,
    GEMINI_KEY,
    GEMINI_MODEL,
    REFRESH,
    LOCATION,
    LOCATION_MODE,
    LANGUAGE,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsContent(
    settings: Settings,
    hasCalendar: Boolean,
    hasNotificationAccess: Boolean,
    activeNowPlaying: NowPlaying?,
    lastSyncedAt: Long,
    nanoStatus: NanoAvailability?,
    nanoProgressText: String?,
    flightKeyHint: String?,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onRequestCalendar: () -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onRefreshNow: () -> Unit,
    onNanoAction: () -> Unit,
    onSaveFlightApi: (FlightProvider, String?) -> Unit,
    onUpdate: ((Settings) -> Settings) -> Unit,
) {
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()
    val screenBackground = if (isDark) {
        MaterialTheme.colorScheme.surface
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val itemBackground = if (isDark) {
        MaterialTheme.colorScheme.surfaceContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    var activeDialog by remember { mutableStateOf<ActiveDialog?>(null) }
    // The Background section edits either the home screen look or the lock screen's own one.
    var editLock by remember { mutableStateOf(false) }
    val look = if (editLock) settings.lockLook() else settings
    val updateLook: ((Settings) -> Settings) -> Unit = { change ->
        onUpdate { s -> if (editLock) s.withLockLook(change(s.lockLook())) else change(s) }
    }
    var liveGlassAmount by remember { mutableFloatStateOf(look.glassAmount) }
    LaunchedEffect(look.glassAmount) { liveGlassAmount = look.glassAmount }
    // Google AI Studio (BYOK): masked key hint and the outcome of the latest cloud summary.
    var geminiKey by remember { mutableStateOf(SecretStore.get(context, SecretStore.KEY_GEMINI_API)) }
    var cloudStatus by remember { mutableStateOf(CloudBrief.loadStatus(context)) }
    LaunchedEffect(lastSyncedAt, settings.cloudModel, settings.aiEngine) { cloudStatus = CloudBrief.loadStatus(context) }
    val regenerate = { RefreshWorker.runNow(context, forceAi = true) }

    val scope = rememberCoroutineScope()

    // Language: changing it recreates the Activity so every screen and dialog picks up the new resources.
    val activity = context as? android.app.Activity
    val changeLanguage: ((Settings) -> Settings) -> Unit = { change ->
        scope.launch {
            SettingsStore.update(context, change)
            DayBriefWidget.refreshAll(context)
            RefreshWorker.runNow(context)
            activity?.recreate()
        }
    }

    // Live location: approximate permission first; "Allow all the time" is an optional second step.
    var hasLocation by remember { mutableStateOf(DeviceLocation.hasPermission(context)) }
    var hasBackgroundLocation by remember { mutableStateOf(DeviceLocation.hasBackground(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasLocation = DeviceLocation.hasPermission(context)
        hasBackgroundLocation = DeviceLocation.hasBackground(context)
    }
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasLocation = granted
        if (granted) {
            onUpdate { it.copy(locationMode = LocationMode.LIVE) }
        } else {
            scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.snack_location_denied)) }
        }
    }
    val askBackgroundLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasBackgroundLocation = granted
        if (granted) RefreshWorker.runNow(context)
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = screenBackground,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = onRefreshNow) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.action_refresh_widget),
                        )
                    }
                },
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = screenBackground,
                    scrolledContainerColor = if (isDark) {
                        MaterialTheme.colorScheme.surfaceContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                ),
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        val layoutDirection = LocalLayoutDirection.current
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = innerPadding.calculateStartPadding(layoutDirection) + 16.dp,
                end = innerPadding.calculateEndPadding(layoutDirection) + 16.dp,
                top = innerPadding.calculateTopPadding() + 4.dp,
                bottom = innerPadding.calculateBottomPadding() + 28.dp,
            ),
        ) {
            if (!hasCalendar) {
                item(key = "calendar_banner") {
                    CalendarAccessBanner(onGrant = onRequestCalendar)
                    Spacer(Modifier.height(8.dp))
                }
            }

            item(key = "sec_language") {
                SectionHeader(stringResource(R.string.sec_language))
                val phone = Lang.systemLocale()
                SettingsGroup(itemBackground = itemBackground) {
                    item { shape, containerColor ->
                        ValueRow(
                            icon = SettingIcon.Drawable(R.drawable.ic_setting_language),
                            title = stringResource(R.string.language),
                            subtitle = languageLabel(settings.language),
                            shape = shape,
                            containerColor = containerColor,
                            onClick = { activeDialog = ActiveDialog.LANGUAGE },
                        )
                    }
                    if (settings.language == AppLanguage.SYSTEM && !Lang.systemSupported()) {
                        item { shape, containerColor ->
                            UnsupportedLanguageNote(
                                phoneLanguage = Lang.nativeName(phone),
                                aiInPhoneLanguage = settings.aiInPhoneLanguage,
                                shape = shape,
                                containerColor = containerColor,
                                dark = isDark,
                                onAiInPhoneLanguage = { v -> onUpdate { it.copy(aiInPhoneLanguage = v) } },
                                onChoose = { activeDialog = ActiveDialog.LANGUAGE },
                            )
                        }
                    }
                }
            }

            item(key = "sec_background") {
                SectionHeader(stringResource(R.string.sec_background))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf(false to R.string.bg_target_home, true to R.string.bg_target_lock).forEachIndexed { i, (lock, label) ->
                        SegmentedButton(
                            selected = editLock == lock,
                            onClick = { editLock = lock },
                            shape = SegmentedButtonDefaults.itemShape(index = i, count = 2),
                        ) { Text(stringResource(label)) }
                    }
                }
                Spacer(Modifier.height(10.dp))
                BackgroundPreviewCard(
                    settings = look,
                    liveGlassAmount = liveGlassAmount,
                )
                Spacer(Modifier.height(10.dp))
                SettingsGroup(itemBackground = itemBackground) {
                    if (editLock) {
                        item { shape, containerColor ->
                            SwitchRow(
                                icon = SettingIcon.Drawable(R.drawable.ic_setting_lock),
                                title = stringResource(R.string.lock_same_as_home),
                                subtitle = stringResource(
                                    if (settings.lockSameAsHome) R.string.lock_same_as_home_on else R.string.lock_same_as_home_off,
                                ),
                                checked = settings.lockSameAsHome,
                                shape = shape,
                                containerColor = containerColor,
                                // Turning it off starts the lock screen from the current home look.
                                onCheckedChange = { v -> onUpdate { s -> if (v) s.copy(lockSameAsHome = true) else s.withLockLook(s) } },
                            )
                        }
                    }
                    if (!editLock || !settings.lockSameAsHome) {
                        item { shape, containerColor ->
                            ValueRow(
                                icon = SettingIcon.Drawable(R.drawable.ic_setting_palette),
                                title = stringResource(R.string.widget_background),
                                subtitle = backgroundSummary(look, liveGlassAmount),
                                shape = shape,
                                containerColor = containerColor,
                                onClick = { activeDialog = ActiveDialog.BACKGROUND },
                            )
                        }

                        if (look.background == Background.BLACK) {
                            item { shape, containerColor ->
                                SwitchRow(
                                    icon = SettingIcon.Drawable(R.drawable.ic_setting_glass),
                                    title = stringResource(R.string.use_android_theme),
                                    subtitle = stringResource(R.string.use_android_theme_sub),
                                    checked = look.solidUseTheme,
                                    shape = shape,
                                    containerColor = containerColor,
                                    onCheckedChange = { v -> updateLook { it.copy(solidUseTheme = v) } },
                                )
                            }
                            if (look.solidUseTheme) {
                                item { shape, containerColor ->
                                    val themeColor = GlassBackdrop.resolveThemeColor(context, look.solidThemeTone)
                                    ColorRow(
                                        icon = SettingIcon.Drawable(R.drawable.ic_setting_palette),
                                        title = stringResource(R.string.theme_tone),
                                        subtitle = labelDesc(look.solidThemeTone.label, look.solidThemeTone.description),
                                        swatch = themeColor,
                                        shape = shape,
                                        containerColor = containerColor,
                                        onClick = { activeDialog = ActiveDialog.SOLID_THEME_TONE },
                                    )
                                }
                            } else {
                                item { shape, containerColor ->
                                    ColorRow(
                                        icon = SettingIcon.Drawable(R.drawable.ic_setting_palette),
                                        title = stringResource(R.string.background_color),
                                        subtitle = presetNameOrHex(context, look.solidColor, SOLID_COLOR_PRESETS),
                                        swatch = Color(look.solidColor or 0xFF000000.toInt()),
                                        shape = shape,
                                        containerColor = containerColor,
                                        onClick = { activeDialog = ActiveDialog.SOLID_COLOR },
                                    )
                                }
                            }
                        }

                        if (look.background == Background.GLASS) {
                            item { shape, containerColor ->
                                ValueRow(
                                    icon = SettingIcon.Drawable(R.drawable.ic_setting_glass),
                                    title = stringResource(R.string.glass_type),
                                    subtitle = labelDesc(look.glassStyle.label, look.glassStyle.description),
                                    shape = shape,
                                    containerColor = containerColor,
                                    onClick = { activeDialog = ActiveDialog.GLASS_STYLE },
                                )
                            }
                            item { shape, containerColor ->
                                ColorRow(
                                    icon = SettingIcon.Drawable(R.drawable.ic_setting_palette),
                                    title = stringResource(R.string.glass_color),
                                    subtitle = presetNameOrHex(context, look.glassColor, GLASS_COLOR_PRESETS),
                                    swatch = Color(look.glassColor or 0xFF000000.toInt()),
                                    shape = shape,
                                    containerColor = containerColor,
                                    onClick = { activeDialog = ActiveDialog.GLASS_COLOR },
                                )
                            }
                            item { shape, containerColor ->
                                SliderRow(
                                    icon = SettingIcon.Drawable(R.drawable.ic_setting_opacity),
                                    title = stringResource(R.string.glass_amount),
                                    valueLabel = stringResource(R.string.fmt_percent, (liveGlassAmount * 100).roundToInt()),
                                    value = liveGlassAmount,
                                    valueRange = 0.15f..0.90f,
                                    shape = shape,
                                    containerColor = containerColor,
                                    onValueChange = { liveGlassAmount = it },
                                    onValueChangeFinished = {
                                        val committed = liveGlassAmount
                                        updateLook { it.copy(glassAmount = committed) }
                                    },
                                )
                            }
                        }
                    }
                }
            }

            item(key = "sec_display") {
                SectionHeader(stringResource(R.string.sec_display))
                SettingsGroup(itemBackground = itemBackground) {
                    item { shape, containerColor ->
                        SwitchRow(
                            icon = SettingIcon.Drawable(R.drawable.ic_setting_weather),
                            title = stringResource(R.string.weather),
                            subtitle = stringResource(R.string.weather_sub),
                            checked = settings.showWeather,
                            shape = shape,
                            containerColor = containerColor,
                            onCheckedChange = { v -> onUpdate { it.copy(showWeather = v) } },
                        )
                    }
                    item { shape, containerColor ->
                        ValueRow(
                            icon = SettingIcon.Drawable(R.drawable.ic_setting_thermostat),
                            title = stringResource(R.string.temp_unit),
                            subtitle = stringResource(R.string.fmt_label_paren, stringResource(settings.tempUnit.label), settings.tempUnit.symbol),
                            enabled = settings.showWeather,
                            shape = shape,
                            containerColor = containerColor,
                            onClick = { activeDialog = ActiveDialog.TEMP_UNIT },
                        )
                    }
                    item { shape, containerColor ->
                        SwitchRow(
                            icon = SettingIcon.Drawable(R.drawable.ic_setting_weather),
                            title = stringResource(R.string.aqi_title),
                            subtitle = stringResource(R.string.aqi_sub),
                            checked = settings.showAqi,
                            shape = shape,
                            containerColor = containerColor,
                            onCheckedChange = { v -> onUpdate { it.copy(showAqi = v) } },
                        )
                    }
                    item { shape, containerColor ->
                        SwitchRow(
                            icon = SettingIcon.Drawable(R.drawable.ic_setting_weather),
                            title = stringResource(R.string.wind_title),
                            subtitle = stringResource(R.string.wind_sub),
                            checked = settings.showWind,
                            shape = shape,
                            containerColor = containerColor,
                            onCheckedChange = { v -> onUpdate { it.copy(showWind = v) } },
                        )
                    }
                    item { shape, containerColor ->
                        SwitchRow(
                            icon = SettingIcon.Drawable(R.drawable.ic_setting_dots),
                            title = stringResource(R.string.dots_title),
                            subtitle = stringResource(R.string.dots_sub),
                            checked = settings.showDots,
                            shape = shape,
                            containerColor = containerColor,
                            onCheckedChange = { v -> onUpdate { it.copy(showDots = v) } },
                        )
                    }
                    if (settings.showDots) {
                        val lightSurface = GlassBackdrop.isLightSurface(context, settings)
                        val busySwatch = if (settings.dotUseTheme) {
                            GlassBackdrop.resolveThemeDotColor(context, lightSurface)
                        } else {
                            Color(settings.dotColor or 0xFF000000.toInt())
                        }
                        val bdaySwatch = if (settings.birthdayUseTheme) {
                            GlassBackdrop.resolveThemeBirthdayColor(context, lightSurface)
                        } else {
                            Color(settings.birthdayColor or 0xFF000000.toInt())
                        }
                        val flightSwatch = if (settings.flightUseTheme) {
                            GlassBackdrop.resolveThemeFlightColor(context, lightSurface)
                        } else {
                            Color(settings.flightColor or 0xFF000000.toInt())
                        }
                        item { shape, containerColor ->
                            ColorRow(
                                icon = SettingIcon.Drawable(R.drawable.ic_setting_palette),
                                title = stringResource(R.string.busy_dot_color),
                                subtitle = if (settings.dotUseTheme) stringResource(R.string.android_theme) else presetNameOrHex(context, settings.dotColor, ACCENT_COLOR_PRESETS),
                                swatch = busySwatch,
                                shape = shape,
                                containerColor = containerColor,
                                onClick = { activeDialog = ActiveDialog.DOT_COLOR },
                            )
                        }
                        item { shape, containerColor ->
                            ValueRow(
                                icon = SettingIcon.Drawable(R.drawable.ic_setting_cake),
                                title = stringResource(R.string.birthday_marker),
                                subtitle = stringResource(settings.birthdayStyle.label),
                                shape = shape,
                                containerColor = containerColor,
                                onClick = { activeDialog = ActiveDialog.BIRTHDAY_STYLE },
                            )
                        }
                        item { shape, containerColor ->
                            ColorRow(
                                icon = SettingIcon.Drawable(R.drawable.ic_setting_palette),
                                title = stringResource(R.string.birthday_color),
                                subtitle = if (settings.birthdayUseTheme) stringResource(R.string.android_theme) else presetNameOrHex(context, settings.birthdayColor, ACCENT_COLOR_PRESETS),
                                swatch = bdaySwatch,
                                shape = shape,
                                containerColor = containerColor,
                                onClick = { activeDialog = ActiveDialog.BIRTHDAY_COLOR },
                            )
                        }
                        item { shape, containerColor ->
                            ValueRow(
                                icon = SettingIcon.Drawable(R.drawable.ic_setting_flight),
                                title = stringResource(R.string.flight_marker),
                                subtitle = stringResource(settings.flightMarkerStyle.label),
                                shape = shape,
                                containerColor = containerColor,
                                onClick = { activeDialog = ActiveDialog.FLIGHT_STYLE },
                            )
                        }
                        item { shape, containerColor ->
                            ColorRow(
                                icon = SettingIcon.Drawable(R.drawable.ic_setting_palette),
                                title = stringResource(R.string.flight_marker_color),
                                subtitle = if (settings.flightUseTheme) stringResource(R.string.android_theme) else presetNameOrHex(context, settings.flightColor, ACCENT_COLOR_PRESETS),
                                swatch = flightSwatch,
                                shape = shape,
                                containerColor = containerColor,
                                onClick = { activeDialog = ActiveDialog.FLIGHT_COLOR },
                            )
                        }
                    }
                    item { shape, containerColor ->
                        SwitchRow(
                            icon = SettingIcon.Drawable(R.drawable.ic_setting_ut1),
                            title = stringResource(R.string.ut1_title),
                            subtitle = stringResource(R.string.ut1_sub),
                            checked = settings.showUt1,
                            shape = shape,
                            containerColor = containerColor,
                            onCheckedChange = { v -> onUpdate { it.copy(showUt1 = v) } },
                        )
                    }
                    item { shape, containerColor ->
                        SwitchRow(
                            icon = SettingIcon.Drawable(R.drawable.ic_alarm),
                            title = stringResource(R.string.next_alarm),
                            subtitle = stringResource(R.string.next_alarm_sub),
                            checked = settings.showAlarm,
                            shape = shape,
                            containerColor = containerColor,
                            onCheckedChange = { v -> onUpdate { it.copy(showAlarm = v) } },
                        )
                    }
                }
            }

            item(key = "sec_brief") {
                SectionHeader(stringResource(R.string.sec_brief))
                SettingsGroup(itemBackground = itemBackground) {
                    item { shape, containerColor ->
                        SwitchRow(
                            icon = SettingIcon.Drawable(R.drawable.ic_setting_glass),
                            title = stringResource(R.string.ai_summary),
                            subtitle = when (settings.aiEngine) {
                                AiEngine.ON_DEVICE -> stringResource(R.string.ai_summary_sub_on_device)
                                AiEngine.AUTO -> stringResource(R.string.ai_summary_sub_auto)
                                AiEngine.CLOUD -> stringResource(R.string.ai_summary_sub_cloud)
                            },
                            checked = settings.aiSummary,
                            shape = shape,
                            containerColor = containerColor,
                            onCheckedChange = { v -> onUpdate { it.copy(aiSummary = v) } },
                        )
                    }
                    if (settings.aiSummary) {
                        item { shape, containerColor ->
                            ValueRow(
                                icon = SettingIcon.Drawable(R.drawable.ic_setting_summary),
                                title = stringResource(R.string.ai_engine),
                                subtitle = labelDesc(settings.aiEngine.label, settings.aiEngine.description),
                                shape = shape,
                                containerColor = containerColor,
                                onClick = { activeDialog = ActiveDialog.AI_ENGINE },
                            )
                        }
                        if (settings.aiEngine != AiEngine.CLOUD) {
                            item { shape, containerColor ->
                                val statusSubtitle = nanoProgressText ?: when (nanoStatus) {
                                    NanoAvailability.AVAILABLE -> stringResource(R.string.nano_ready)
                                    NanoAvailability.DOWNLOADABLE -> stringResource(R.string.nano_downloadable)
                                    NanoAvailability.DOWNLOADING -> stringResource(R.string.nano_downloading_status)
                                    NanoAvailability.UNAVAILABLE -> stringResource(R.string.nano_unavailable)
                                    null -> stringResource(R.string.nano_checking)
                                }
                                ValueRow(
                                    icon = SettingIcon.Drawable(R.drawable.ic_setting_summary),
                                    title = "Gemini Nano",
                                    subtitle = statusSubtitle,
                                    enabled = nanoStatus != NanoAvailability.UNAVAILABLE && nanoStatus != NanoAvailability.DOWNLOADING,
                                    shape = shape,
                                    containerColor = containerColor,
                                    onClick = onNanoAction,
                                )
                            }
                        }
                        if (settings.aiEngine != AiEngine.ON_DEVICE) {
                            item { shape, containerColor ->
                                ValueRow(
                                    icon = SettingIcon.Drawable(R.drawable.ic_setting_summary),
                                    title = stringResource(R.string.ai_studio_key),
                                    subtitle = SecretStore.maskedHint(geminiKey)?.let { stringResource(R.string.ai_studio_key_saved, it) }
                                        ?: stringResource(R.string.ai_studio_key_add),
                                    shape = shape,
                                    containerColor = containerColor,
                                    onClick = { activeDialog = ActiveDialog.GEMINI_KEY },
                                )
                            }
                            item { shape, containerColor ->
                                val status = cloudStatus
                                val statusText = when {
                                    status == null -> null
                                    status.ok -> stringResource(R.string.cloud_last_summary, java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT, LocalConfiguration.current.locales[0]).format(java.util.Date(status.at)))
                                    else -> status.message
                                }
                                ValueRow(
                                    icon = SettingIcon.Drawable(R.drawable.ic_setting_summary),
                                    title = stringResource(R.string.cloud_model),
                                    subtitle = when {
                                        geminiKey.isNullOrBlank() -> stringResource(R.string.cloud_model_add_key)
                                        settings.cloudModel.isBlank() -> stringResource(R.string.cloud_model_choose)
                                        statusText != null -> "${settings.cloudModel} · $statusText"
                                        else -> settings.cloudModel
                                    },
                                    enabled = !geminiKey.isNullOrBlank(),
                                    shape = shape,
                                    containerColor = containerColor,
                                    onClick = { activeDialog = ActiveDialog.GEMINI_MODEL },
                                )
                            }
                            item { shape, containerColor ->
                                CloudPrivacyNote(shape = shape, containerColor = containerColor, dark = isDark)
                            }
                        }
                    }
                    item { shape, containerColor ->
                        ValueRow(
                            icon = SettingIcon.Drawable(R.drawable.ic_setting_summary),
                            title = stringResource(R.string.brief),
                            subtitle = labelDesc(settings.briefMode.label, settings.briefMode.description),
                            shape = shape,
                            containerColor = containerColor,
                            onClick = { activeDialog = ActiveDialog.BRIEF_MODE },
                        )
                    }
                    if (settings.briefMode == BriefMode.OFF || settings.briefMode == BriefMode.AUTO) {
                        item { shape, containerColor ->
                            SwitchRow(
                                icon = SettingIcon.Drawable(R.drawable.ic_setting_dots),
                                title = stringResource(R.string.dots_beside),
                                subtitle = if (settings.dotsBeside) {
                                    stringResource(R.string.dots_beside_on)
                                } else {
                                    stringResource(R.string.dots_beside_off)
                                },
                                checked = settings.dotsBeside,
                                enabled = settings.showDots,
                                shape = shape,
                                containerColor = containerColor,
                                onCheckedChange = { v -> onUpdate { it.copy(dotsBeside = v) } },
                            )
                        }
                    }
                    if (settings.briefMode != BriefMode.OFF) {
                        item { shape, containerColor ->
                            ValueRow(
                                icon = SettingIcon.Drawable(R.drawable.ic_setting_summary),
                                title = stringResource(R.string.summary_length),
                                subtitle = stringResource(summaryDescription(settings.summary)),
                                shape = shape,
                                containerColor = containerColor,
                                onClick = { activeDialog = ActiveDialog.SUMMARY },
                            )
                        }
                    }
                    item { shape, containerColor ->
                        ValueRow(
                            icon = SettingIcon.Drawable(R.drawable.ic_setting_schedule),
                            title = stringResource(R.string.refresh_interval),
                            subtitle = refreshDescription(settings.refreshHours),
                            shape = shape,
                            containerColor = containerColor,
                            onClick = { activeDialog = ActiveDialog.REFRESH },
                        )
                    }
                    item { shape, containerColor ->
                        SwitchRow(
                            icon = SettingIcon.Vector(Icons.Rounded.DateRange),
                            title = stringResource(R.string.holidays),
                            subtitle = stringResource(R.string.holidays_sub),
                            checked = settings.showHolidays,
                            shape = shape,
                            containerColor = containerColor,
                            onCheckedChange = { v -> onUpdate { it.copy(showHolidays = v) } },
                        )
                    }
                    item { shape, containerColor ->
                        SwitchRow(
                            icon = SettingIcon.Drawable(R.drawable.ic_setting_flight),
                            title = stringResource(R.string.flight_card),
                            subtitle = stringResource(R.string.flight_card_sub),
                            checked = settings.contextCards,
                            shape = shape,
                            containerColor = containerColor,
                            onCheckedChange = { v -> onUpdate { it.copy(contextCards = v) } },
                        )
                    }
                    if (settings.contextCards) {
                        item { shape, containerColor ->
                            ValueRow(
                                icon = SettingIcon.Drawable(R.drawable.ic_setting_flight),
                                title = stringResource(R.string.live_flight),
                                subtitle = if (flightKeyHint != null) {
                                    stringResource(R.string.live_flight_connected, settings.flightProvider.label, flightKeyHint)
                                } else {
                                    stringResource(R.string.live_flight_optional)
                                },
                                shape = shape,
                                containerColor = containerColor,
                                onClick = { activeDialog = ActiveDialog.FLIGHT_API_KEY },
                            )
                        }
                    }
                    item { shape, containerColor ->
                        SwitchRow(
                            icon = SettingIcon.Drawable(R.drawable.ic_setting_music),
                            title = stringResource(R.string.now_playing_bubble),
                            subtitle = stringResource(R.string.now_playing_bubble_sub),
                            checked = settings.showNowPlaying,
                            shape = shape,
                            containerColor = containerColor,
                            onCheckedChange = { v -> onUpdate { it.copy(showNowPlaying = v) } },
                        )
                    }
                    if (settings.showNowPlaying) {
                        item { shape, containerColor ->
                            ValueRow(
                                icon = SettingIcon.Drawable(R.drawable.ic_setting_music),
                                title = stringResource(R.string.notification_access),
                                subtitle = when {
                                    !hasNotificationAccess -> stringResource(R.string.notification_access_enable)
                                    activeNowPlaying != null -> stringResource(R.string.notification_access_playing, activeNowPlaying.displayText())
                                    else -> stringResource(R.string.notification_access_connected)
                                },
                                shape = shape,
                                containerColor = containerColor,
                                onClick = onOpenNotificationAccess,
                            )
                        }
                    }
                }
            }

            item(key = "sec_interactions") {
                SectionHeader(stringResource(R.string.sec_interactions))
                SettingsGroup(itemBackground = itemBackground) {
                    item { shape, containerColor ->
                        SwitchRow(
                            icon = SettingIcon.Vector(Icons.Rounded.DateRange),
                            title = stringResource(R.string.tap_events),
                            subtitle = stringResource(R.string.tap_events_sub),
                            checked = settings.tapRows,
                            shape = shape,
                            containerColor = containerColor,
                            onCheckedChange = { v -> onUpdate { it.copy(tapRows = v) } },
                        )
                    }
                    item { shape, containerColor ->
                        SwitchRow(
                            icon = SettingIcon.Drawable(R.drawable.ic_setting_touch),
                            title = stringResource(R.string.tap_dots),
                            subtitle = stringResource(R.string.tap_dots_sub),
                            checked = settings.tapDots,
                            enabled = settings.showDots,
                            shape = shape,
                            containerColor = containerColor,
                            onCheckedChange = { v -> onUpdate { it.copy(tapDots = v) } },
                        )
                    }
                    item { shape, containerColor ->
                        SwitchRow(
                            icon = SettingIcon.Drawable(R.drawable.ic_add),
                            title = stringResource(R.string.add_event_button),
                            subtitle = stringResource(R.string.add_event_button_sub),
                            checked = settings.addEventButton,
                            shape = shape,
                            containerColor = containerColor,
                            onCheckedChange = { v -> onUpdate { it.copy(addEventButton = v) } },
                        )
                    }
                }
            }

            item(key = "sec_location") {
                SectionHeader(stringResource(R.string.sec_location))
                val live = settings.locationMode == LocationMode.LIVE
                val coords = String.format(Locale.US, "%.2f, %.2f", settings.weatherLat, settings.weatherLon)
                val hasFix = settings.liveLat != null
                SettingsGroup(itemBackground = itemBackground) {
                    item { shape, containerColor ->
                        ValueRow(
                            icon = SettingIcon.Vector(Icons.Rounded.LocationOn),
                            title = stringResource(R.string.location_source),
                            subtitle = stringResource(settings.locationMode.label),
                            shape = shape,
                            containerColor = containerColor,
                            onClick = { activeDialog = ActiveDialog.LOCATION_MODE },
                        )
                    }
                    item { shape, containerColor ->
                        ValueRow(
                            icon = SettingIcon.Vector(Icons.Rounded.LocationOn),
                            title = settings.weatherPlace.ifBlank { stringResource(R.string.custom_location) },
                            subtitle = when {
                                !live -> coords
                                hasLocation && hasFix -> stringResource(R.string.loc_from_device, coords)
                                else -> stringResource(R.string.loc_waiting)
                            },
                            shape = shape,
                            containerColor = containerColor,
                            // Live: tap refreshes from the current position; Manual: edit the place.
                            onClick = { if (live) onRefreshNow() else activeDialog = ActiveDialog.LOCATION },
                        )
                    }
                    if (live && hasLocation) {
                        item { shape, containerColor ->
                            ValueRow(
                                icon = SettingIcon.Drawable(R.drawable.ic_setting_schedule),
                                title = stringResource(R.string.loc_background),
                                subtitle = stringResource(if (hasBackgroundLocation) R.string.loc_background_on else R.string.loc_background_off),
                                shape = shape,
                                containerColor = containerColor,
                                onClick = {
                                    if (hasBackgroundLocation) {
                                        context.startActivity(
                                            Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null))
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                        )
                                    } else {
                                        askBackgroundLocation.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                                    }
                                },
                            )
                        }
                    }
                }
                if (live) {
                    Text(
                        text = stringResource(R.string.loc_privacy),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                    )
                }
            }

            item(key = "footer") {
                SettingsFooter(lastSyncedAt = lastSyncedAt)
            }
        }
    }

    when (activeDialog) {
        ActiveDialog.BACKGROUND -> SingleChoiceDialog(
            title = stringResource(R.string.widget_background),
            options = Background.entries,
            selected = look.background,
            label = { stringResource(it.label) },
            description = {
                when (it) {
                    Background.TRANSPARENT -> stringResource(R.string.bg_transparent_desc)
                    Background.BLACK -> stringResource(R.string.bg_solid_desc)
                    Background.GLASS -> stringResource(R.string.bg_glass_desc)
                }
            },
            onSelect = { picked ->
                updateLook { it.copy(background = picked) }
                activeDialog = null
            },
            onDismiss = { activeDialog = null },
        )

        ActiveDialog.SOLID_THEME_TONE -> ThemeToneDialog(
            selected = look.solidThemeTone,
            onSelect = { picked ->
                updateLook { it.copy(solidThemeTone = picked) }
                activeDialog = null
            },
            onDismiss = { activeDialog = null },
        )

        ActiveDialog.SOLID_COLOR -> ColorPickerDialog(
            title = stringResource(R.string.background_color),
            initialArgb = look.solidColor,
            presets = SOLID_COLOR_PRESETS,
            onConfirm = { picked ->
                updateLook { it.copy(solidColor = picked) }
                activeDialog = null
            },
            onDismiss = { activeDialog = null },
        )

        ActiveDialog.GLASS_STYLE -> SingleChoiceDialog(
            title = stringResource(R.string.glass_type),
            options = GlassStyle.entries,
            selected = look.glassStyle,
            label = { stringResource(it.label) },
            description = { stringResource(it.description) },
            onSelect = { picked ->
                updateLook { it.copy(glassStyle = picked) }
                activeDialog = null
            },
            onDismiss = { activeDialog = null },
        )

        ActiveDialog.GLASS_COLOR -> ColorPickerDialog(
            title = stringResource(R.string.glass_color),
            initialArgb = look.glassColor,
            presets = GLASS_COLOR_PRESETS,
            onConfirm = { picked ->
                updateLook { it.copy(glassColor = picked) }
                activeDialog = null
            },
            onDismiss = { activeDialog = null },
        )

        ActiveDialog.DOT_COLOR -> {
            val lightSurface = GlassBackdrop.isLightSurface(context, settings)
            val themeDot = GlassBackdrop.resolveThemeDotColor(context, lightSurface)
            ColorPickerDialog(
                title = stringResource(R.string.busy_dot_color),
                initialArgb = settings.dotColor,
                presets = ACCENT_COLOR_PRESETS,
                themeColor = themeDot,
                usingTheme = settings.dotUseTheme,
                onUseTheme = {
                    onUpdate { it.copy(dotUseTheme = true) }
                    activeDialog = null
                },
                onConfirm = { picked ->
                    onUpdate { it.copy(dotUseTheme = false, dotColor = picked) }
                    activeDialog = null
                },
                onDismiss = { activeDialog = null },
            )
        }

        ActiveDialog.BIRTHDAY_STYLE -> SingleChoiceDialog(
            title = stringResource(R.string.birthday_marker),
            options = BirthdayStyle.entries,
            selected = settings.birthdayStyle,
            label = { stringResource(it.label) },
            description = { stringResource(it.description) },
            onSelect = { picked ->
                onUpdate { it.copy(birthdayStyle = picked) }
                activeDialog = null
            },
            onDismiss = { activeDialog = null },
        )

        ActiveDialog.BIRTHDAY_COLOR -> {
            val lightSurface = GlassBackdrop.isLightSurface(context, settings)
            val themeBday = GlassBackdrop.resolveThemeBirthdayColor(context, lightSurface)
            ColorPickerDialog(
                title = stringResource(R.string.birthday_color),
                initialArgb = settings.birthdayColor,
                presets = ACCENT_COLOR_PRESETS,
                themeColor = themeBday,
                usingTheme = settings.birthdayUseTheme,
                onUseTheme = {
                    onUpdate { it.copy(birthdayUseTheme = true) }
                    activeDialog = null
                },
                onConfirm = { picked ->
                    onUpdate { it.copy(birthdayUseTheme = false, birthdayColor = picked) }
                    activeDialog = null
                },
                onDismiss = { activeDialog = null },
            )
        }

        ActiveDialog.FLIGHT_STYLE -> SingleChoiceDialog(
            title = stringResource(R.string.flight_marker),
            options = FlightMarkerStyle.entries,
            selected = settings.flightMarkerStyle,
            label = { stringResource(it.label) },
            description = { stringResource(it.description) },
            onSelect = { picked ->
                onUpdate { it.copy(flightMarkerStyle = picked) }
                activeDialog = null
            },
            onDismiss = { activeDialog = null },
        )

        ActiveDialog.FLIGHT_COLOR -> {
            val lightSurface = GlassBackdrop.isLightSurface(context, settings)
            val themeFlight = GlassBackdrop.resolveThemeFlightColor(context, lightSurface)
            ColorPickerDialog(
                title = stringResource(R.string.flight_marker_color),
                initialArgb = settings.flightColor,
                presets = ACCENT_COLOR_PRESETS,
                themeColor = themeFlight,
                usingTheme = settings.flightUseTheme,
                onUseTheme = {
                    onUpdate { it.copy(flightUseTheme = true) }
                    activeDialog = null
                },
                onConfirm = { picked ->
                    onUpdate { it.copy(flightUseTheme = false, flightColor = picked) }
                    activeDialog = null
                },
                onDismiss = { activeDialog = null },
            )
        }

        ActiveDialog.FLIGHT_API_KEY -> FlightApiKeyDialog(
            initialProvider = settings.flightProvider,
            hasExistingKey = flightKeyHint != null,
            existingHint = flightKeyHint,
            onSave = { provider, key ->
                onSaveFlightApi(provider, key)
                activeDialog = null
            },
            onRemove = { provider ->
                onSaveFlightApi(provider, "")
                activeDialog = null
            },
            onDismiss = { activeDialog = null },
        )

        ActiveDialog.TEMP_UNIT -> SingleChoiceDialog(
            title = stringResource(R.string.temp_unit),
            options = TempUnit.entries,
            selected = settings.tempUnit,
            label = { stringResource(R.string.fmt_label_paren, stringResource(it.label), it.symbol) },
            description = {
                when (it) {
                    TempUnit.CELSIUS -> stringResource(R.string.temp_celsius_desc)
                    TempUnit.FAHRENHEIT -> stringResource(R.string.temp_fahrenheit_desc)
                    TempUnit.KELVIN -> stringResource(R.string.temp_kelvin_desc)
                }
            },
            onSelect = { picked ->
                onUpdate { it.copy(tempUnit = picked) }
                activeDialog = null
            },
            onDismiss = { activeDialog = null },
        )

        ActiveDialog.SUMMARY -> SingleChoiceDialog(
            title = stringResource(R.string.summary_length),
            options = SummaryLength.entries,
            selected = settings.summary,
            label = { stringResource(it.label) },
            description = { stringResource(summaryOptionHint(it)) },
            onSelect = { picked ->
                onUpdate { it.copy(summary = picked) }
                activeDialog = null
            },
            onDismiss = { activeDialog = null },
        )

        ActiveDialog.BRIEF_MODE -> SingleChoiceDialog(
            title = stringResource(R.string.brief),
            options = BriefMode.entries,
            selected = settings.briefMode,
            label = { stringResource(it.label) },
            description = { stringResource(it.description) },
            onSelect = { picked ->
                onUpdate { it.copy(briefMode = picked) }
                activeDialog = null
            },
            onDismiss = { activeDialog = null },
        )

        ActiveDialog.AI_ENGINE -> SingleChoiceDialog(
            title = stringResource(R.string.ai_engine),
            options = AiEngine.entries,
            selected = settings.aiEngine,
            label = { stringResource(it.label) },
            description = { stringResource(it.description) },
            onSelect = { picked ->
                onUpdate { it.copy(aiEngine = picked) }   // engine is part of the AI cache key: the refresh regenerates
                activeDialog = null
            },
            onDismiss = { activeDialog = null },
        )

        ActiveDialog.GEMINI_KEY -> GeminiKeyDialog(
            existingHint = SecretStore.maskedHint(geminiKey),
            onSave = { newKey ->
                SecretStore.set(context, SecretStore.KEY_GEMINI_API, newKey)
                geminiKey = newKey
                CloudBrief.clearStatus(context)
                cloudStatus = null
                // A fresh key with no model yet: go straight to picking one from its live list.
                activeDialog = if (settings.cloudModel.isBlank()) ActiveDialog.GEMINI_MODEL else null
                if (settings.cloudModel.isNotBlank()) regenerate()
            },
            onRemove = {
                SecretStore.set(context, SecretStore.KEY_GEMINI_API, null)
                geminiKey = null
                CloudBrief.clearStatus(context)
                cloudStatus = null
                activeDialog = null
                regenerate()
            },
            onDismiss = { activeDialog = null },
        )

        ActiveDialog.GEMINI_MODEL -> GeminiModelDialog(
            apiKey = geminiKey.orEmpty(),
            selected = settings.cloudModel,
            onSelect = { id ->
                onUpdate { it.copy(cloudModel = id) }     // model is part of the AI cache key: the refresh regenerates
                CloudBrief.clearStatus(context)
                cloudStatus = null
                activeDialog = null
            },
            onDismiss = { activeDialog = null },
        )

        ActiveDialog.REFRESH -> SingleChoiceDialog(
            title = stringResource(R.string.refresh_interval),
            options = listOf(1, 3, 6, 24),
            selected = settings.refreshHours,
            label = { refreshDescription(it) },
            description = { null },
            onSelect = { picked ->
                onUpdate { it.copy(refreshHours = picked) }
                activeDialog = null
            },
            onDismiss = { activeDialog = null },
        )

        ActiveDialog.LOCATION_MODE -> SingleChoiceDialog(
            title = stringResource(R.string.location_source),
            options = LocationMode.entries,
            selected = settings.locationMode,
            label = { stringResource(it.label) },
            description = { stringResource(it.description) },
            onSelect = { picked ->
                activeDialog = null
                when {
                    picked == LocationMode.MANUAL -> onUpdate { it.copy(locationMode = LocationMode.MANUAL) }
                    DeviceLocation.hasPermission(context) -> onUpdate { it.copy(locationMode = LocationMode.LIVE) }
                    else -> askLocation.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                }
            },
            onDismiss = { activeDialog = null },
        )

        ActiveDialog.LANGUAGE -> SingleChoiceDialog(
            title = stringResource(R.string.language),
            options = AppLanguage.entries,
            selected = settings.language,
            label = { languageLabel(it) },
            description = { if (it == AppLanguage.SYSTEM) stringResource(R.string.lang_follow_phone_desc) else null },
            onSelect = { picked ->
                activeDialog = null
                if (picked != settings.language) changeLanguage { it.copy(language = picked) }
            },
            onDismiss = { activeDialog = null },
        )

        ActiveDialog.LOCATION -> LocationDialog(
            settings = settings,
            onSave = { name, lat, lon ->
                onUpdate { it.copy(placeName = name, lat = lat, lon = lon) }
                activeDialog = null
            },
            onDismiss = { activeDialog = null },
        )

        null -> Unit
    }
}

private sealed interface SettingIcon {
    data class Vector(val imageVector: ImageVector) : SettingIcon
    data class Drawable(@param:DrawableRes val resId: Int) : SettingIcon
}

private class SettingsGroupScope {
    val entries = mutableListOf<@Composable (Shape, Color) -> Unit>()
    fun item(content: @Composable (Shape, Color) -> Unit) {
        entries += content
    }
}

@Composable
private fun SettingsGroup(
    itemBackground: Color,
    content: SettingsGroupScope.() -> Unit,
) {
    val scope = SettingsGroupScope().apply(content)
    val count = scope.entries.size
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        scope.entries.forEachIndexed { index, entry ->
            val shape = when {
                count == 1 -> RoundedCornerShape(OuterRadius)
                index == 0 -> RoundedCornerShape(
                    topStart = OuterRadius,
                    topEnd = OuterRadius,
                    bottomStart = InnerRadius,
                    bottomEnd = InnerRadius,
                )
                index == (count - 1) -> RoundedCornerShape(
                    topStart = InnerRadius,
                    topEnd = InnerRadius,
                    bottomStart = OuterRadius,
                    bottomEnd = OuterRadius,
                )
                else -> RoundedCornerShape(InnerRadius)
            }
            entry(shape, itemBackground)
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 8.dp),
    )
}

@Composable
private fun SettingLeadingIcon(icon: SettingIcon, tint: Color) {
    when (icon) {
        is SettingIcon.Vector -> Icon(
            imageVector = icon.imageVector,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
        is SettingIcon.Drawable -> Icon(
            painter = painterResource(icon.resId),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun SwitchRow(
    icon: SettingIcon,
    title: String,
    subtitle: String,
    checked: Boolean,
    shape: Shape,
    containerColor: Color,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    val contentAlpha = if (enabled) 1f else 0.4f
    Surface(
        shape = shape,
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .alpha(contentAlpha),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SettingLeadingIcon(icon, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(
                checked = checked,
                onCheckedChange = null,
                enabled = enabled,
                thumbContent = if (checked) {
                    {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(SwitchDefaults.IconSize),
                        )
                    }
                } else {
                    null
                },
            )
        }
    }
}

/** Yellow (warning) privacy note shown whenever a cloud AI engine is selected. */
@Composable
private fun CloudPrivacyNote(shape: Shape, containerColor: Color, dark: Boolean) {
    val warn = if (dark) Color(0xFFFFD54F) else Color(0xFF7A5C00)
    Surface(shape = shape, color = containerColor, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(Icons.Rounded.Warning, contentDescription = null, tint = warn)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.privacy), style = MaterialTheme.typography.bodyLarge, color = warn)
                Spacer(Modifier.height(2.dp))
                Text(
                    stringResource(R.string.privacy_cloud),
                    style = MaterialTheme.typography.bodyMedium,
                    color = warn,
                )
            }
        }
    }
}

@Composable
private fun ValueRow(
    icon: SettingIcon,
    title: String,
    subtitle: String,
    shape: Shape,
    containerColor: Color,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val contentAlpha = if (enabled) 1f else 0.4f
    Surface(
        shape = shape,
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .alpha(contentAlpha),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SettingLeadingIcon(icon, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ColorRow(
    icon: SettingIcon,
    title: String,
    subtitle: String,
    swatch: Color,
    shape: Shape,
    containerColor: Color,
    onClick: () -> Unit,
) {
    Surface(
        shape = shape,
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SettingLeadingIcon(icon, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            ColorSwatchCircle(swatch)
        }
    }
}

@Composable
private fun SliderRow(
    icon: SettingIcon,
    title: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    shape: Shape,
    containerColor: Color,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    Surface(
        shape = shape,
        color = containerColor,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(Modifier.padding(top = 2.dp)) {
                SettingLeadingIcon(icon, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = valueLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Slider(
                    value = value,
                    onValueChange = onValueChange,
                    onValueChangeFinished = onValueChangeFinished,
                    valueRange = valueRange,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun CalendarAccessBanner(onGrant: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(OuterRadius),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.DateRange,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.calendar_needed),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.calendar_needed_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                Button(onClick = onGrant) {
                    Text(stringResource(R.string.action_allow_access))
                }
            }
        }
    }
}

@Composable
private fun SettingsFooter(lastSyncedAt: Long) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        val syncText = if (lastSyncedAt > 0L) {
            val formatted = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
                .withLocale(LocalConfiguration.current.locales[0])
                .withZone(ZoneId.systemDefault())
                .format(Instant.ofEpochMilli(lastSyncedAt))
            stringResource(R.string.footer_last_refreshed, formatted)
        } else {
            stringResource(R.string.footer_refresh_hint)
        }
        Text(
            text = syncText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.footer_ai),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun <T> SingleChoiceDialog(
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    description: @Composable (T) -> String?,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.selectableGroup()) {
                options.forEach { option ->
                    val isSelected = option == selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .selectable(
                                selected = isSelected,
                                role = Role.RadioButton,
                                onClick = { onSelect(option) },
                            )
                            .padding(horizontal = 4.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = isSelected, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = label(option),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            description(option)?.let { hint ->
                                Text(
                                    text = hint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun LocationDialog(
    settings: Settings,
    onSave: (String, Double, Double) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember(settings.placeName) { mutableStateOf(settings.placeName) }
    var latText by remember(settings.lat) { mutableStateOf(settings.lat.toString()) }
    var lonText by remember(settings.lon) { mutableStateOf(settings.lon.toString()) }

    // Decimal keyboards in German and many other locales type a comma ("52,52").
    val lat = latText.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it in -90.0..90.0 }
    val lon = lonText.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it in -180.0..180.0 }
    val canSave = lat != null && lon != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sec_location)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.place_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = latText,
                        onValueChange = { latText = it },
                        label = { Text(stringResource(R.string.latitude)) },
                        singleLine = true,
                        isError = latText.isNotBlank() && lat == null,
                        supportingText = if (latText.isNotBlank() && lat == null) {
                            { Text(stringResource(R.string.latitude_range)) }
                        } else {
                            null
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = lonText,
                        onValueChange = { lonText = it },
                        label = { Text(stringResource(R.string.longitude)) },
                        singleLine = true,
                        isError = lonText.isNotBlank() && lon == null,
                        supportingText = if (lonText.isNotBlank() && lon == null) {
                            { Text(stringResource(R.string.longitude_range)) }
                        } else {
                            null
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
        confirmButton = {
            FilledTonalButton(
                onClick = { if (lat != null && lon != null) onSave(name.trim(), lat, lon) },
                enabled = canSave,
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
    )
}

@Composable
private fun FlightApiKeyDialog(
    initialProvider: FlightProvider,
    hasExistingKey: Boolean,
    existingHint: String?,
    onSave: (FlightProvider, String?) -> Unit,
    onRemove: (FlightProvider) -> Unit,
    onDismiss: () -> Unit,
) {
    var provider by remember(initialProvider) { mutableStateOf(initialProvider) }
    var keyInput by remember { mutableStateOf("") }
    var reveal by remember { mutableStateOf(false) }

    val cleanKey = keyInput.trim()
    val canSave = cleanKey.length >= 8 || (hasExistingKey && cleanKey.isEmpty() && provider != initialProvider)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.live_flight)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.flight_dialog_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(Modifier.selectableGroup()) {
                    FlightProvider.entries.forEach { option ->
                        val selected = option == provider
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .selectable(
                                    selected = selected,
                                    role = Role.RadioButton,
                                    onClick = { provider = option },
                                )
                                .padding(horizontal = 2.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = selected, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(option.hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it },
                    label = {
                        Text(
                            if (hasExistingKey) stringResource(R.string.flight_key_replace, provider.label, existingHint.orEmpty())
                            else stringResource(R.string.flight_key_new, provider.label),
                        )
                    },
                    singleLine = true,
                    visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        TextButton(onClick = { reveal = !reveal }) {
                            Text(stringResource(if (reveal) R.string.action_hide else R.string.action_show))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (hasExistingKey) {
                    TextButton(onClick = { onRemove(provider) }) { Text(stringResource(R.string.action_remove)) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        },
        confirmButton = {
            FilledTonalButton(
                onClick = { onSave(provider, cleanKey.takeIf { it.isNotEmpty() }) },
                enabled = canSave,
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
    )
}

/** "Deutsch", "English", or "Follow phone (Français)": language names are shown in their own language. */
@Composable
private fun languageLabel(language: AppLanguage): String = when (val tag = language.tag) {
    null -> stringResource(R.string.lang_follow_phone_value, Lang.nativeName(Lang.systemLocale()))
    else -> Lang.nativeName(Locale.forLanguageTag(tag))
}

/** Yellow note when the phone's language has no Dayline translation: offer AI summaries in it, or a language. */
@Composable
private fun UnsupportedLanguageNote(
    phoneLanguage: String,
    aiInPhoneLanguage: Boolean,
    shape: Shape,
    containerColor: Color,
    dark: Boolean,
    onAiInPhoneLanguage: (Boolean) -> Unit,
    onChoose: () -> Unit,
) {
    val warn = if (dark) Color(0xFFFFD54F) else Color(0xFF7A5C00)
    Surface(shape = shape, color = containerColor, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Rounded.Warning, contentDescription = null, tint = warn)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.lang_unsupported_title, phoneLanguage), style = MaterialTheme.typography.bodyLarge, color = warn)
                    Spacer(Modifier.height(2.dp))
                    Text(stringResource(R.string.lang_unsupported_body, phoneLanguage), style = MaterialTheme.typography.bodyMedium, color = warn)
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .toggleable(value = aiInPhoneLanguage, role = Role.Switch, onValueChange = onAiInPhoneLanguage)
                    .padding(start = 40.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.lang_ai_in_phone_language, phoneLanguage), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.lang_ai_in_phone_language_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(checked = aiInPhoneLanguage, onCheckedChange = null)
            }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                TextButton(onClick = onChoose) { Text(stringResource(R.string.lang_choose)) }
            }
        }
    }
}

@Composable
private fun labelDesc(@StringRes label: Int, @StringRes description: Int): String =
    stringResource(R.string.fmt_label_desc, stringResource(label), stringResource(description))

@Composable
private fun backgroundSummary(settings: Settings, glassAmount: Float): String = when (settings.background) {
    Background.TRANSPARENT -> stringResource(R.string.bg_transparent)
    Background.BLACK -> if (settings.solidUseTheme) {
        stringResource(R.string.bg_summary_solid_theme, stringResource(settings.solidThemeTone.label))
    } else {
        stringResource(R.string.bg_summary_solid_custom, GlassBackdrop.formatHex(settings.solidColor))
    }
    Background.GLASS -> stringResource(R.string.bg_summary_glass, stringResource(settings.glassStyle.label), (glassAmount * 100).roundToInt())
}

@StringRes
private fun summaryDescription(summary: SummaryLength): Int = when (summary) {
    SummaryLength.OFF -> R.string.summary_desc_off
    SummaryLength.ONE -> R.string.summary_desc_one
    SummaryLength.COMPACT -> R.string.summary_desc_compact
    SummaryLength.FULL -> R.string.summary_desc_full
}

@StringRes
private fun summaryOptionHint(summary: SummaryLength): Int = when (summary) {
    SummaryLength.OFF -> R.string.summary_hint_off
    SummaryLength.ONE -> R.string.summary_hint_one
    SummaryLength.COMPACT -> R.string.summary_hint_compact
    SummaryLength.FULL -> R.string.summary_hint_full
}

@Composable
private fun refreshDescription(hours: Int): String = when (hours) {
    1 -> stringResource(R.string.refresh_hourly)
    24 -> stringResource(R.string.refresh_daily)
    else -> stringResource(R.string.refresh_every_hours, hours)
}
