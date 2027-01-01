package com.englishbuddy.app.domain.context

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.coroutines.resume

class LocationContextProvider(private val context: Context) {

    private var cachedCityCountry: String? = null

    fun getFormattedLocalTime(): String {
        val formatter = DateTimeFormatter.ofPattern("EEEE, h:mm a", Locale.ENGLISH)
        return ZonedDateTime.now().format(formatter)
    }

    @SuppressLint("MissingPermission")
    suspend fun resolveCityAndCountryOnce(): String = withContext(Dispatchers.IO) {
        cachedCityCountry?.let { return@withContext it }

        val hasCoarsePermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasCoarsePermission || !Geocoder.isPresent()) {
            return@withContext fallbackLocaleDescription().also { cachedCityCountry = it }
        }

        val resolved = withTimeoutOrNull(4_000L) {
            runCatching {
                val fusedClient = LocationServices.getFusedLocationProviderClient(context)
                val location = fusedClient.lastLocation.await()
                    ?: fusedClient.getCurrentLocation(
                        Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                        CancellationTokenSource().token
                    ).await()

                if (location != null) {
                    reverseGeocode(location.latitude, location.longitude)
                } else {
                    null
                }
            }.getOrNull()
        }

        val finalLocation = resolved?.takeIf { it.isNotBlank() } ?: fallbackLocaleDescription()
        cachedCityCountry = finalLocation
        finalLocation
    }

    private suspend fun reverseGeocode(lat: Double, lon: Double): String? {
        val geocoder = Geocoder(context, Locale.ENGLISH)
        val address: Address? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine { continuation ->
                geocoder.getFromLocation(lat, lon, 1) { addresses ->
                    if (continuation.isActive) {
                        continuation.resume(addresses.firstOrNull())
                    }
                }
            }
        } else {
            @Suppress("DEPRECATION")
            geocoder.getFromLocation(lat, lon, 1)?.firstOrNull()
        }

        if (address == null) return null
        val city = address.locality ?: address.subAdminArea ?: address.adminArea
        val country = address.countryName
        return listOfNotNull(city, country).joinToString(", ").takeIf { it.isNotBlank() }
    }

    private fun fallbackLocaleDescription(): String {
        val country = Locale.getDefault().displayCountry.takeIf { it.isNotBlank() } ?: "Unknown Region"
        val zoneId = ZonedDateTime.now().zone.id.substringAfterLast('/').replace('_', ' ')
        return if (zoneId.isNotBlank()) "$zoneId ($country)" else country
    }
}
