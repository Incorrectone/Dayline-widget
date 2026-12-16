package dev.daybrief.widget

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import dev.daybrief.R
import dev.daybrief.data.Background
import dev.daybrief.data.BirthdayStyle
import dev.daybrief.data.Brief
import dev.daybrief.data.BriefRow
import dev.daybrief.data.BriefView
import dev.daybrief.data.Event
import dev.daybrief.data.FlightMarkerStyle
import dev.daybrief.data.GlassStyle
import dev.daybrief.data.LiveFlightStatus
import dev.daybrief.data.Settings
import dev.daybrief.data.SettingsStore
import dev.daybrief.data.Snapshot
import dev.daybrief.data.SnapshotStore
import dev.daybrief.data.TempUnit
import dev.daybrief.data.Ut1Source
import dev.daybrief.data.Weather
import dev.daybrief.ui.MainActivity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.roundToInt

private val ON_LEAF_DAY = Color(0xFF101418)

private fun style(size: Int, color: Color, weight: FontWeight = FontWeight.Normal) =
    TextStyle(color = ColorProvider(color), fontSize = size.sp, fontWeight = weight)

private val STAMP = longPreferencesKey("stamp")

private enum class LayoutMode {
    WIDE_THIN,    // Main hero 4x1 / 5x1 layout
    WIDE_MEDIUM,  // 4x2 / 5x2 wide layout (reference: Wide)
    LARGE,        // 4x3+ / 5x3+ dashboard layout (reference: Large)
    TALL,         // Narrow & tall column (reference: Tall)
    SMALL,        // Compact 2x1 / 2x2 / 3x2 (reference: Small)
}

class DayBriefWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val stamp = currentState(STAMP) ?: 0L                    // changes after each refresh, so the widget redraws
            val snap = remember(stamp) { SnapshotStore.load(context) }
            val settings by SettingsStore.flow(context).collectAsState(initial = Settings())
            Content(snap, settings)
        }
    }

    companion object {
        /** Redraws every placed Day Brief widget with the newest snapshot. */
        suspend fun refreshAll(context: Context) {
            val now = System.currentTimeMillis()
            GlanceAppWidgetManager(context).getGlanceIds(DayBriefWidget::class.java).forEach { id ->
                updateAppWidgetState(context, id) { it[STAMP] = now }
                DayBriefWidget().update(context, id)
            }
        }
    }
}

@Composable
private fun Content(snap: Snapshot, st: Settings) {
    val context = LocalContext.current
    val size = LocalSize.current
    val now = System.currentTimeMillis()
    val zone = ZoneId.systemDefault()
    val view = Brief.build(snap, st, now, zone)
    val palette = GlassBackdrop.paletteFor(context, st)

    val liquidBitmap = if (st.background == Background.GLASS && st.glassStyle == GlassStyle.LIQUID) {
        remember(size.width, size.height, st.glassColor, st.glassAmount, st.glassIor) {
            GlassBackdrop.renderLiquidGlass(
                widthDp = size.width.value,
                heightDp = size.height.value,
                tintArgb = st.glassColor,
                amount = st.glassAmount,
                ior = st.glassIor,
            )
        }
    } else {
        null
    }

    val ground = when (st.background) {
        Background.TRANSPARENT -> GlanceModifier
        Background.BLACK -> GlanceModifier.background(GlassBackdrop.resolveSolidColor(context, st))
        Background.GLASS -> when (st.glassStyle) {
            GlassStyle.CLASSIC -> GlanceModifier.background(
                Color(st.glassColor or 0xFF000000.toInt()).copy(alpha = st.glassAmount),
            )
            GlassStyle.LIQUID -> GlanceModifier
        }
    }

    val mode = when {
        size.width >= 300.dp && size.height < 170.dp -> LayoutMode.WIDE_THIN
        size.width >= 300.dp && size.height < 270.dp -> LayoutMode.WIDE_MEDIUM
        size.width >= 300.dp -> LayoutMode.LARGE
        size.height >= 220.dp -> LayoutMode.TALL
        else -> LayoutMode.SMALL
    }

    val horizontal = when (mode) {
        LayoutMode.WIDE_THIN, LayoutMode.WIDE_MEDIUM, LayoutMode.LARGE -> 18.dp
        LayoutMode.TALL, LayoutMode.SMALL -> if (size.width < 190.dp) 12.dp else 14.dp
    }
    val vertical = when (mode) {
        LayoutMode.WIDE_THIN -> if (size.height < 140.dp) 10.dp else 14.dp
        LayoutMode.WIDE_MEDIUM, LayoutMode.LARGE -> 16.dp
        LayoutMode.TALL -> 14.dp
        LayoutMode.SMALL -> if (size.height < 130.dp) 10.dp else 13.dp
    }
    val innerW = (size.width - horizontal * 2).coerceAtLeast(80.dp)
    val contentH = (size.height - vertical * 2).coerceAtLeast(64.dp)

    Box(
        GlanceModifier.fillMaxSize().then(ground).cornerRadius(24.dp)
            .clickable(actionStartActivity<MainActivity>()),   // a tap anywhere else opens the app
    ) {
        if (liquidBitmap != null) {
            Image(
                provider = ImageProvider(liquidBitmap),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = GlanceModifier.fillMaxSize(),
            )
        }
        Box(GlanceModifier.fillMaxSize().padding(horizontal = horizontal, vertical = vertical)) {
            when (mode) {
                LayoutMode.WIDE_THIN -> WideThinLayout(snap, st, view, palette, now, zone, innerW, contentH, size.height < 140.dp)
                LayoutMode.WIDE_MEDIUM -> WideMediumLayout(snap, st, view, palette, now, zone, innerW)
                LayoutMode.LARGE -> LargeLayout(snap, st, view, palette, now, zone, innerW)
                LayoutMode.TALL -> TallLayout(snap, st, view, palette, now, zone, innerW)
                LayoutMode.SMALL -> SmallLayout(snap, st, view, palette, now, zone, innerW, size.height)
            }
        }
    }
}

/** Main hero layout (4x1 / 5x1): two columns with 2x15 dots on the left and centered flight/brief on the right. */
@Composable
private fun WideThinLayout(
    snap: Snapshot,
    st: Settings,
    view: BriefView,
    palette: WidgetPalette,
    now: Long,
    zone: ZoneId,
    innerW: Dp,
    contentH: Dp,
    compact: Boolean,
) {
    val leftW = (innerW.value * 0.46f).coerceIn(146f, 220f).dp
    Row(GlanceModifier.fillMaxSize()) {
        DayColumn(snap, st, view, palette, now, zone, leftW, compact, GlanceModifier.width(leftW).fillMaxHeight())
        Spacer(GlanceModifier.width(12.dp))
        BriefColumn(
            view = view,
            st = st,
            palette = palette,
            compact = compact,
            cardHeight = contentH,
            includeFlight = true,
            includeOutlook = true,
            badgeIcons = false,
            narrowFlight = false,
            modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
        )
    }
}

/** Wide 4x2 / 5x2 layout (reference: Wide): rich left weather/place/dots column + right brief with icon badges. */
@Composable
private fun WideMediumLayout(
    snap: Snapshot,
    st: Settings,
    view: BriefView,
    palette: WidgetPalette,
    now: Long,
    zone: ZoneId,
    innerW: Dp,
) {
    val leftW = (innerW.value * 0.42f).coerceIn(138f, 200f).dp
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val locale = Locale.getDefault()
    val w = snap.weather
    val busy = view.busyDays

    Row(GlanceModifier.fillMaxSize()) {
        // Grouped into sub-columns so direct children stay well under Glance's 10-child Column limit.
        Column(GlanceModifier.width(leftW).fillMaxHeight()) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Leaf(today, palette)
                    Spacer(GlanceModifier.width(10.dp))
                    Column {
                        Text(DateTimeFormatter.ofPattern("EEE", locale).format(today), style = style(15, palette.ink, FontWeight.Bold), maxLines = 1)
                        if (st.showWeather && w != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Image(ImageProvider(skyIcon(w)), contentDescription = skyWord(w.code), modifier = GlanceModifier.size(16.dp))
                                Spacer(GlanceModifier.width(4.dp))
                                Text(degrees(w.tempC, st.tempUnit), style = style(15, palette.ink, FontWeight.Bold), maxLines = 1)
                            }
                        }
                    }
                }
                if (st.showWeather && w != null) {
                    val cond = if (w.hiC != null && w.loC != null) skyWord(w.code) + " · " + hiLo(w.hiC, w.loC, st.tempUnit) else skyWord(w.code)
                    Text(cond, style = style(11, palette.soft), maxLines = 1, modifier = GlanceModifier.padding(top = 6.dp))
                    if (st.placeName.isNotBlank()) {
                        Text(st.placeName, style = style(11, palette.soft), maxLines = 1)
                    }
                }
            }
            if (st.showDots && busy != null) {
                Column(GlanceModifier.padding(top = 8.dp)) {
                    Text(busyWords(busy.size), style = style(11, palette.accent, FontWeight.Bold), maxLines = 1, modifier = GlanceModifier.padding(bottom = 4.dp))
                    Dots(
                        busy = busy,
                        birthdays = view.birthdayDays,
                        flights = view.flightDays,
                        birthdayStyle = st.birthdayStyle,
                        flightStyle = st.flightMarkerStyle,
                        today = today,
                        zone = zone,
                        tappable = st.tapDots,
                        room = leftW,
                        cols = 10,
                        palette = palette,
                    )
                }
            }
            Spacer(GlanceModifier.defaultWeight())
            val ut1 = if (st.showUt1) Ut1Source.at(snap.ut1, now) else null
            if (ut1 != null) Text("UT1 − UTC " + signed(ut1, 3) + " s", style = style(10, palette.soft), maxLines = 1)
        }
        Spacer(GlanceModifier.width(14.dp))
        BriefColumn(
            view = view,
            st = st,
            palette = palette,
            compact = false,
            cardHeight = 96.dp,
            includeFlight = true,
            includeOutlook = true,
            badgeIcons = true,
            narrowFlight = false,
            modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
        )
    }
}

/**
 * Large 4x3+ dashboard layout (reference: Large):
 * Left column holds date, weather, place, 3x10 dots, AI/outlook summary, active flight card, and UT1;
 * Right column is a clean full-height schedule list (headline + upcoming events with icon badges).
 */
@Composable
private fun LargeLayout(
    snap: Snapshot,
    st: Settings,
    view: BriefView,
    palette: WidgetPalette,
    now: Long,
    zone: ZoneId,
    innerW: Dp,
) {
    val leftW = (innerW.value * 0.44f).coerceIn(146f, 216f).dp
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val locale = Locale.getDefault()
    val w = snap.weather
    val busy = view.busyDays

    Row(GlanceModifier.fillMaxSize()) {
        // Grouped into sub-columns (<= 6 direct children) so Glance never drops items past child #10.
        Column(GlanceModifier.width(leftW).fillMaxHeight()) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Leaf(today, palette)
                    Spacer(GlanceModifier.width(10.dp))
                    Text(DateTimeFormatter.ofPattern("EEEE", locale).format(today), style = style(14, palette.soft, FontWeight.Medium), maxLines = 1)
                }
                if (st.showWeather && w != null) {
                    Row(GlanceModifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Image(ImageProvider(skyIcon(w)), contentDescription = skyWord(w.code), modifier = GlanceModifier.size(20.dp))
                        Spacer(GlanceModifier.width(6.dp))
                        Text(degrees(w.tempC, st.tempUnit), style = style(19, palette.ink, FontWeight.Bold), maxLines = 1)
                    }
                    val cond = if (w.hiC != null && w.loC != null) skyWord(w.code) + " · " + hiLo(w.hiC, w.loC, st.tempUnit) else skyWord(w.code)
                    Text(cond, style = style(11, palette.soft), maxLines = 1, modifier = GlanceModifier.padding(top = 2.dp))
                    if (st.placeName.isNotBlank()) {
                        Text(st.placeName, style = style(11, palette.soft), maxLines = 1)
                    }
                }
            }
            if (st.showDots && busy != null) {
                Column(GlanceModifier.padding(top = 10.dp)) {
                    Text(busyWords(busy.size), style = style(12, palette.accent, FontWeight.Bold), maxLines = 1, modifier = GlanceModifier.padding(bottom = 4.dp))
                    Dots(
                        busy = busy,
                        birthdays = view.birthdayDays,
                        flights = view.flightDays,
                        birthdayStyle = st.birthdayStyle,
                        flightStyle = st.flightMarkerStyle,
                        today = today,
                        zone = zone,
                        tappable = st.tapDots,
                        room = leftW,
                        cols = 10,
                        palette = palette,
                    )
                }
            }
            view.outlook?.let { o ->
                Text(o, style = style(12, palette.soft), maxLines = 4, modifier = GlanceModifier.padding(top = 10.dp))
            }
            view.flight?.let { f ->
                Box(GlanceModifier.fillMaxWidth().padding(top = 10.dp)) {
                    FlightCard(
                        e = f,
                        live = view.flightStatus,
                        palette = palette,
                        narrow = leftW < 185.dp,
                        modifier = GlanceModifier.fillMaxWidth(),
                    )
                }
            }
            Spacer(GlanceModifier.defaultWeight())
            val ut1 = if (st.showUt1) Ut1Source.at(snap.ut1, now) else null
            if (ut1 != null) Text("UT1 − UTC " + signed(ut1, 3) + " s", style = style(10, palette.soft), maxLines = 1)
        }
        Spacer(GlanceModifier.width(14.dp))
        BriefColumn(
            view = view,
            st = st,
            palette = palette,
            compact = false,
            cardHeight = 96.dp,
            includeFlight = false,    // displayed on the left side under the summary
            includeOutlook = false,   // displayed on the left side under the dots
            badgeIcons = true,
            narrowFlight = false,
            modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
        )
    }
}

/** Narrow & tall layout (reference: Tall): static date/weather/dots/UT1 header on top, clean scrollable brief below. */
@Composable
private fun TallLayout(
    snap: Snapshot,
    st: Settings,
    view: BriefView,
    palette: WidgetPalette,
    now: Long,
    zone: ZoneId,
    innerW: Dp,
) {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val locale = Locale.getDefault()
    val w = snap.weather
    val busy = view.busyDays
    val veryNarrow = innerW < 155.dp

    Column(GlanceModifier.fillMaxSize()) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Leaf(today, palette, compactWidth = veryNarrow)
                Spacer(GlanceModifier.width(8.dp))
                Column {
                    if (st.showWeather && w != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(ImageProvider(skyIcon(w)), contentDescription = skyWord(w.code), modifier = GlanceModifier.size(16.dp))
                            Spacer(GlanceModifier.width(4.dp))
                            Text(degrees(w.tempC, st.tempUnit), style = style(16, palette.ink, FontWeight.Bold), maxLines = 1)
                        }
                    }
                    Text(
                        DateTimeFormatter.ofPattern(if (veryNarrow) "EEE" else "EEEE", locale).format(today),
                        style = style(12, palette.soft, FontWeight.Medium),
                        maxLines = 1,
                    )
                }
            }
            if (st.showDots && busy != null) {
                Text(
                    busyWords(busy.size),
                    style = style(11, palette.accent, FontWeight.Bold),
                    maxLines = 1,
                    modifier = GlanceModifier.padding(top = 8.dp, bottom = 4.dp),
                )
                Dots(
                    busy = busy,
                    birthdays = view.birthdayDays,
                    flights = view.flightDays,
                    birthdayStyle = st.birthdayStyle,
                    flightStyle = st.flightMarkerStyle,
                    today = today,
                    zone = zone,
                    tappable = st.tapDots,
                    room = innerW,
                    cols = if (innerW >= 150.dp) 15 else 10,
                    palette = palette,
                )
            }
            val ut1 = if (st.showUt1) Ut1Source.at(snap.ut1, now) else null
            if (ut1 != null) {
                Text(
                    "UT1 − UTC " + signed(ut1, 3) + " s",
                    style = style(10, palette.soft),
                    maxLines = 1,
                    modifier = GlanceModifier.padding(top = 5.dp),
                )
            }
        }
        Spacer(GlanceModifier.height(8.dp))
        BriefColumn(
            view = view,
            st = st,
            palette = palette,
            compact = false,
            cardHeight = 96.dp,
            includeFlight = true,
            includeOutlook = true,
            badgeIcons = false,
            narrowFlight = innerW < 185.dp,
            modifier = GlanceModifier.defaultWeight().fillMaxWidth(),
        )
    }
}

/** Small 2x1 / 2x2 / 3x2 layout (reference: Small): leaf + 3x10 dots beside it, brief below, UT1 at bottom. */
@Composable
private fun SmallLayout(
    snap: Snapshot,
    st: Settings,
    view: BriefView,
    palette: WidgetPalette,
    now: Long,
    zone: ZoneId,
    innerW: Dp,
    totalH: Dp,
) {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val locale = Locale.getDefault()
    val w = snap.weather
    val busy = view.busyDays
    val tiny = totalH < 140.dp
    val veryNarrow = innerW < 165.dp

    if (tiny) {
        // 2x1 / 3x1 compact pill: leaf + temp/day on top, compact flight alert or today's headline below.
        Column(GlanceModifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Leaf(today, palette, compactWidth = true)
                Spacer(GlanceModifier.width(8.dp))
                Column {
                    if (st.showWeather && w != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(ImageProvider(skyIcon(w)), contentDescription = skyWord(w.code), modifier = GlanceModifier.size(16.dp))
                            Spacer(GlanceModifier.width(4.dp))
                            Text(degrees(w.tempC, st.tempUnit), style = style(16, palette.ink, FontWeight.Bold), maxLines = 1)
                        }
                    }
                    Text(DateTimeFormatter.ofPattern("EEE", locale).format(today), style = style(12, palette.soft, FontWeight.Medium), maxLines = 1)
                }
            }
            Spacer(GlanceModifier.defaultWeight())
            val flight = view.flight
            if (flight != null) {
                CompactFlightStrip(flight, view.flightStatus, palette)
            } else {
                Text(view.headline, style = style(12, palette.ink, FontWeight.Bold), maxLines = 2)
            }
        }
        return
    }

    // Reference Small (2x2 / 3x2 square): Leaf + (Temp & 3x10 dots) on top, scrollable brief in middle, UT1/busy footer.
    val leafW = if (veryNarrow) 40.dp else 46.dp
    Column(GlanceModifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Leaf(today, palette, compactWidth = veryNarrow)
            Spacer(GlanceModifier.width(8.dp))
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (st.showWeather && w != null) {
                        Image(ImageProvider(skyIcon(w)), contentDescription = skyWord(w.code), modifier = GlanceModifier.size(16.dp))
                        Spacer(GlanceModifier.width(4.dp))
                        Text(degrees(w.tempC, st.tempUnit), style = style(16, palette.ink, FontWeight.Bold), maxLines = 1)
                        Spacer(GlanceModifier.width(4.dp))
                    }
                    Text(DateTimeFormatter.ofPattern("EEE", locale).format(today), style = style(12, palette.soft, FontWeight.Medium), maxLines = 1)
                }
                if (st.showDots && busy != null) {
                    Spacer(GlanceModifier.height(4.dp))
                    Dots(
                        busy = busy,
                        birthdays = view.birthdayDays,
                        flights = view.flightDays,
                        birthdayStyle = st.birthdayStyle,
                        flightStyle = st.flightMarkerStyle,
                        today = today,
                        zone = zone,
                        tappable = st.tapDots,
                        room = (innerW - leafW - 8.dp).coerceAtLeast(60.dp),
                        cols = 10,
                        palette = palette,
                    )
                }
            }
        }
        Spacer(GlanceModifier.height(8.dp))
        BriefColumn(
            view = view,
            st = st,
            palette = palette,
            compact = false,
            cardHeight = 84.dp,
            includeFlight = true,
            includeOutlook = true,
            badgeIcons = false,
            narrowFlight = innerW < 190.dp,
            modifier = GlanceModifier.defaultWeight().fillMaxWidth(),
        )
        val ut1 = if (st.showUt1) Ut1Source.at(snap.ut1, now) else null
        if (ut1 != null) {
            Spacer(GlanceModifier.height(4.dp))
            Text("UT1 − UTC " + signed(ut1, 3) + " s", style = style(10, palette.soft), maxLines = 1)
        } else if (st.showDots && busy != null) {
            Spacer(GlanceModifier.height(4.dp))
            Text(busyWords(busy.size), style = style(11, palette.accent, FontWeight.Bold), maxLines = 1)
        }
    }
}

/** Left side of WideThinLayout: the date leaf with weather/weekday, 2x15 dots (or sky/range when dots off), UT1 at foot. */
@Composable
private fun DayColumn(
    snap: Snapshot,
    st: Settings,
    view: BriefView,
    palette: WidgetPalette,
    now: Long,
    zone: ZoneId,
    width: Dp,
    compact: Boolean,
    modifier: GlanceModifier,
) {
    Column(modifier) {
        DayHead(snap, st, view, palette, now, zone, width, compact)
        val busy = view.busyDays
        if (st.showDots && busy != null) {
            Spacer(GlanceModifier.height(if (compact) 3.dp else 6.dp))
            Text(busyWords(busy.size), style = style(13, palette.accent, FontWeight.Bold), maxLines = 1)
        } else {
            val w = snap.weather
            val subLine = when {
                st.showWeather && w != null && w.hiC != null && w.loC != null ->
                    skyWord(w.code) + " · " + hiLo(w.hiC, w.loC, st.tempUnit)
                st.showWeather && w != null -> skyWord(w.code)
                st.showWeather && st.placeName.isNotBlank() -> st.placeName
                else -> null
            }
            if (subLine != null) {
                Spacer(GlanceModifier.height(if (compact) 4.dp else 6.dp))
                Text(subLine, style = style(12, palette.accent, FontWeight.Bold), maxLines = 1)
            }
        }
        Spacer(GlanceModifier.defaultWeight())
        val ut1 = if (st.showUt1) Ut1Source.at(snap.ut1, now) else null
        if (ut1 != null) Text("UT1 − UTC " + signed(ut1, 3) + " s", style = style(10, palette.soft), maxLines = 1)
    }
}

@Composable
private fun DayHead(
    snap: Snapshot,
    st: Settings,
    view: BriefView,
    palette: WidgetPalette,
    now: Long,
    zone: ZoneId,
    width: Dp,
    compact: Boolean,
) {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val locale = Locale.getDefault()
    val busy = view.busyDays
    val showDots = st.showDots && busy != null
    val w = snap.weather

    Row(verticalAlignment = Alignment.CenterVertically) {
        Leaf(today, palette)
        Spacer(GlanceModifier.width(8.dp))
        Column {
            if (showDots) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (st.showWeather && w != null) {
                        Image(ImageProvider(skyIcon(w)), contentDescription = skyWord(w.code), modifier = GlanceModifier.size(19.dp))
                        Spacer(GlanceModifier.width(4.dp))
                        Text(degrees(w.tempC, st.tempUnit), style = style(18, palette.ink, FontWeight.Bold), maxLines = 1)
                        Spacer(GlanceModifier.width(4.dp))
                    }
                    Text(DateTimeFormatter.ofPattern("EEE", locale).format(today), style = style(13, palette.soft, FontWeight.Medium), maxLines = 1)
                }
                Spacer(GlanceModifier.height(if (compact) 4.dp else 6.dp))
                Dots(
                    busy = busy,
                    birthdays = view.birthdayDays,
                    flights = view.flightDays,
                    birthdayStyle = st.birthdayStyle,
                    flightStyle = st.flightMarkerStyle,
                    today = today,
                    zone = zone,
                    tappable = st.tapDots,
                    room = width - 54.dp,
                    cols = 15,
                    palette = palette,
                )
            } else if (st.showWeather && w != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(ImageProvider(skyIcon(w)), contentDescription = skyWord(w.code), modifier = GlanceModifier.size(19.dp))
                    Spacer(GlanceModifier.width(5.dp))
                    Text(degrees(w.tempC, st.tempUnit), style = style(18, palette.ink, FontWeight.Bold), maxLines = 1)
                }
                Spacer(GlanceModifier.height(2.dp))
                Text(DateTimeFormatter.ofPattern("EEEE", locale).format(today), style = style(12, palette.soft, FontWeight.Medium), maxLines = 1)
            } else {
                Text(DateTimeFormatter.ofPattern("EEEE", locale).format(today), style = style(15, palette.ink, FontWeight.Bold), maxLines = 1)
                Spacer(GlanceModifier.height(2.dp))
                Text(DateTimeFormatter.ofPattern("MMMM yyyy", locale).format(today), style = style(11, palette.soft), maxLines = 1)
            }
        }
    }
}

@Composable
private fun Leaf(day: LocalDate, palette: WidgetPalette, compactWidth: Boolean = false) {
    val locale = Locale.getDefault()
    val w = if (compactWidth) 40.dp else 46.dp
    Column(
        GlanceModifier.width(w).cornerRadius(10.dp).background(Color.White),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(GlanceModifier.fillMaxWidth().background(palette.leafHeader), contentAlignment = Alignment.Center) {
            Text(
                DateTimeFormatter.ofPattern("MMM", locale).format(day),
                style = style(if (compactWidth) 11 else 12, palette.onLeaf, FontWeight.Bold),
                maxLines = 1,
            )
        }
        Text(
            day.dayOfMonth.toString(),
            style = style(if (compactWidth) 15 else 17, ON_LEAF_DAY, FontWeight.Bold),
            maxLines = 1,
            modifier = GlanceModifier.padding(vertical = 1.dp),
        )
    }
}

/**
 * 30 days rendered either as 2x15 (cols=15) or 3x10 (cols=10).
 * Groups every 5 dots into nested Rows so each Glance Row stays strictly under the 10-child cap.
 */
@Composable
private fun Dots(
    busy: Set<Int>,
    birthdays: Set<Int>,
    flights: Set<Int>,
    birthdayStyle: BirthdayStyle,
    flightStyle: FlightMarkerStyle,
    today: LocalDate,
    zone: ZoneId,
    tappable: Boolean,
    room: Dp,
    cols: Int,
    palette: WidgetPalette,
) {
    val rows = 30 / cols
    val chunksPerRow = cols / 5
    val gap = if (room < 108.dp) 1.5.dp else if (cols == 10) 2.5.dp else 2.dp
    val rowGap = if (cols == 10) 3.5.dp else 3.dp
    val iconExtra = 1.8f
    fun hasIcon(idx: Int) =
        (idx in flights && flightStyle == FlightMarkerStyle.PLANE) ||
            (idx in birthdays && birthdayStyle == BirthdayStyle.CAKE)
    val maxIconsInRow = (0 until rows).maxOf { r -> (0 until cols).count { c -> hasIcon(r * cols + c) } }
    val maxDot = if (cols == 10) 8.5f else 7.5f
    val dot = ((room.value - (cols - 1) * gap.value - maxIconsInRow * iconExtra - 4f) / cols.toFloat())
        .coerceIn(4f, maxDot).dp
    val iconSize = (dot.value + iconExtra).coerceAtMost(maxDot + 2f).dp

    Column {
        for (r in 0 until rows) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                for (chunk in 0 until chunksPerRow) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        for (c in 0 until 5) {
                            val i = r * cols + chunk * 5 + c
                            val isFlight = i in flights
                            val isBirthday = i in birthdays
                            var m: GlanceModifier = GlanceModifier
                            if (tappable) {
                                val ms = today.plusDays(i.toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
                                m = m.clickable(actionStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse("content://com.android.calendar/time/$ms"))))
                            }
                            when {
                                isFlight && flightStyle == FlightMarkerStyle.PLANE -> {
                                    Image(
                                        provider = ImageProvider(R.drawable.ic_dot_plane),
                                        contentDescription = null,
                                        colorFilter = ColorFilter.tint(ColorProvider(palette.flight)),
                                        modifier = m.size(iconSize),
                                    )
                                }
                                isBirthday && birthdayStyle == BirthdayStyle.CAKE -> {
                                    Image(
                                        provider = ImageProvider(R.drawable.ic_dot_cake),
                                        contentDescription = null,
                                        colorFilter = ColorFilter.tint(ColorProvider(palette.birthday)),
                                        modifier = m.size(iconSize),
                                    )
                                }
                                i == 0 -> {
                                    val ringColor = when {
                                        isFlight -> palette.flight
                                        isBirthday -> palette.birthday
                                        else -> palette.ink
                                    }
                                    Image(
                                        provider = ImageProvider(R.drawable.ic_dot_today),
                                        contentDescription = null,
                                        colorFilter = ColorFilter.tint(ColorProvider(ringColor)),
                                        modifier = m.size(dot),
                                    )
                                }
                                isFlight -> {
                                    Box(modifier = m.size(dot).cornerRadius(dot / 2).background(palette.flight)) {}
                                }
                                isBirthday -> {
                                    Box(modifier = m.size(dot).cornerRadius(dot / 2).background(palette.birthday)) {}
                                }
                                else -> {
                                    Box(modifier = m.size(dot).cornerRadius(dot / 2).background(if (i in busy) palette.busyDot else palette.dim)) {}
                                }
                            }
                            if (c < 4) Spacer(GlanceModifier.width(gap))
                        }
                    }
                    if (chunk < chunksPerRow - 1) Spacer(GlanceModifier.width(gap))
                }
            }
            if (r < rows - 1) Spacer(GlanceModifier.height(rowGap))
        }
    }
}

/** Scrollable brief list: optional flight card on top, optional outlook, headline, and upcoming events. */
@Composable
private fun BriefColumn(
    view: BriefView,
    st: Settings,
    palette: WidgetPalette,
    compact: Boolean,
    cardHeight: Dp,
    includeFlight: Boolean,
    includeOutlook: Boolean,
    badgeIcons: Boolean,
    narrowFlight: Boolean,
    modifier: GlanceModifier,
) {
    LazyColumn(modifier) {
        if (includeFlight) {
            view.flight?.let { f ->
                item(itemId = -3L) {
                    Box(GlanceModifier.fillMaxWidth().padding(bottom = 8.dp)) {
                        FlightCard(
                            e = f,
                            live = view.flightStatus,
                            palette = palette,
                            narrow = narrowFlight,
                            modifier = if (compact) {
                                GlanceModifier.fillMaxWidth().height(cardHeight)
                            } else {
                                GlanceModifier.fillMaxWidth()
                            },
                        )
                    }
                }
            }
        }
        if (includeOutlook) {
            view.outlook?.let { o ->
                item(itemId = -2L) {
                    Text(
                        o,
                        style = style(12, palette.soft),
                        maxLines = if (compact) 3 else 4,
                        modifier = GlanceModifier.padding(
                            top = if (compact) 1.dp else 2.dp,
                            bottom = if (compact) 6.dp else 10.dp,
                        ),
                    )
                }
            }
        }
        item(itemId = -1L) {
            Text(
                view.headline,
                style = style(13, palette.ink, FontWeight.Bold),
                maxLines = if (compact) 2 else 3,
                modifier = GlanceModifier.padding(bottom = if (compact) 2.dp else 8.dp),
            )
        }
        items(view.rows, itemId = { it.id }) { r -> EventRow(r, st.tapRows, palette, badgeIcons) }
    }
}

@Composable
private fun EventRow(r: BriefRow, tappable: Boolean, palette: WidgetPalette, badgeIcon: Boolean) {
    var m = GlanceModifier.fillMaxWidth().padding(vertical = if (badgeIcon) 5.dp else 3.dp)
    if (tappable) m = m.clickable(actionStartActivity(eventIntent(r.event)))
    Row(m, verticalAlignment = Alignment.CenterVertically) {
        if (badgeIcon) {
            val badgeBg = palette.ink.copy(alpha = 0.10f)
            Box(
                GlanceModifier.size(28.dp).cornerRadius(8.dp).background(badgeBg),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_event),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(ColorProvider(palette.soft)),
                    modifier = GlanceModifier.size(15.dp),
                )
            }
            Spacer(GlanceModifier.width(10.dp))
        } else {
            Image(
                provider = ImageProvider(R.drawable.ic_event),
                contentDescription = null,
                colorFilter = ColorFilter.tint(ColorProvider(palette.soft)),
                modifier = GlanceModifier.size(14.dp),
            )
            Spacer(GlanceModifier.width(7.dp))
        }
        Column(GlanceModifier.defaultWeight()) {
            Text(r.title, style = style(12, palette.ink), maxLines = 2)
            Text(r.meta, style = style(11, palette.soft), maxLines = 1)
        }
    }
}

private data class FlightDisplay(
    val accent: Color,
    val badgeLabel: String,
    val statusLine: String,
)

private fun buildFlightDisplay(e: Event, live: LiveFlightStatus?, palette: WidgetPalette): FlightDisplay {
    val now = System.currentTimeMillis()
    val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withZone(ZoneId.systemDefault())
    val mins = ((e.begin - now) / 60_000L).toInt()
    val delay = live?.delayMinutes?.takeIf { it > 0 }
    val lightBg = palette.ink.luminance() < 0.5f

    val (accent, badgeLabel) = when (live?.status) {
        "cancelled" -> (if (lightBg) Color(0xFFB3261E) else Color(0xFFFF8A80)) to "CANCELLED"
        "landed" -> (if (lightBg) Color(0xFF0B6B4F) else Color(0xFFA9F0D0)) to "LANDED"
        "en-route", "active" -> if (delay != null) {
            (if (lightBg) Color(0xFFA85400) else Color(0xFFFFB74D)) to "+${delay}m LATE"
        } else {
            (if (lightBg) Color(0xFF155A9C) else Color(0xFF8EC5FC)) to "IN AIR"
        }
        "scheduled" -> if (delay != null) {
            (if (lightBg) Color(0xFFA85400) else Color(0xFFFFB74D)) to "+${delay}m LATE"
        } else {
            (if (lightBg) Color(0xFF0B6B4F) else Color(0xFF6EE7B7)) to "ON TIME"
        }
        else -> (if (lightBg) Color(0xFF8A5A00) else Color(0xFFFFD66B)) to (if (mins > 0) "SOON" else "IN AIR")
    }

    val gateInfo = buildList {
        live?.depTerminal?.let { add("T$it") }
        live?.depGate?.let { add("Gate $it") }
    }.joinToString(" ")
    val route = if (live?.depIata != null && live.arrIata != null) "${live.depIata} → ${live.arrIata}" else null

    val statusLine = when (live?.status) {
        "cancelled" -> listOfNotNull(route, "Check airline for rebooking").joinToString(" · ")
        "landed" -> listOfNotNull(route, live.arrEstTime?.let { "Arrived $it" } ?: "Arrived").joinToString(" · ")
        "en-route", "active" -> listOfNotNull(
            route,
            live.arrEstTime?.let { "Est. arr $it" } ?: ("Lands " + time.format(Instant.ofEpochMilli(e.end))),
        ).joinToString(" · ")
        "scheduled" -> listOfNotNull(
            live.depEstTime?.let { (if (delay != null) "Est. dep " else "Departs ") + it }
                ?: ("Departs " + time.format(Instant.ofEpochMilli(e.begin))),
            gateInfo.takeIf { it.isNotBlank() } ?: if (mins > 0) {
                "in " + if (mins >= 60) "${mins / 60} h ${mins % 60} min" else "$mins min"
            } else null,
        ).joinToString(" · ")
        else -> if (mins > 0) {
            "Departs " + time.format(Instant.ofEpochMilli(e.begin)) + " · in " +
                if (mins >= 60) "${mins / 60} h ${mins % 60} min" else "$mins min"
        } else {
            "Lands " + time.format(Instant.ofEpochMilli(e.end))
        }
    }
    return FlightDisplay(accent, badgeLabel, statusLine)
}

@Composable
private fun FlightCard(e: Event, live: LiveFlightStatus?, palette: WidgetPalette, narrow: Boolean, modifier: GlanceModifier) {
    val lightBg = palette.ink.luminance() < 0.5f
    val display = buildFlightDisplay(e, live, palette)
    val cardTint = display.accent.copy(alpha = if (lightBg) 0.14f else 0.15f)
    val badgeBg = display.accent.copy(alpha = if (lightBg) 0.20f else 0.24f)
    val titleLabel = e.flightNumber ?: "Flight"

    Column(
        modifier
            .cornerRadius(16.dp)
            .background(cardTint)
            .padding(horizontal = if (narrow) 9.dp else 11.dp, vertical = if (narrow) 8.dp else 10.dp)
            .clickable(actionStartActivity(eventIntent(e))),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (narrow) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Image(
                    provider = ImageProvider(R.drawable.ic_plane),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(ColorProvider(display.accent)),
                    modifier = GlanceModifier.size(14.dp),
                )
                Spacer(GlanceModifier.width(4.dp))
                Text(titleLabel, style = style(11, display.accent, FontWeight.Bold), maxLines = 1)
            }
            Spacer(GlanceModifier.height(3.dp))
            Box(
                GlanceModifier
                    .cornerRadius(7.dp)
                    .background(badgeBg)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            ) {
                Text(display.badgeLabel, style = style(9, display.accent, FontWeight.Bold), maxLines = 1)
            }
        } else {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Image(
                    provider = ImageProvider(R.drawable.ic_plane),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(ColorProvider(display.accent)),
                    modifier = GlanceModifier.size(16.dp),
                )
                Spacer(GlanceModifier.width(5.dp))
                Text(titleLabel, style = style(12, display.accent, FontWeight.Bold), maxLines = 1)
                Spacer(GlanceModifier.defaultWeight())
                Box(
                    GlanceModifier
                        .cornerRadius(8.dp)
                        .background(badgeBg)
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                ) {
                    Text(display.badgeLabel, style = style(10, display.accent, FontWeight.Bold), maxLines = 1)
                }
            }
        }
        Spacer(GlanceModifier.height(4.dp))
        Text(e.title, style = style(if (narrow) 12 else 13, palette.ink, FontWeight.Bold), maxLines = 2)
        Spacer(GlanceModifier.height(1.dp))
        Text(display.statusLine, style = style(11, palette.soft), maxLines = 2)
    }
}

/** Single compact flight strip for tiny 2x1 widgets so nothing clips. */
@Composable
private fun CompactFlightStrip(e: Event, live: LiveFlightStatus?, palette: WidgetPalette) {
    val lightBg = palette.ink.luminance() < 0.5f
    val display = buildFlightDisplay(e, live, palette)
    val cardTint = display.accent.copy(alpha = if (lightBg) 0.14f else 0.18f)
    val label = (e.flightNumber ?: "Flight") + " · " + display.badgeLabel
    Column(
        GlanceModifier
            .fillMaxWidth()
            .cornerRadius(12.dp)
            .background(cardTint)
            .padding(horizontal = 8.dp, vertical = 5.dp)
            .clickable(actionStartActivity(eventIntent(e))),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                provider = ImageProvider(R.drawable.ic_plane),
                contentDescription = null,
                colorFilter = ColorFilter.tint(ColorProvider(display.accent)),
                modifier = GlanceModifier.size(13.dp),
            )
            Spacer(GlanceModifier.width(4.dp))
            Text(label, style = style(10, display.accent, FontWeight.Bold), maxLines = 1)
        }
        Text(display.statusLine, style = style(10, palette.soft), maxLines = 1)
    }
}

private fun eventIntent(e: Event) =
    Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, e.id))
        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, e.begin)
        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, e.end)

private fun busyWords(n: Int) = if (n == 1) "1 busy day ahead" else "$n busy days ahead"

private fun signed(v: Double, digits: Int) = (if (v < 0) "−" else "+") + String.format(Locale.US, "%.${digits}f", kotlin.math.abs(v))

private fun degrees(c: Double, unit: TempUnit) = when (unit) {
    TempUnit.CELSIUS -> "${c.roundToInt()}°C"
    TempUnit.FAHRENHEIT -> "${(c * 1.8 + 32).roundToInt()}°F"
    TempUnit.KELVIN -> "${(c + 273.15).roundToInt()} K"
}

private fun hiLo(hiC: Double, loC: Double, unit: TempUnit) = when (unit) {
    TempUnit.CELSIUS -> "${hiC.roundToInt()}° / ${loC.roundToInt()}°"
    TempUnit.FAHRENHEIT -> "${(hiC * 1.8 + 32).roundToInt()}° / ${(loC * 1.8 + 32).roundToInt()}°"
    TempUnit.KELVIN -> "${(hiC + 273.15).roundToInt()} / ${(loC + 273.15).roundToInt()} K"
}

private fun skyWord(c: Int) = when {
    c == 0 -> "Clear"; c == 1 -> "Mostly clear"; c == 2 -> "Partly cloudy"; c == 3 -> "Overcast"
    c <= 48 -> "Fog"; c <= 57 -> "Drizzle"; c <= 67 -> "Rain"; c <= 77 -> "Snow"; c <= 82 -> "Showers"; c <= 86 -> "Snow showers"
    else -> "Thunderstorm"
}

private fun skyIcon(w: Weather): Int = when {
    w.code == 0 -> if (w.isDay) R.drawable.ic_sky_clear else R.drawable.ic_sky_night
    w.code <= 2 -> if (w.isDay) R.drawable.ic_sky_partly else R.drawable.ic_sky_partly_night
    w.code == 3 -> R.drawable.ic_sky_cloud
    w.code <= 48 -> R.drawable.ic_sky_fog
    w.code in 71..77 || w.code == 85 || w.code == 86 -> R.drawable.ic_sky_snow
    w.code >= 95 -> R.drawable.ic_sky_storm
    else -> R.drawable.ic_sky_rain
}
