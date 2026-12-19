package com.example.kloth.data.repository

import android.content.Context
import com.example.kloth.R
import com.example.kloth.data.datasource.services.LocationDataSource
import com.example.kloth.data.local.Coordinates
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

private const val COORDINATE_DECIMALS = 3
private val SCALE = Math.pow(10.0, COORDINATE_DECIMALS.toDouble())

// Obtiene la ubicación y la redondea 3 decimales (~110 m)
@Singleton
class LocationRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val locationDataSource: LocationDataSource
) {
    suspend fun getCurrentCoordinates(): Result<Coordinates> {
        val ubicacion = locationDataSource.getCurrentLocation()
            ?: return Result.failure(Exception(context.getString(R.string.location_unavailable)))
        val rounded = Coordinates(
            latitude = (ubicacion.latitude * SCALE).roundToInt() / SCALE,
            longitude = (ubicacion.longitude * SCALE).roundToInt() / SCALE
        )
        return Result.success(rounded)
    }
}
