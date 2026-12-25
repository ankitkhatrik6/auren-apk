package com.auren.music.journey

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import com.auren.music.domain.model.JourneyLocationSample
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

interface LocationRepository {
    fun hasLocationPermission(): Boolean
    fun isLocationEnabled(): Boolean
    suspend fun getCurrentLocation(): JourneyLocationSample?
    fun observeLocationUpdates(
        intervalMs: Long = 3500L,
        minDistanceMeters: Float = 8f,
    ): Flow<JourneyLocationSample>
}

class DeviceLocationRepository(
    private val context: Context,
) : LocationRepository {

    private val fusedClient: FusedLocationProviderClient by lazy {
        LocationServices.getFusedLocationProviderClient(context.applicationContext)
    }

    private val locationManager: LocationManager?
        get() = context.getSystemService(LocationManager::class.java)

    override fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    override fun isLocationEnabled(): Boolean {
        val lm = locationManager ?: return false
        return runCatching {
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    override suspend fun getCurrentLocation(): JourneyLocationSample? {
        if (!hasLocationPermission()) return null
        val fusedLast = runCatching {
            suspendCancellableCoroutine<Location?> { cont ->
                fusedClient.lastLocation
                    .addOnSuccessListener { loc -> if (cont.isActive) cont.resume(loc) }
                    .addOnFailureListener { if (cont.isActive) cont.resume(null) }
            }
        }.getOrNull()
        if (fusedLast != null) return fusedLast.toSample()

        val fusedFresh = runCatching {
            suspendCancellableCoroutine<Location?> { cont ->
                fusedClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null)
                    .addOnSuccessListener { loc -> if (cont.isActive) cont.resume(loc) }
                    .addOnFailureListener { if (cont.isActive) cont.resume(null) }
            }
        }.getOrNull()
        if (fusedFresh != null) return fusedFresh.toSample()

        // Fallback to platform LocationManager when Google Play Services is unavailable
        val lm = locationManager ?: return null
        val gps = runCatching { lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull()
        val net = runCatching { lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull()
        val best = listOfNotNull(gps, net).maxByOrNull { it.time }
        return best?.toSample()
    }

    @SuppressLint("MissingPermission")
    override fun observeLocationUpdates(
        intervalMs: Long,
        minDistanceMeters: Float,
    ): Flow<JourneyLocationSample> = callbackFlow {
        if (!hasLocationPermission()) {
            close()
            return@callbackFlow
        }

        val fusedCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.toSample()?.let { trySend(it) }
            }
        }

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, intervalMs)
            .setMinUpdateIntervalMillis((intervalMs / 2L).coerceAtLeast(1500L))
            .setMinUpdateDistanceMeters(minDistanceMeters)
            .setMaxUpdateDelayMillis(intervalMs * 2L)
            .build()

        var usingFused = false
        runCatching {
            fusedClient.requestLocationUpdates(request, fusedCallback, Looper.getMainLooper())
            usingFused = true
        }

        var legacyListener: LocationListener? = null
        if (!usingFused) {
            val lm = locationManager
            if (lm != null) {
                legacyListener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        trySend(location.toSample())
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                    override fun onProviderEnabled(provider: String) = Unit
                    override fun onProviderDisabled(provider: String) = Unit
                }
                val provider = if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                    LocationManager.GPS_PROVIDER
                } else {
                    LocationManager.NETWORK_PROVIDER
                }
                runCatching {
                    lm.requestLocationUpdates(provider, intervalMs, minDistanceMeters, legacyListener, Looper.getMainLooper())
                }
            }
        }

        awaitClose {
            if (usingFused) {
                runCatching { fusedClient.removeLocationUpdates(fusedCallback) }
            }
            legacyListener?.let { listener ->
                runCatching { locationManager?.removeUpdates(listener) }
            }
        }
    }

    private fun Location.toSample(): JourneyLocationSample = JourneyLocationSample(
        lat = latitude,
        lon = longitude,
        accuracyMeters = if (hasAccuracy()) accuracy else 25f,
        speedMps = if (hasSpeed()) speed else 0f,
        bearingDeg = if (hasBearing()) bearing else 0f,
        timestampEpochMs = if (time > 0L) time else System.currentTimeMillis(),
    )
}
