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
import dev.daybrief.data.Brief
import dev.daybrief.data.BriefRow
import dev.daybrief.data.BriefView
import dev.daybrief.data.Event
import dev.daybrief.data.GlassStyle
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

private val LEAF_MINT = Color(0xFFA9F0D0)

private fun style(size: Int, color: Color, weight: FontWeight = FontWeight.Normal) =
    TextStyle(color = ColorProvider(color), fontSize = size.sp, fontWeight = weight)

private val STAMP = longPreferencesKey("stamp")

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
        remember(size.width, size.height, st.glassColor, st.glassAmount) {
            GlassBackdrop.renderLiquidGlass(size.width.value, size.height.value, st.glassColor, st.glassAmount)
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
    val compact = size.height < 140.dp
    val vertical = if (compact) 11.dp else 15.dp
    val horizontal = 18.dp
    val innerW = (size.width - horizontal * 2).coerceAtLeast(0.dp)
    val wide = size.width >= 300.dp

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
            if (wide) {
                val leftW = (innerW.value * 0.46f).coerceIn(146f, 220f).dp
                Row(GlanceModifier.fillMaxSize()) {
                    DayColumn(snap, st, view, palette, now, zone, leftW, compact, GlanceModifier.width(leftW).fillMaxHeight())
                    Spacer(GlanceModifier.width(12.dp))
                    BriefColumn(view, st, palette, compact, GlanceModifier.defaultWeight().fillMaxHeight())
                }
            } else {
                Column(GlanceModifier.fillMaxSize()) {
                    DayHead(snap, st, view, palette, now, zone, innerW, compact)
                    Spacer(GlanceModifier.height(6.dp))
                    BriefColumn(view, st, palette, compact, GlanceModifier.defaultWeight().fillMaxWidth())
                }
            }
        }
    }
}

/** The left side: the date leaf with the weather and the weekday, the 30 days as dots, the busy count, UT1 - UTC at the foot. */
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
        }
        Spacer(GlanceModifier.defaultWeight())
        val ut1 = if (st.showUt1) Ut1Source.at(snap.ut1, now) else null
        if (ut1 != null) Text("UT1 − UTC " + signed(ut1, 3) + " s", style = style(13, palette.soft), maxLines = 1)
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
    Row(verticalAlignment = Alignment.CenterVertically) {
        Leaf(today, palette)
        Spacer(GlanceModifier.width(8.dp))
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val w = snap.weather
                if (st.showWeather && w != null) {
                    Image(ImageProvider(skyIcon(w)), contentDescription = skyWord(w.code), modifier = GlanceModifier.size(19.dp))
                    Spacer(GlanceModifier.width(4.dp))
                    Text(degrees(w.tempC, st.tempUnit), style = style(18, palette.ink, FontWeight.Bold), maxLines = 1)
                    Spacer(GlanceModifier.width(4.dp))
                }
                Text(DateTimeFormatter.ofPattern("EEE", Locale.getDefault()).format(today), style = style(13, palette.soft, FontWeight.Medium), maxLines = 1)
            }
            val busy = view.busyDays
            if (st.showDots && busy != null) {
                Spacer(GlanceModifier.height(if (compact) 4.dp else 6.dp))
                Dots(busy, today, zone, st.tapDots, width - 54.dp, palette)
            }
        }
    }
}

@Composable
private fun Leaf(day: LocalDate, palette: WidgetPalette) {
    val locale = Locale.getDefault()
    Column(
        GlanceModifier.width(46.dp).cornerRadius(10.dp).background(Color.White),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(GlanceModifier.fillMaxWidth().background(LEAF_MINT), contentAlignment = Alignment.Center) {
            Text(DateTimeFormatter.ofPattern("MMM", locale).format(day), style = style(12, palette.onLeaf, FontWeight.Bold), maxLines = 1)
        }
        Text(day.dayOfMonth.toString(), style = style(17, palette.onLeaf, FontWeight.Bold), maxLines = 1, modifier = GlanceModifier.padding(vertical = 1.dp))
    }
}

/** 30 days in 2 rows of 15: lit where something is on. A tap on a day opens it in the calendar, if switched on. */
@Composable
private fun Dots(busy: Set<Int>, today: LocalDate, zone: ZoneId, tappable: Boolean, room: Dp, palette: WidgetPalette) {
    val gap = if (room < 108.dp) 1.5.dp else 2.dp
    val rowGap = 3.dp
    val dot = ((room.value - 14 * gap.value) / 15f).coerceIn(4f, 7.5f).dp
    // Glance caps direct children per Row at 10, so group 15 dots into 3 rows of 5 (9 children each).
    Column {
        for (r in 0 until 2) {
            Row {
                for (chunk in 0 until 3) {
                    Row {
                        for (c in 0 until 5) {
                            val i = r * 15 + chunk * 5 + c
                            var m = GlanceModifier.size(dot)
                            if (tappable) {
                                val ms = today.plusDays(i.toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
                                m = m.clickable(actionStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse("content://com.android.calendar/time/$ms"))))
                            }
                            if (i == 0) {
                                Image(
                                    provider = ImageProvider(R.drawable.ic_dot_today),
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(ColorProvider(palette.ink)),
                                    modifier = m,
                                )
                            } else {
                                Box(modifier = m.cornerRadius(dot / 2).background(if (i in busy) palette.accent else palette.dim)) {}
                            }
                            if (c < 4) Spacer(GlanceModifier.width(gap))
                        }
                    }
                    if (chunk < 2) Spacer(GlanceModifier.width(gap))
                }
            }
            if (r == 0) Spacer(GlanceModifier.height(rowGap))
        }
    }
}

/** The right side: the month's outlook on top, the day's headline, then the coming events. A flight soon takes it over. */
@Composable
private fun BriefColumn(view: BriefView, st: Settings, palette: WidgetPalette, compact: Boolean, modifier: GlanceModifier) {
    val flight = view.flight
    if (flight != null) {
        FlightCard(flight, palette, modifier)
        return
    }
    LazyColumn(modifier) {
        view.outlook?.let { o ->
            item(itemId = -2L) {
                Text(
                    o,
                    style = style(12, palette.soft),
                    maxLines = if (compact) 3 else 4,
                    modifier = GlanceModifier.padding(bottom = if (compact) 5.dp else 8.dp),
                )
            }
        }
        item(itemId = -1L) {
            Text(
                view.headline,
                style = style(13, palette.ink, FontWeight.Bold),
                maxLines = if (compact) 2 else 3,
                modifier = GlanceModifier.padding(bottom = if (compact) 2.dp else 6.dp),
            )
        }
        items(view.rows, itemId = { it.id }) { r -> EventRow(r, st.tapRows, palette) }
    }
}

@Composable
private fun EventRow(r: BriefRow, tappable: Boolean, palette: WidgetPalette) {
    var m = GlanceModifier.fillMaxWidth().padding(vertical = 4.dp)
    if (tappable) m = m.clickable(actionStartActivity(eventIntent(r.event)))
    Row(m, verticalAlignment = Alignment.CenterVertically) {
        Image(
            provider = ImageProvider(R.drawable.ic_event),
            contentDescription = null,
            colorFilter = ColorFilter.tint(ColorProvider(palette.soft)),
            modifier = GlanceModifier.size(16.dp),
        )
        Spacer(GlanceModifier.width(8.dp))
        Column(GlanceModifier.defaultWeight()) {
            Text(r.title, style = style(13, palette.ink, FontWeight.Medium), maxLines = 2)
            Text(r.meta, style = style(12, palette.soft), maxLines = 1)
        }
    }
}

@Composable
private fun FlightCard(e: Event, palette: WidgetPalette, modifier: GlanceModifier) {
    val now = System.currentTimeMillis()
    val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withZone(ZoneId.systemDefault())
    val mins = ((e.begin - now) / 60_000L).toInt()
    val status = if (mins > 0) "Departs " + time.format(Instant.ofEpochMilli(e.begin)) + " · in " + (if (mins >= 60) "${mins / 60} h ${mins % 60} min" else "$mins min")
    else "In the air · lands " + time.format(Instant.ofEpochMilli(e.end))
    Column(modifier.clickable(actionStartActivity(eventIntent(e)))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                provider = ImageProvider(R.drawable.ic_plane),
                contentDescription = null,
                colorFilter = ColorFilter.tint(ColorProvider(palette.accent)),
                modifier = GlanceModifier.size(18.dp),
            )
            Spacer(GlanceModifier.width(6.dp))
            Text("Flight soon", style = style(13, palette.accent, FontWeight.Bold), maxLines = 1)
        }
        Spacer(GlanceModifier.height(4.dp))
        Text(e.title, style = style(15, palette.ink, FontWeight.Bold), maxLines = 2)
        Text(status, style = style(13, palette.soft), maxLines = 2)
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
