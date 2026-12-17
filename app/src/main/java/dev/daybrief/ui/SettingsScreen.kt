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
            scope.launch { snackbarHostState.showSnackbar("Calendar connected · refreshing widget") }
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
        nanoProgressText = "Starting download…"
        scope.launch {
            try {
                AiBrief.download().collect { dl ->
                    when (dl) {
                        is DownloadStatus.DownloadStarted -> {
                            val totalMb = dl.bytesToDownload / (1024 * 1024)
                            nanoProgressText = if (totalMb > 0) "Downloading ($totalMb MB)…" else "Downloading…"
                        }
                        is DownloadStatus.DownloadProgress -> {
                            val mb = dl.totalBytesDownloaded / (1024 * 1024)
                            nanoProgressText = "Downloading · $mb MB"
                        }
                        DownloadStatus.DownloadCompleted -> {
                            nanoProgressText = null
                            nanoStatus = NanoAvailability.AVAILABLE
                            RefreshWorker.runNow(context, forceAi = true)
                            snackbarHostState.showSnackbar("Gemini Nano ready · generating brief")
                        }
                        is DownloadStatus.DownloadFailed -> {
                            nanoProgressText = null
                            nanoStatus = AiBrief.checkStatus()
                            snackbarHostState.showSnackbar("Download failed: ${dl.e.message ?: "try again later"}")
                        }
                    }
                }
            } catch (t: Throwable) {
                nanoProgressText = null
                nanoStatus = AiBrief.checkStatus()
                snackbarHostState.showSnackbar("Download failed: ${t.message ?: "error"}")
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
            scope.launch { snackbarHostState.showSnackbar("Refreshing widget…") }
        },
        onNanoAction = {
            when (nanoStatus) {
                NanoAvailability.DOWNLOADABLE -> startNanoDownload()
                NanoAvailability.AVAILABLE -> {
                    RefreshWorker.runNow(context, forceAi = true)
                    scope.launch { snackbarHostState.showSnackbar("Regenerating Gemini Nano brief…") }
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
                    newKey == "" -> "Flight API key removed"
                    newKey != null -> "${provider.label} key saved securely"
                    else -> "Flight provider set to ${provider.label}"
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
    var liveGlassAmount by remember { mutableFloatStateOf(settings.glassAmount) }
    LaunchedEffect(settings.glassAmount) { liveGlassAmount = settings.glassAmount }
    // Google AI Studio (BYOK): masked key hint and the outcome of the latest cloud summary.
    var geminiKey by remember { mutableStateOf(SecretStore.get(context, SecretStore.KEY_GEMINI_API)) }
    var cloudStatus by remember { mutableStateOf(CloudBrief.loadStatus(context)) }
    LaunchedEffect(lastSyncedAt, settings.cloudModel, settings.aiEngine) { cloudStatus = CloudBrief.loadStatus(context) }
    val regenerate = { RefreshWorker.runNow(context, forceAi = true) }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = screenBackground,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            LargeTopAppBar(
                title = { Text("Dayline") },
                actions = {
                    IconButton(onClick = onRefreshNow) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh widget",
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

            item(key = "sec_background") {
                SectionHeader("Background")
                BackgroundPreviewCard(
                    settings = settings,
                    liveGlassAmount = liveGlassAmount,
                )
                Spacer(Modifier.height(10.dp))
                SettingsGroup(itemBackground = itemBackground) {
                    item { shape, containerColor ->
                        ValueRow(
                            icon = SettingIcon.Drawable(R.drawable.ic_setting_palette),
                            title = "Widget background",
                            subtitle = backgroundSummary(settings, liveGlassAmount),
                            shape = shape,
                            containerColor = containerColor,
                            onClick = { activeDialog = ActiveDialog.BACKGROUND },
                        )
                    }

                    if (settings.background == Background.BLACK) {
                        item { shape, containerColor ->
                            SwitchRow(
                                icon = SettingIcon.Drawable(R.drawable.ic_setting_glass),
                                title = "Use Android theme",
                                subtitle = "Match your wallpaper Material You color",
                                checked = settings.solidUseTheme,
                                shape = shape,
                                containerColor = containerColor,
                                onCheckedChange = { v -> onUpdate { it.copy(solidUseTheme = v) } },
                            )
                        }
                        if (settings.solidUseTheme) {
                            item { shape, containerColor ->
                                val themeColor = GlassBackdrop.resolveThemeColor(context, settings.solidThemeTone)
                                ColorRow(
                                    icon = SettingIcon.Drawable(R.drawable.ic_setting_palette),
                                    title = "Theme tone",
                                    subtitle = "${settings.solidThemeTone.label} · ${settings.solidThemeTone.description}",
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
                                    title = "Background color",
                                    subtitle = presetNameOrHex(settings.solidColor, SOLID_COLOR_PRESETS),
                                    swatch = Color(settings.solidColor or 0xFF000000.toInt()),
                                    shape = shape,
                                    containerColor = containerColor,
                                    onClick = { activeDialog = ActiveDialog.SOLID_COLOR },
                                )
                            }
                        }
                    }

                    if (settings.background == Background.GLASS) {
                        item { shape, containerColor ->
                            ValueRow(
                                icon = SettingIcon.Drawable(R.drawable.ic_setting_glass),
                                title = "Glass type",
                                subtitle = "${settings.glassStyle.label} · ${settings.glassStyle.description}",
                                shape = shape,
                                containerColor = containerColor,
                                onClick = { activeDialog = ActiveDialog.GLASS_STYLE },
                            )
                        }
                        item { shape, containerColor ->
                            ColorRow(
                                icon = SettingIcon.Drawable(R.drawable.ic_setting_palette),
                                title = "Glass color",
                                subtitle = presetNameOrHex(settings.glassColor, GLASS_COLOR_PRESETS),
                                swatch = Color(settings.glassColor or 0xFF000000.toInt()),
                                shape = shape,
                                containerColor = containerColor,
                                onClick = { activeDialog = ActiveDialog.GLASS_COLOR },
                            )
                        }
                        item { shape, containerColor ->
                            SliderRow(
                                icon = SettingIcon.Drawable(R.drawable.ic_setting_opacity),
                                title = "Glass amount",
                                valueLabel = "${(liveGlassAmount * 100).roundToInt()}%",
                                value = liveGlassAmount,
                                valueRange = 0.15f..0.90f,
                                shape = shape,
                                containerColor = containerColor,
                                onValueChange = { liveGlassAmount = it },
                                onValueChangeFinished = {
                                    val committed = liveGlassAmount
                                    onUpdate { it.copy(glassAmount = committed) }
                                },
                            )
                        }
                    }
                }
            }

            item(key = "sec_display") {
                SectionHeader("Display")
                SettingsGroup(itemBackground = itemBackground) {
                    item { shape, containerColor ->
                        SwitchRow(
                            icon = SettingIcon.Drawable(R.drawable.ic_setting_weather),
                            title = "Weather",
                            subtitle = "Current temperature and sky icon",
                            checked = settings.showWeather,
                            shape = shape,
                            containerColor = containerColor,
                            onCheckedChange = { v -> onUpdate { it.copy(showWeather = v) } },
                        )
                    }
                    item { shape, containerColor ->
                        ValueRow(
                            icon = SettingIcon.Drawable(R.drawable.ic_setting_thermostat),
                            title = "Temperature unit",
                            subtitle = "${settings.tempUnit.label} (${settings.tempUnit.symbol})",
                            enabled = settings.showWeather,
                            shape = shape,
                            containerColor = containerColor,
                            onClick = { activeDialog = ActiveDialog.TEMP_UNIT },
                        )
                    }
                    item { shape, containerColor ->
                        SwitchRow(
                            icon = SettingIcon.Drawable(R.drawable.ic_setting_weather),
                            title = "Air quality (AQI)",
                            subtitle = "US AQI from Open-Meteo (free, no key)",
                            checked = settings.showAqi,
                            shape = shape,
                            containerColor = containerColor,
                            onCheckedChange = { v -> onUpdate { it.copy(showAqi = v) } },
                        )
                    }
                    item { shape, containerColor ->
                        SwitchRow(
                            icon = SettingIcon.Drawable(R.drawable.ic_setting_weather),
                            title = "Wind & direction",
                            subtitle = "Current wind speed and compass bearing",
                            checked = settings.showWind,
                            shape = shape,
                            containerColor = containerColor,
                            onCheckedChange = { v -> onUpdate { it.copy(showWind = v) } },
                        )
                    }
                    item { shape, containerColor ->
                        SwitchRow(
                            icon = SettingIcon.Drawable(R.drawable.ic_setting_dots),
                            title = "30-day dot grid",
                            subtitle = "Busy-day dots and count ahead",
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
                                title = "Busy dot color",
                                subtitle = if (settings.dotUseTheme) "Android theme" else presetNameOrHex(settings.dotColor, ACCENT_COLOR_PRESETS),
                                swatch = busySwatch,
                                shape = shape,
                                containerColor = containerColor,
                                onClick = { activeDialog = ActiveDialog.DOT_COLOR },
                            )
                        }
                        item { shape, containerColor ->
                            ValueRow(
                                icon = SettingIcon.Drawable(R.drawable.ic_setting_cake),
                                title = "Birthday marker",
                                subtitle = settings.birthdayStyle.label,
                                shape = shape,
                                containerColor = containerColor,
                                onClick = { activeDialog = ActiveDialog.BIRTHDAY_STYLE },
                            )
                        }
                        item { shape, containerColor ->
                            ColorRow(
                                icon = SettingIcon.Drawable(R.drawable.ic_setting_palette),
                                title = "Birthday color",
                                subtitle = if (settings.birthdayUseTheme) "Android theme" else presetNameOrHex(settings.birthdayColor, ACCENT_COLOR_PRESETS),
                                swatch = bdaySwatch,
                                shape = shape,
                                containerColor = containerColor,
                                onClick = { activeDialog = ActiveDialog.BIRTHDAY_COLOR },
                            )
                        }
                        item { shape, containerColor ->
                            ValueRow(
                                icon = SettingIcon.Drawable(R.drawable.ic_setting_flight),
                                title = "Flight marker",
                                subtitle = settings.flightMarkerStyle.label,
                                shape = shape,
                                containerColor = containerColor,
                                onClick = { activeDialog = ActiveDialog.FLIGHT_STYLE },
                            )
                        }
                        item { shape, containerColor ->
                            ColorRow(
                                icon = SettingIcon.Drawable(R.drawable.ic_setting_palette),
                                title = "Flight marker color",
                                subtitle = if (settings.flightUseTheme) "Android theme" else presetNameOrHex(settings.flightColor, ACCENT_COLOR_PRESETS),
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
                            title = "UT1 − UTC offset",
                            subtitle = "Earth rotation offset from IERS",
                            checked = settings.showUt1,
                            shape = shape,
                            containerColor = containerColor,
                            onCheckedChange = { v -> onUpdate { it.copy(showUt1 = v) } },
                        )
                    }
                }
            }

            item(key = "sec_brief") {
                SectionHeader("Brief & sync")
                SettingsGroup(itemBackground = itemBackground) {
                    item { shape, containerColor ->
                        SwitchRow(
                            icon = SettingIcon.Drawable(R.drawable.ic_setting_glass),
                            title = "AI summary",
                            subtitle = when (settings.aiEngine) {
                                AiEngine.ON_DEVICE -> "Summarize upcoming events with Gemini Nano on this device"
                                AiEngine.AUTO -> "Gemini Nano on this device; your AI Studio model as fallback"
                                AiEngine.CLOUD -> "Summarize upcoming events with your Google AI Studio model"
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
                                title = "AI engine",
                                subtitle = "${settings.aiEngine.label} · ${settings.aiEngine.description}",
                                shape = shape,
                                containerColor = containerColor,
                                onClick = { activeDialog = ActiveDialog.AI_ENGINE },
                            )
                        }
                        if (settings.aiEngine != AiEngine.CLOUD) {
                            item { shape, containerColor ->
                                val statusSubtitle = nanoProgressText ?: when (nanoStatus) {
                                    NanoAvailability.AVAILABLE -> "Ready on this device · tap to regenerate"
                                    NanoAvailability.DOWNLOADABLE -> "Model download required · tap to download"
                                    NanoAvailability.DOWNLOADING -> "Downloading Gemini Nano…"
                                    NanoAvailability.UNAVAILABLE -> "Unavailable on this device · using standard summary"
                                    null -> "Checking Gemini Nano availability…"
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
                                    title = "Google AI Studio key",
                                    subtitle = SecretStore.maskedHint(geminiKey)?.let { "Saved ($it) · encrypted on this device" }
                                        ?: "Tap to add your Gemini API key",
                                    shape = shape,
                                    containerColor = containerColor,
                                    onClick = { activeDialog = ActiveDialog.GEMINI_KEY },
                                )
                            }
                            item { shape, containerColor ->
                                val status = cloudStatus
                                val statusText = when {
                                    status == null -> null
                                    status.ok -> "${status.message} " + java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(status.at))
                                    else -> status.message
                                }
                                ValueRow(
                                    icon = SettingIcon.Drawable(R.drawable.ic_setting_summary),
                                    title = "Cloud model",
                                    subtitle = when {
                                        geminiKey.isNullOrBlank() -> "Add a key first"
                                        settings.cloudModel.isBlank() -> "Tap to choose from your available models"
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
                            title = "Brief",
                            subtitle = "${settings.briefMode.label} · ${settings.briefMode.description}",
                            shape = shape,
                            containerColor = containerColor,
                            onClick = { activeDialog = ActiveDialog.BRIEF_MODE },
                        )
                    }
                    if (settings.briefMode == BriefMode.OFF) {
                        item { shape, containerColor ->
                            SwitchRow(
                                icon = SettingIcon.Drawable(R.drawable.ic_setting_dots),
                                title = "Dots on the side",
                                subtitle = if (settings.dotsBeside) {
                                    "Large 30-day grid on the right; weather details fill the left"
                                } else {
                                    "Dots stay under the date; weather details fill the right"
                                },
                                checked = settings.dotsBeside,
                                enabled = settings.showDots,
                                shape = shape,
                                containerColor = containerColor,
                                onCheckedChange = { v -> onUpdate { it.copy(dotsBeside = v) } },
                            )
                        }
                    } else {
                        item { shape, containerColor ->
                            ValueRow(
                                icon = SettingIcon.Drawable(R.drawable.ic_setting_summary),
                                title = "Summary length",
                                subtitle = summaryDescription(settings.summary),
                                shape = shape,
                                containerColor = containerColor,
                                onClick = { activeDialog = ActiveDialog.SUMMARY },
                            )
                        }
                    }
                    item { shape, containerColor ->
                        ValueRow(
                            icon = SettingIcon.Drawable(R.drawable.ic_setting_schedule),
                            title = "Refresh interval",
                            subtitle = refreshDescription(settings.refreshHours),
                            shape = shape,
                            containerColor = containerColor,
                            onClick = { activeDialog = ActiveDialog.REFRESH },
                        )
                    }
                    item { shape, containerColor ->
                        SwitchRow(
                            icon = SettingIcon.Vector(Icons.Rounded.DateRange),
                            title = "Include public holidays",
                            subtitle = "Show regional and religious holidays in dots and brief",
                            checked = settings.showHolidays,
                            shape = shape,
                            containerColor = containerColor,
                            onCheckedChange = { v -> onUpdate { it.copy(showHolidays = v) } },
                        )
                    }
                    item { shape, containerColor ->
                        SwitchRow(
                            icon = SettingIcon.Drawable(R.drawable.ic_setting_flight),
                            title = "Flight context card",
                            subtitle = "Takes over within 3 hours of departure",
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
                                title = "Live flight status (BYOK)",
                                subtitle = if (flightKeyHint != null) {
                                    "${settings.flightProvider.label} connected ($flightKeyHint) · delays & gates"
                                } else {
                                    "Optional · Aviationstack or AeroDataBox key for live delays"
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
                            title = "Now Playing bubble",
                            subtitle = "Alternates with busy days for playing media & Pixel Now Playing (15s / 5s)",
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
                                title = "Notification access",
                                subtitle = when {
                                    !hasNotificationAccess -> "Tap to enable Notification Access for Now Playing"
                                    activeNowPlaying != null -> "Playing: ${activeNowPlaying.displayText()}"
                                    else -> "Connected · watches active media & Pixel Now Playing"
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
                SectionHeader("Interactions")
                SettingsGroup(itemBackground = itemBackground) {
                    item { shape, containerColor ->
                        SwitchRow(
                            icon = SettingIcon.Vector(Icons.Rounded.DateRange),
                            title = "Tap events to open",
                            subtitle = "Open calendar event details from the brief",
                            checked = settings.tapRows,
                            shape = shape,
                            containerColor = containerColor,
                            onCheckedChange = { v -> onUpdate { it.copy(tapRows = v) } },
                        )
                    }
                    item { shape, containerColor ->
                        SwitchRow(
                            icon = SettingIcon.Drawable(R.drawable.ic_setting_touch),
                            title = "Tap dots to open day",
                            subtitle = "Small targets; off by default to prevent mistaps",
                            checked = settings.tapDots,
                            enabled = settings.showDots,
                            shape = shape,
                            containerColor = containerColor,
                            onCheckedChange = { v -> onUpdate { it.copy(tapDots = v) } },
                        )
                    }
                }
            }

            item(key = "sec_location") {
                SectionHeader("Weather location")
                SettingsGroup(itemBackground = itemBackground) {
                    item { shape, containerColor ->
                        val coords = String.format(Locale.US, "%.2f, %.2f", settings.lat, settings.lon)
                        ValueRow(
                            icon = SettingIcon.Vector(Icons.Rounded.LocationOn),
                            title = settings.placeName.ifBlank { "Custom location" },
                            subtitle = coords,
                            shape = shape,
                            containerColor = containerColor,
                            onClick = { activeDialog = ActiveDialog.LOCATION },
                        )
                    }
                }
            }

            item(key = "footer") {
                SettingsFooter(lastSyncedAt = lastSyncedAt)
            }
        }
    }

    when (activeDialog) {
        ActiveDialog.BACKGROUND -> SingleChoiceDialog(
            title = "Widget background",
            options = Background.entries,
            selected = settings.background,
            label = { it.label },
            description = {
                when (it) {
                    Background.TRANSPARENT -> "Blends directly with your wallpaper"
                    Background.BLACK -> "Android Material You theme or custom color"
                    Background.GLASS -> "Classic frosted tint or glossy beveled glass"
                }
            },
            onSelect = { picked ->
                onUpdate { it.copy(background = picked) }
                activeDialog = null
            },
            onDismiss = { activeDialog = null },
        )

        ActiveDialog.SOLID_THEME_TONE -> ThemeToneDialog(
            selected = settings.solidThemeTone,
            onSelect = { picked ->
                onUpdate { it.copy(solidThemeTone = picked) }
                activeDialog = null
            },
            onDismiss = { activeDialog = null },
        )

        ActiveDialog.SOLID_COLOR -> ColorPickerDialog(
            title = "Background color",
            initialArgb = settings.solidColor,
            presets = SOLID_COLOR_PRESETS,
            onConfirm = { picked ->
                onUpdate { it.copy(solidColor = picked) }
                activeDialog = null
            },
            onDismiss = { activeDialog = null },
        )

        ActiveDialog.GLASS_STYLE -> SingleChoiceDialog(
            title = "Glass type",
            options = GlassStyle.entries,
            selected = settings.glassStyle,
            label = { it.label },
            description = { it.description },
            onSelect = { picked ->
                onUpdate { it.copy(glassStyle = picked) }
                activeDialog = null
            },
            onDismiss = { activeDialog = null },
        )

        ActiveDialog.GLASS_COLOR -> ColorPickerDialog(
            title = "Glass color",
            initialArgb = settings.glassColor,
            presets = GLASS_COLOR_PRESETS,
            onConfirm = { picked ->
                onUpdate { it.copy(glassColor = picked) }
                activeDialog = null
            },
            onDismiss = { activeDialog = null },
        )

        ActiveDialog.DOT_COLOR -> {
            val lightSurface = GlassBackdrop.isLightSurface(context, settings)
            val themeDot = GlassBackdrop.resolveThemeDotColor(context, lightSurface)
            ColorPickerDialog(
                title = "Busy dot color",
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
            title = "Birthday marker",
            options = BirthdayStyle.entries,
            selected = settings.birthdayStyle,
            label = { it.label },
            description = { it.description },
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
                title = "Birthday color",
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
            title = "Flight marker",
            options = FlightMarkerStyle.entries,
            selected = settings.flightMarkerStyle,
            label = { it.label },
            description = { it.description },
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
                title = "Flight marker color",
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
            title = "Temperature unit",
            options = TempUnit.entries,
            selected = settings.tempUnit,
            label = { "${it.label} (${it.symbol})" },
            description = {
                when (it) {
                    TempUnit.CELSIUS -> "Metric standard"
                    TempUnit.FAHRENHEIT -> "US customary"
                    TempUnit.KELVIN -> "Absolute thermodynamic scale"
                }
            },
            onSelect = { picked ->
                onUpdate { it.copy(tempUnit = picked) }
                activeDialog = null
            },
            onDismiss = { activeDialog = null },
        )

        ActiveDialog.SUMMARY -> SingleChoiceDialog(
            title = "Summary length",
            options = SummaryLength.entries,
            selected = settings.summary,
            label = { it.label },
            description = { summaryOptionHint(it) },
            onSelect = { picked ->
                onUpdate { it.copy(summary = picked) }
                activeDialog = null
            },
            onDismiss = { activeDialog = null },
        )

        ActiveDialog.BRIEF_MODE -> SingleChoiceDialog(
            title = "Brief",
            options = BriefMode.entries,
            selected = settings.briefMode,
            label = { it.label },
            description = { it.description },
            onSelect = { picked ->
                onUpdate { it.copy(briefMode = picked) }
                activeDialog = null
            },
            onDismiss = { activeDialog = null },
        )

        ActiveDialog.AI_ENGINE -> SingleChoiceDialog(
            title = "AI engine",
            options = AiEngine.entries,
            selected = settings.aiEngine,
            label = { it.label },
            description = { it.description },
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
            title = "Refresh interval",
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
                Text("Privacy", style = MaterialTheme.typography.bodyLarge, color = warn)
                Spacer(Modifier.height(2.dp))
                Text(
                    "Cloud summaries send the titles and dates of your next upcoming calendar events to Google's " +
                        "Gemini API. On AI Studio's free tier, Google may use that content to improve its products. " +
                        "Choose On-device to keep everything on this phone.",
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
                    text = "Calendar access needed",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Allow read-only calendar access so the widget can show upcoming events and your 30-day dot grid.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                Button(onClick = onGrant) {
                    Text("Allow access")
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
                .withZone(ZoneId.systemDefault())
                .format(Instant.ofEpochMilli(lastSyncedAt))
            "Last refreshed at $formatted. Opening this screen or tapping refresh updates the widget immediately."
        } else {
            "Opening this screen or tapping refresh updates the widget immediately."
        }
        Text(
            text = syncText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "On-device summaries use Gemini Nano when available and fall back to your calendar automatically. Coming next: Gmail sync and optional cloud API key fallback.",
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
    label: (T) -> String,
    description: (T) -> String?,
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
                Text("Cancel")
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

    val lat = latText.trim().toDoubleOrNull()?.takeIf { it in -90.0..90.0 }
    val lon = lonText.trim().toDoubleOrNull()?.takeIf { it in -180.0..180.0 }
    val canSave = lat != null && lon != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Weather location") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Place name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = latText,
                        onValueChange = { latText = it },
                        label = { Text("Latitude") },
                        singleLine = true,
                        isError = latText.isNotBlank() && lat == null,
                        supportingText = if (latText.isNotBlank() && lat == null) {
                            { Text("−90 to 90") }
                        } else {
                            null
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = lonText,
                        onValueChange = { lonText = it },
                        label = { Text("Longitude") },
                        singleLine = true,
                        isError = lonText.isNotBlank() && lon == null,
                        supportingText = if (lonText.isNotBlank() && lon == null) {
                            { Text("−180 to 180") }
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
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        confirmButton = {
            FilledTonalButton(
                onClick = { if (lat != null && lon != null) onSave(name.trim(), lat, lon) },
                enabled = canSave,
            ) {
                Text("Save")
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
        title = { Text("Live flight status (BYOK)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Encrypted in Android Keystore. Only your public flight number is queried within 3 hours of departure for delays, gates, and live status.",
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
                                    text = option.hint,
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
                            if (hasExistingKey) "Replace ${provider.label} key ($existingHint)"
                            else "${provider.label} API key",
                        )
                    },
                    singleLine = true,
                    visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        TextButton(onClick = { reveal = !reveal }) {
                            Text(if (reveal) "Hide" else "Show")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (hasExistingKey) {
                    TextButton(onClick = { onRemove(provider) }) { Text("Remove") }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
        confirmButton = {
            FilledTonalButton(
                onClick = { onSave(provider, cleanKey.takeIf { it.isNotEmpty() }) },
                enabled = canSave,
            ) {
                Text("Save")
            }
        },
    )
}

private fun backgroundSummary(settings: Settings, glassAmount: Float): String = when (settings.background) {
    Background.TRANSPARENT -> "Transparent"
    Background.BLACK -> if (settings.solidUseTheme) {
        "Solid color · Android theme (${settings.solidThemeTone.label})"
    } else {
        "Solid color · ${GlassBackdrop.formatHex(settings.solidColor)}"
    }
    Background.GLASS -> "Tinted glass · ${settings.glassStyle.label} (${(glassAmount * 100).roundToInt()}%)"
}

private fun summaryDescription(summary: SummaryLength): String = when (summary) {
    SummaryLength.OFF -> "Off"
    SummaryLength.ONE -> "One line · next upcoming item"
    SummaryLength.COMPACT -> "Compact · up to 3 items"
    SummaryLength.FULL -> "Full · up to 6 items"
}

private fun summaryOptionHint(summary: SummaryLength): String = when (summary) {
    SummaryLength.OFF -> "Hide the outlook paragraph"
    SummaryLength.ONE -> "Next upcoming item only"
    SummaryLength.COMPACT -> "Up to 3 upcoming items"
    SummaryLength.FULL -> "Up to 6 upcoming items"
}

private fun refreshDescription(hours: Int): String = when (hours) {
    1 -> "Every hour"
    24 -> "Daily"
    else -> "Every $hours hours"
}
