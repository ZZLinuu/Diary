package com.example.weatherforecast.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * 只申请大致位置：天气只需城市级精度。
 * 权限的"是否已问过"也记在这里，保证用户拒绝后不再反复弹窗。
 */
class LocationProvider(private val context: Context) {

    private val client: FusedLocationProviderClient by lazy {
        LocationServices.getFusedLocationProviderClient(context)
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    /** 从未申请过才需要弹窗；曾拒绝过就直接走省市选择 */
    fun shouldAskPermission(): Boolean =
        !hasPermission() && !prefs.getBoolean(KEY_PERMISSION_ASKED, false)

    fun markPermissionAsked() {
        prefs.edit().putBoolean(KEY_PERMISSION_ASKED, true).apply()
    }

    /**
     * 取当前坐标：先用"最后已知位置"（几乎立刻返回），
     * 拿不到再要一次低功耗定位。整体由调用方做超时保护。
     */
    suspend fun currentLocation(): Location? {
        if (!hasPermission()) return null
        val lastKnown = withTimeoutOrNull(LAST_KNOWN_TIMEOUT_MS) { requestLastLocation() }
        if (lastKnown != null) return lastKnown
        return withTimeoutOrNull(FRESH_TIMEOUT_MS) { requestFreshLocation() }
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestLastLocation(): Location? = suspendCancellableCoroutine { cont ->
        client.lastLocation
            .addOnCompleteListener { task ->
                // Task 本身不可取消；超时后只丢弃结果，避免恢复已取消的协程。
                if (!cont.isActive) return@addOnCompleteListener
                cont.resume(if (task.isSuccessful) task.result else null)
            }
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestFreshLocation(): Location? = suspendCancellableCoroutine { cont ->
        val tokenSource = CancellationTokenSource()
        cont.invokeOnCancellation { tokenSource.cancel() }
        client.getCurrentLocation(Priority.PRIORITY_LOW_POWER, tokenSource.token)
            .addOnCompleteListener { task ->
                if (!cont.isActive) {
                    tokenSource.cancel()
                    return@addOnCompleteListener
                }
                tokenSource.cancel()
                cont.resume(if (task.isSuccessful) task.result else null)
            }
    }

    private companion object {
        const val PREFS_NAME = "location_state"
        const val KEY_PERMISSION_ASKED = "permission_asked"
        const val LAST_KNOWN_TIMEOUT_MS = 1_500L
        const val FRESH_TIMEOUT_MS = 2_500L
    }
}
