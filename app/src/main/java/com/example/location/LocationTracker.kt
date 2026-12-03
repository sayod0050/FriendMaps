package com.example.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

class LocationTracker(context: Context) {
    private val appContext = context.applicationContext
    private val fusedClient = LocationServices.getFusedLocationProviderClient(appContext)
    private val locationManager = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasFineLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isLocationEnabled(): Boolean {
        val manager = locationManager ?: return false
        return LocationManagerCompat.isLocationEnabled(manager)
    }

    @SuppressLint("MissingPermission")
    suspend fun getLastKnownOrCurrentLocation(): Location? {
        if (!hasLocationPermission()) return null

        val fineGranted = hasFineLocationPermission()
        val priority = if (fineGranted) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }

        // 1. Check cached fused location; skip straight to it ONLY if very fresh (< 15s) and accurate (<= 35m)
        val cachedFused = try {
            fusedClient.lastLocation.await()
        } catch (_: Exception) {
            null
        }
        if (
            cachedFused != null &&
            (System.currentTimeMillis() - cachedFused.time) < 15_000L &&
            (!fineGranted || !cachedFused.hasAccuracy() || cachedFused.accuracy <= 35f)
        ) {
            return cachedFused
        }

        // 2. Request a fresh high-accuracy fused location fix
        val cts = CancellationTokenSource()
        val freshFused = withTimeoutOrNull(8_000L) {
            try {
                fusedClient.getCurrentLocation(priority, cts.token).await()
            } catch (_: Exception) {
                null
            }
        }
        if (freshFused == null) {
            cts.cancel()
        } else {
            return freshFused
        }

        // 3. Query Android LocationManager directly (prefer GPS_PROVIDER over NETWORK_PROVIDER)
        val manager = locationManager
        if (manager != null) {
            val activeProviders = if (fineGranted) {
                listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            } else {
                listOf(LocationManager.NETWORK_PROVIDER)
            }

            for (provider in activeProviders) {
                val enabled = try {
                    manager.isProviderEnabled(provider)
                } catch (_: Exception) {
                    false
                }
                if (!enabled) continue

                val signal = CancellationSignal()
                val fix = withTimeoutOrNull(6_000L) {
                    suspendCancellableCoroutine { cont ->
                        cont.invokeOnCancellation { signal.cancel() }
                        try {
                            LocationManagerCompat.getCurrentLocation(
                                manager,
                                provider,
                                signal,
                                ContextCompat.getMainExecutor(appContext)
                            ) { location ->
                                if (cont.isActive) cont.resume(location)
                            }
                        } catch (_: Exception) {
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                }
                if (fix == null) {
                    signal.cancel()
                } else {
                    return fix
                }
            }

            val lastGps = try {
                if (fineGranted && manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                    manager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            }
            if (lastGps != null) return lastGps

            val lastNetwork = try {
                if (manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                    manager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            }
            if (lastNetwork != null) return lastNetwork
        }

        return cachedFused
    }

    @SuppressLint("MissingPermission")
    fun observeLocationUpdates(intervalMs: Long = 5_000L): Flow<Location> = callbackFlow {
        if (!hasLocationPermission()) {
            close()
            return@callbackFlow
        }

        val fineGranted = hasFineLocationPermission()
        val priority = if (fineGranted) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }

        val request = LocationRequest.Builder(priority, intervalMs)
            .setMinUpdateIntervalMillis(2_500L)
            .setWaitForAccurateLocation(fineGranted)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { trySend(it) }
            }
        }

        try {
            fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
        } catch (_: Exception) {
            close()
            return@callbackFlow
        }

        awaitClose {
            try {
                fusedClient.removeLocationUpdates(callback)
            } catch (_: Exception) {
            }
        }
    }
}
