package com.royalshield.app.features.riskprediction

import com.royalshield.app.features.riskprediction.data.remote.*
import com.royalshield.app.features.riskprediction.data.repository.RiskPredictionRepository
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import retrofit2.Response
import java.io.IOException

class RiskPredictionApiIntegrationTest {

    private val moshi: Moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    private val sample200Json = """
    {
      "status": "DEGRADED",
      "predictions": [
        {
          "location": {
            "lat": 25.789887,
            "lng": -80.218348
          },
          "h3_cell": "8944a11744bffff",
          "predicted_event_count": 2.7298531532287598,
          "predicted_risk_score": 37.65314694108634,
          "predicted_risk_level": "MEDIUM",
          "confidence": null,
          "prediction_date": "2026-09-24"
        }
      ],
      "total_requested": 1,
      "total_predicted": 1,
      "prediction_date": "2026-09-24",
      "generated_at": "2026-09-18T03:54:25.633482+00:00",
      "data_freshness": "2025-12-15",
      "sources": [
        "Miami-Dade Sheriff Office Internal Affairs"
      ],
      "model_version": "forecast-20260918T035254Z",
      "confidence": null
    }
    """.trimIndent()

    private val sample503Json = """
    {
      "detail": {
        "status": "UNAVAILABLE",
        "generated_at": "2026-09-18T03:53:32.015889Z",
        "data_freshness": null,
        "sources": [],
        "model_version": null,
        "confidence": null,
        "reason": "Forecast data is not currently available"
      }
    }
    """.trimIndent()

    @Test
    fun testMoshiParsesReal200PredictionWithNullableConfidence() {
        val adapter = moshi.adapter(PredictRiskResponse::class.java)
        val response = adapter.fromJson(sample200Json)

        assertNotNull(response)
        assertEquals("DEGRADED", response!!.status)
        assertEquals(1, response.totalRequested)
        assertEquals(1, response.totalPredicted)
        assertEquals("2026-09-24", response.predictionDate)
        assertEquals("2025-12-15", response.dataFreshness)
        assertEquals("forecast-20260918T035254Z", response.modelVersion)
        assertNull("Root confidence must be null without crashing", response.confidence)
        assertEquals(listOf("Miami-Dade Sheriff Office Internal Affairs"), response.sources)

        assertEquals(1, response.predictions.size)
        val pred = response.predictions[0]
        assertEquals("8944a11744bffff", pred.h3Cell)
        assertEquals("MEDIUM", pred.predictedRiskLevel)
        assertEquals(37.6531, pred.predictedRiskScore, 0.01)
        assertNull("Item confidence must be null without crashing", pred.confidence)
        assertEquals(2.7298, pred.predictedEventCount!!, 0.01)
        assertEquals(25.789887, pred.location["lat"]!!, 0.0001)
        assertEquals(-80.218348, pred.location["lng"]!!, 0.0001)
    }

    @Test
    fun testRepositoryPredictRiskReturnsRealDataAndModelVersion() = runTest {
        val parsedResponse = moshi.adapter(PredictRiskResponse::class.java).fromJson(sample200Json)!!

        val fakeApi = object : RiskPredictionApi {
            override suspend fun predictRisk(request: PredictRiskRequest): Response<PredictRiskResponse> {
                assertEquals(1, request.locations.size)
                assertEquals(25.789887, request.locations[0].lat, 0.0001)
                assertEquals(-80.218348, request.locations[0].lng, 0.0001)
                return Response.success(parsedResponse)
            }

            override suspend fun getRiskMap(minLat: Double, minLng: Double, maxLat: Double, maxLng: Double, resolution: Int, dateFilter: String?): Response<RiskMapResponse> = throw UnsupportedOperationException()
            override suspend fun getZoneDetails(h3Cell: String): Response<ZoneDetailsResponse> = throw UnsupportedOperationException()
            override suspend fun getRiskHistory(h3Cell: String, startDate: String, endDate: String): Response<Map<String, Any>> = throw UnsupportedOperationException()
            override suspend fun getHotspots(minLat: Double?, minLng: Double?, maxLat: Double?, maxLng: Double?, hotspotType: String?, severity: String?, timeWindowDays: Int): Response<HotspotsResponse> = throw UnsupportedOperationException()
            override suspend fun predictHotspots(minLat: Double?, minLng: Double?, maxLat: Double?, maxLng: Double?, daysAhead: Int): Response<Map<String, Any>> = throw UnsupportedOperationException()
            override suspend fun getNearbyHotspots(lat: Double, lng: Double, radiusMeters: Double): Response<Map<String, Any>> = throw UnsupportedOperationException()
            override suspend fun explainPrediction(h3Cell: String, predictionDate: String?): Response<PredictionExplanation> = throw UnsupportedOperationException()
            override suspend fun getTrendForecast(h3Cell: String, days: Int): Response<Map<String, Any>> = throw UnsupportedOperationException()
            override suspend fun getMapLayers(minLat: Double, minLng: Double, maxLat: Double, maxLng: Double, layers: String): Response<MapLayersResponse> = throw UnsupportedOperationException()
        }

        val repository = RiskPredictionRepository(fakeApi)
        val result = repository.predictRisk(25.789887, -80.218348)

        assertTrue(result.isSuccess)
        val prediction = result.getOrNull()!!
        assertEquals("8944a11744bffff", prediction.h3Cell)
        assertEquals(37.6531, prediction.predictedRiskScore, 0.01)
        assertEquals("MEDIUM", prediction.predictedRiskLevel)
        assertNull(prediction.confidence)

        val fullResult = repository.predictRiskResponse(25.789887, -80.218348)
        assertTrue(fullResult.isSuccess)
        val full = fullResult.getOrNull()!!
        assertEquals("forecast-20260918T035254Z", full.modelVersion)
        assertEquals("DEGRADED", full.status)
        assertEquals("2025-12-15", full.dataFreshness)
    }

    @Test
    fun testRepositoryHandles503UnavailableFailClosedWithoutSimulatedFallback() = runTest {
        val fakeApi = object : RiskPredictionApi {
            override suspend fun predictRisk(request: PredictRiskRequest): Response<PredictRiskResponse> {
                val errorBody = sample503Json.toResponseBody("application/json".toMediaTypeOrNull())
                return Response.error(503, errorBody)
            }

            override suspend fun getRiskMap(minLat: Double, minLng: Double, maxLat: Double, maxLng: Double, resolution: Int, dateFilter: String?): Response<RiskMapResponse> = throw UnsupportedOperationException()
            override suspend fun getZoneDetails(h3Cell: String): Response<ZoneDetailsResponse> = throw UnsupportedOperationException()
            override suspend fun getRiskHistory(h3Cell: String, startDate: String, endDate: String): Response<Map<String, Any>> = throw UnsupportedOperationException()
            override suspend fun getHotspots(minLat: Double?, minLng: Double?, maxLat: Double?, maxLng: Double?, hotspotType: String?, severity: String?, timeWindowDays: Int): Response<HotspotsResponse> = throw UnsupportedOperationException()
            override suspend fun predictHotspots(minLat: Double?, minLng: Double?, maxLat: Double?, maxLng: Double?, daysAhead: Int): Response<Map<String, Any>> = throw UnsupportedOperationException()
            override suspend fun getNearbyHotspots(lat: Double, lng: Double, radiusMeters: Double): Response<Map<String, Any>> = throw UnsupportedOperationException()
            override suspend fun explainPrediction(h3Cell: String, predictionDate: String?): Response<PredictionExplanation> = throw UnsupportedOperationException()
            override suspend fun getTrendForecast(h3Cell: String, days: Int): Response<Map<String, Any>> = throw UnsupportedOperationException()
            override suspend fun getMapLayers(minLat: Double, minLng: Double, maxLat: Double, maxLng: Double, layers: String): Response<MapLayersResponse> = throw UnsupportedOperationException()
        }

        val repository = RiskPredictionRepository(fakeApi)
        val result = repository.predictRisk(0.0, 0.0)

        assertTrue("Result must be failure on HTTP 503", result.isFailure)
        val error = result.exceptionOrNull()
        assertNotNull(error)
        assertTrue("Error message must indicate HTTP 503", error!!.message!!.contains("503"))
        assertTrue("Error must contain UNAVAILABLE or fail-closed reason", error.message!!.contains("UNAVAILABLE"))
    }

    @Test
    fun riskMapDoesNotReturnCachedDataAfterHttp503() = runTest {
        val repository = RiskPredictionRepository(CacheThenFailureApi(FailureKind.HTTP_503))

        assertTrue(repository.getRiskMap(25.70, -80.30, 25.80, -80.10).isSuccess)

        val unavailable = repository.getRiskMap(25.70, -80.30, 25.80, -80.10)

        assertTrue("A later HTTP 503 must reach the ViewModel as a failure", unavailable.isFailure)
        assertTrue(unavailable.exceptionOrNull()?.message?.contains("503") == true)
    }

    @Test
    fun riskMapDoesNotReturnCachedDataAfterNetworkFailure() = runTest {
        val repository = RiskPredictionRepository(CacheThenFailureApi(FailureKind.NETWORK))

        assertTrue(repository.getRiskMap(25.70, -80.30, 25.80, -80.10).isSuccess)

        val unavailable = repository.getRiskMap(25.70, -80.30, 25.80, -80.10)

        assertTrue("A later network failure must reach the ViewModel as a failure", unavailable.isFailure)
        assertTrue(unavailable.exceptionOrNull() is IOException)
    }

    @Test
    fun hotspotsDoNotReturnCachedDataAfterHttp503() = runTest {
        val repository = RiskPredictionRepository(CacheThenFailureApi(FailureKind.HTTP_503))

        assertTrue(repository.getHotspots().isSuccess)

        val unavailable = repository.getHotspots()

        assertTrue("A later HTTP 503 must reach the ViewModel as a failure", unavailable.isFailure)
        assertTrue(unavailable.exceptionOrNull()?.message?.contains("503") == true)
    }

    @Test
    fun hotspotsDoNotReturnCachedDataAfterNetworkFailure() = runTest {
        val repository = RiskPredictionRepository(CacheThenFailureApi(FailureKind.NETWORK))

        assertTrue(repository.getHotspots().isSuccess)

        val unavailable = repository.getHotspots()

        assertTrue("A later network failure must reach the ViewModel as a failure", unavailable.isFailure)
        assertTrue(unavailable.exceptionOrNull() is IOException)
    }

    private enum class FailureKind {
        HTTP_503,
        NETWORK,
    }

    private inner class CacheThenFailureApi(
        private val failureKind: FailureKind,
    ) : UnsupportedRiskPredictionApi() {
        private var riskMapRequests = 0
        private var hotspotRequests = 0

        override suspend fun getRiskMap(
            minLat: Double,
            minLng: Double,
            maxLat: Double,
            maxLng: Double,
            resolution: Int,
            dateFilter: String?,
        ): Response<RiskMapResponse> {
            riskMapRequests += 1
            return if (riskMapRequests == 1) {
                Response.success(
                    RiskMapResponse(
                        type = "FeatureCollection",
                        features = emptyList(),
                        metadata = RiskMapMetadata(
                            bbox = BoundingBox(25.70, -80.30, 25.80, -80.10),
                            resolution = 9,
                            zoneCount = 0,
                            generatedAt = "2026-10-15T00:00:00Z",
                        ),
                    ),
                )
            } else {
                unavailableRiskMapResponse()
            }
        }

        override suspend fun getHotspots(
            minLat: Double?,
            minLng: Double?,
            maxLat: Double?,
            maxLng: Double?,
            hotspotType: String?,
            severity: String?,
            timeWindowDays: Int,
        ): Response<HotspotsResponse> {
            hotspotRequests += 1
            return if (hotspotRequests == 1) {
                Response.success(
                    HotspotsResponse(
                        hotspots = emptyList(),
                        totalCount = 0,
                        metadata = HotspotMetadata(
                            clustersFound = 0,
                            totalEvents = 0,
                            recentEvents = 0,
                            noisePoints = 0,
                            timeWindowDays = 30,
                            generatedAt = "2026-10-15T00:00:00Z",
                        ),
                    ),
                )
            } else {
                unavailableHotspotsResponse()
            }
        }

        private fun unavailableRiskMapResponse(): Response<RiskMapResponse> {
            if (failureKind == FailureKind.NETWORK) throw IOException("network unavailable")
            return Response.error(
                503,
                sample503Json.toResponseBody("application/json".toMediaTypeOrNull()),
            )
        }

        private fun unavailableHotspotsResponse(): Response<HotspotsResponse> {
            if (failureKind == FailureKind.NETWORK) throw IOException("network unavailable")
            return Response.error(
                503,
                sample503Json.toResponseBody("application/json".toMediaTypeOrNull()),
            )
        }
    }

    private abstract class UnsupportedRiskPredictionApi : RiskPredictionApi {
        override suspend fun predictRisk(request: PredictRiskRequest): Response<PredictRiskResponse> =
            throw UnsupportedOperationException()

        override suspend fun getZoneDetails(h3Cell: String): Response<ZoneDetailsResponse> =
            throw UnsupportedOperationException()

        override suspend fun getRiskHistory(
            h3Cell: String,
            startDate: String,
            endDate: String,
        ): Response<Map<String, Any>> = throw UnsupportedOperationException()

        override suspend fun predictHotspots(
            minLat: Double?,
            minLng: Double?,
            maxLat: Double?,
            maxLng: Double?,
            daysAhead: Int,
        ): Response<Map<String, Any>> = throw UnsupportedOperationException()

        override suspend fun getNearbyHotspots(
            lat: Double,
            lng: Double,
            radiusMeters: Double,
        ): Response<Map<String, Any>> = throw UnsupportedOperationException()

        override suspend fun explainPrediction(
            h3Cell: String,
            predictionDate: String?,
        ): Response<PredictionExplanation> = throw UnsupportedOperationException()

        override suspend fun getTrendForecast(
            h3Cell: String,
            days: Int,
        ): Response<Map<String, Any>> = throw UnsupportedOperationException()

        override suspend fun getMapLayers(
            minLat: Double,
            minLng: Double,
            maxLat: Double,
            maxLng: Double,
            layers: String,
        ): Response<MapLayersResponse> = throw UnsupportedOperationException()
    }
}
