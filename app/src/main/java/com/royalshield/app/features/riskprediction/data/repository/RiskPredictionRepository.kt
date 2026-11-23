package com.royalshield.app.features.riskprediction.data.repository

import android.util.Log
import com.google.android.gms.maps.model.LatLng
import com.royalshield.app.features.riskprediction.data.models.NormalizedHotspot
import com.royalshield.app.features.riskprediction.data.models.NormalizedRiskZone
import com.royalshield.app.features.riskprediction.data.models.RiskLevel
import com.royalshield.app.features.riskprediction.data.models.RiskTrend
import com.royalshield.app.features.riskprediction.data.remote.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Repository for Risk Prediction API
 * Handles all backend communication with fail-closed error handling.
 */
class RiskPredictionRepository(
    private val api: RiskPredictionApi = RiskApiClient.api
) {
    private val TAG = "RiskPredictionRepository"

    /**
     * Get risk heatmap for bounding box.
     */
    suspend fun getRiskMap(
        minLat: Double,
        minLng: Double,
        maxLat: Double,
        maxLng: Double,
        resolution: Int = 9
    ): Result<RiskMapResponse> = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Fetching risk map: ($minLat,$minLng) to ($maxLat,$maxLng)")
            
            val response = api.getRiskMap(minLat, minLng, maxLat, maxLng, resolution)
            
            if (response.isSuccessful && response.body() != null) {
                val body = response.body()!!
                Log.d(TAG, "Risk map fetched: ${body.features.size} zones")
                Result.success(body)
            } else {
                val error = "API error: ${response.code()} ${response.message()}"
                Log.e(TAG, error)
                Result.failure(Exception(error))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Network error: ${e.message}", e)
            Result.failure(e)
        }
    }

    /**
     * Get normalized risk zones for the UI
     */
    suspend fun getNormalizedRiskZones(
        minLat: Double,
        minLng: Double,
        maxLat: Double,
        maxLng: Double,
        resolution: Int = 9
    ): Result<List<NormalizedRiskZone>> = withContext(Dispatchers.Default) {
        getRiskMap(minLat, minLng, maxLat, maxLng, resolution).map { response ->
            response.features.mapNotNull { feature ->
                try {
                    val coords = feature.geometry.coordinates.firstOrNull() ?: return@mapNotNull null
                    val poly = coords.map { pt -> LatLng(pt[1], pt[0]) }
                    val avgLat = poly.map { it.latitude }.average()
                    val avgLng = poly.map { it.longitude }.average()

                    NormalizedRiskZone(
                        h3Cell = feature.properties.h3Cell,
                        latitude = avgLat,
                        longitude = avgLng,
                        riskScore = feature.properties.riskScore,
                        riskLevel = RiskLevel.fromString(feature.properties.riskLevel),
                        confidence = null,
                        trend = RiskTrend.STABLE,
                        trendPercentage = null,
                        incidents = feature.properties.eventCount,
                        updatedAt = response.metadata.generatedAt,
                        polygon = poly
                    )
                } catch (e: Exception) {
                    null
                }
            }
        }
    }
    
    /**
     * Get zone details
     */
    suspend fun getZoneDetails(h3Cell: String): Result<ZoneDetailsResponse> = withContext(Dispatchers.IO) {
        try {
            val response = api.getZoneDetails(h3Cell)
            
            if (response.isSuccessful && response.body() != null) {
                Result.success(response.body()!!)
            } else {
                Result.failure(Exception("Failed to fetch zone details: ${response.code()}"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching zone details: ${e.message}", e)
            Result.failure(e)
        }
    }
    
    /**
     * Get current hotspots.
     */
    suspend fun getHotspots(
        minLat: Double? = null,
        minLng: Double? = null,
        maxLat: Double? = null,
        maxLng: Double? = null,
        severity: String? = null,
        timeWindowDays: Int = 30
    ): Result<HotspotsResponse> = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Fetching hotspots...")
            
            val response = api.getHotspots(
                minLat, minLng, maxLat, maxLng,
                hotspotType = null,
                severity = severity,
                timeWindowDays = timeWindowDays
            )
            
            if (response.isSuccessful && response.body() != null) {
                val body = response.body()!!
                Log.d(TAG, "Hotspots fetched: ${body.hotspots.size} clusters")
                Result.success(body)
            } else {
                Result.failure(Exception("Failed to fetch hotspots: ${response.code()}"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching hotspots: ${e.message}", e)
            Result.failure(e)
        }
    }

    /**
     * Get normalized hotspots for UI
     */
    suspend fun getNormalizedHotspots(
        minLat: Double? = null,
        minLng: Double? = null,
        maxLat: Double? = null,
        maxLng: Double? = null,
        severity: String? = null
    ): Result<List<NormalizedHotspot>> = withContext(Dispatchers.Default) {
        getHotspots(minLat, minLng, maxLat, maxLng, severity).map { response ->
            response.hotspots.map { h ->
                NormalizedHotspot(
                    hotspotId = h.hotspotId,
                    h3Cell = h.h3Cell,
                    latitude = h.center.lat,
                    longitude = h.center.lng,
                    riskScore = h.riskScore,
                    riskLevel = RiskLevel.fromString(h.riskLevel),
                    radiusMeters = h.radiusMeters,
                    eventCount = h.eventCount,
                    confidence = null,
                    updatedAt = response.metadata.generatedAt
                )
            }
        }
    }
    
    /**
     * Predict risk for location (returns full response)
     */
    suspend fun predictRiskResponse(
        lat: Double,
        lng: Double,
        predictionDate: String? = null
    ): Result<PredictRiskResponse> = withContext(Dispatchers.IO) {
        try {
            val request = PredictRiskRequest(
                locations = listOf(LocationInput(lat, lng)),
                predictionDate = predictionDate
            )
            
            val response = api.predictRisk(request)
            
            if (response.isSuccessful && response.body() != null) {
                Result.success(response.body()!!)
            } else {
                val errorMsg = response.errorBody()?.string() ?: response.message()
                Log.w(TAG, "Risk prediction API returned code ${response.code()}: $errorMsg")
                Result.failure(Exception("Failed to predict risk: ${response.code()} $errorMsg"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error predicting risk: ${e.message}", e)
            Result.failure(e)
        }
    }

    /**
     * Predict risk for location (returns first prediction)
     */
    suspend fun predictRisk(
        lat: Double,
        lng: Double
    ): Result<RiskPrediction> = withContext(Dispatchers.IO) {
        predictRiskResponse(lat, lng).mapCatching { response ->
            response.predictions.firstOrNull() ?: throw Exception("No prediction returned")
        }
    }
    
    /**
     * Get prediction explanation
     */
    suspend fun explainPrediction(h3Cell: String): Result<PredictionExplanation> = withContext(Dispatchers.IO) {
        try {
            val response = api.explainPrediction(h3Cell)
            
            if (response.isSuccessful && response.body() != null) {
                Result.success(response.body()!!)
            } else {
                Result.failure(Exception("Failed to get explanation"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting explanation: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun getMapLayers(
        minLat: Double,
        minLng: Double,
        maxLat: Double,
        maxLng: Double,
        layers: String = "cameras,police,speed,protest,theft,cyber"
    ): Result<MapLayersResponse> = withContext(Dispatchers.IO) {
        try {
            val response = api.getMapLayers(minLat, minLng, maxLat, maxLng, layers)
            if (response.isSuccessful && response.body() != null) {
                Result.success(response.body()!!)
            } else {
                Result.failure(Exception("Failed to fetch map layers"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching map layers: ${e.message}", e)
            Result.failure(e)
        }
    }
}

