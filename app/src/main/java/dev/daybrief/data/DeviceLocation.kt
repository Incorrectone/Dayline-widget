package dev.daybrief.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Live weather location from the platform LocationManager (no Play Services), approximate only.
 * Coordinates are rounded to 2 decimals (~1 km) before they are stored or sent to Open-Meteo.
 */
object DeviceLocation {
    private const val TAG = "DayBriefLocation"

    fun hasPermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun hasBackground(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

    /**
     * With Live location on, moves the saved weather location to where the phone is now and returns the
     * updated settings. Without a fix (no permission, location off, or no background access while the
     * app is closed) the last saved location stays.
     */
    suspend fun refresh(context: Context, st: Settings): Settings {
        if (st.locationMode != LocationMode.LIVE) return st
        val loc = current(context) ?: return st
        val lat = round2(loc.latitude)
        val lon = round2(loc.longitude)
        val prevLat = st.liveLat
        val prevLon = st.liveLon
        val moved = prevLat == null || prevLon == null || abs(lat - prevLat) >= 0.02 || abs(lon - prevLon) >= 0.02
        if (!moved && st.livePlace.isNotBlank()) return st
        val name = placeName(context, lat, lon, Lang.uiLocale(st))
            ?: if (moved) String.format(Locale.US, "%.2f, %.2f", lat, lon) else st.livePlace
        return SettingsStore.update(context) { it.copy(liveLat = lat, liveLon = lon, livePlace = name) }
    }

    @SuppressLint("MissingPermission")
    private suspend fun current(context: Context): Location? {
        if (!hasPermission(context)) return null
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        if (!lm.isLocationEnabled) return null
        val providers = listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .filter { runCatching { lm.hasProvider(it) && lm.isProviderEnabled(it) }.getOrDefault(false) }
        val provider = providers.firstOrNull() ?: return null
        val fresh = runCatching {
            withTimeoutOrNull(20_000) {
                suspendCancellableCoroutine<Location?> { cont ->
                    val signal = CancellationSignal()
                    lm.getCurrentLocation(provider, signal, context.mainExecutor) { cont.resume(it) }
                    cont.invokeOnCancellation { signal.cancel() }
                }
            }
        }.onFailure { Log.w(TAG, "getCurrentLocation failed: ${it.message}") }.getOrNull()
        return fresh ?: providers
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
    }

    /** Town or district name for the coordinates, in the app language; null if no geocoder answers. */
    private suspend fun placeName(context: Context, lat: Double, lon: Double, locale: Locale): String? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, locale)
        val address: Address? = withTimeoutOrNull(10_000) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(lat, lon, 1, object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<Address>) { cont.resume(addresses.firstOrNull()) }
                        override fun onError(errorMessage: String?) { cont.resume(null) }
                    })
                }
            } else {
                withContext(Dispatchers.IO) {
                    @Suppress("DEPRECATION")
                    runCatching { geocoder.getFromLocation(lat, lon, 1)?.firstOrNull() }.getOrNull()
                }
            }
        }
        return address?.let { it.locality ?: it.subAdminArea ?: it.adminArea }?.takeIf { it.isNotBlank() }
    }

    private fun round2(v: Double) = (v * 100).roundToLong() / 100.0
}
