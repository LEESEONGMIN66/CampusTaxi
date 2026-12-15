package edu.kmu.campustaxi

import kotlinx.coroutines.delay
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import kotlin.math.ceil
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// Keep DEMO true for the classroom demonstration.
object MapConfig {

    const val DEMO = true

    const val ROUTER =
        "https://router.project-osrm.org/"

    const val TILE =
        "https://tile.openstreetmap.org/{z}/{x}/{y}.png"
}

data class Geometry(
    val type: String?,
    val coordinates: List<List<Double>>?
)

data class Road(
    val distance: Double?,
    val duration: Double?,
    val geometry: Geometry?
)

data class RoadResponse(
    val code: String?,
    val routes: List<Road>?
)

interface RouteApi {

    @GET("route/v1/driving/{points}?overview=full&geometries=geojson")
    suspend fun route(
        @Path("points") points: String
    ): RoadResponse
}

class Routes {

    private val api = Retrofit.Builder()
        .baseUrl(MapConfig.ROUTER)
        .addConverterFactory(
            GsonConverterFactory.create()
        )
        .build()
        .create(RouteApi::class.java)

    suspend fun preview(
        from: Place,
        to: Place
    ): Preview? {

        // Same starting and destination location.
        if (from.id == to.id) {
            return null
        }

        // Reject locations that are not registered in Catalog.
        if (
            from !in Catalog.places ||
            to !in Catalog.places
        ) {
            return null
        }

        // Demo mode supports all registered locations.
        if (MapConfig.DEMO) {

            delay(600)

            // Required demo distance:
            // Seongseo Campus -> Keimyung University Station.
            val distance = if (
                from.id == "campus" &&
                to.id == "station"
            ) {
                1250
            } else {
                calculateDistance(from, to)
            }

            // Demo travel time assumes an approximate speed.
            // This is not a real road route or traffic estimate.
            val duration = ceil(distance / 8.0)
                .toInt()
                .coerceAtLeast(60)

            return Preview(
                metres = distance,
                seconds = duration,
                points = listOf(from, to),
                source = "DEMO: straight-line estimate, not road directions"
            )
        }

        // Real road route mode.
        val result = api.route(
            "${from.lon},${from.lat};${to.lon},${to.lat}"
        )

        if (result.code == "NoRoute") {
            return null
        }

        require(result.code == "Ok")

        val road = result.routes?.firstOrNull()
            ?: return null

        val distance = requireNotNull(road.distance)
        val duration = requireNotNull(road.duration)

        require(
            distance.isFinite() &&
                    ceil(distance) in 1.0..100000.0
        )

        require(
            duration.isFinite() &&
                    duration in 0.0..604800.0
        )

        require(road.geometry?.type == "LineString")

        val coordinates =
            requireNotNull(road.geometry?.coordinates)

        val points = coordinates.mapIndexed { index, pair ->

            require(
                pair.size >= 2 &&
                        pair[0].isFinite() &&
                        pair[1].isFinite()
            )

            require(
                pair[0] in -180.0..180.0 &&
                        pair[1] in -90.0..90.0
            )

            Place(
                id = index.toString(),
                label = "Route point",
                lat = pair[1],
                lon = pair[0]
            )
        }

        require(points.size >= 2)

        return Preview(
            metres = ceil(distance).toInt(),
            seconds = ceil(duration).toInt(),
            points = points,
            source = "OSRM road estimate"
        )
    }

    // Calculate approximate straight-line distance
    // between two locations.
    private fun calculateDistance(
        from: Place,
        to: Place
    ): Int {

        val earthRadius = 6371000.0

        val lat1 = Math.toRadians(from.lat)
        val lat2 = Math.toRadians(to.lat)

        val deltaLat = Math.toRadians(to.lat - from.lat)
        val deltaLon = Math.toRadians(to.lon - from.lon)

        val a =
            sin(deltaLat / 2).pow(2) +
                    cos(lat1) *
                    cos(lat2) *
                    sin(deltaLon / 2).pow(2)

        val c = 2 * asin(sqrt(a))

        return (earthRadius * c)
            .toInt()
            .coerceAtLeast(1)
    }
}
