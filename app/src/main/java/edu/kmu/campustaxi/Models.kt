package edu.kmu.campustaxi

data class Place(
    val id: String,
    val label: String,
    val lat: Double,
    val lon: Double
)

object Catalog {
    // Demo locations. Coordinates are approximate map points.
    val places = listOf(
        Place("campus", "Seongseo Campus", 35.8536, 128.4800),
        Place("station", "Keimyung University Station", 35.8518, 128.4780),
        Place("gangchang", "Gangchang Station", 35.8540, 128.4785),
        Place("dongsan_hospital", "Dongsan Hospital", 35.8695, 128.5830)
    )
}

data class Ride(
    val id: String,
    val label: String,
    val base: Long,
    val seats: Int,
    val description: String,
    val estimatedMinutes: Int
)

val rides = listOf(
    Ride("campus_mini", "Campus Mini", 5400, 4, "4 seats · demo 3 min", 3),
    Ride("campus_plus", "Campus Plus", 6800, 4, "Roomier · demo 6 min", 6),
    Ride("campus_xl", "Campus XL", 9000, 6, "6 seats · demo 8 min", 8)
)

data class Draft(
    val pickup: Int = 0,
    val destination: Int = 1,
    val ride: Int = 0,
    val passengers: Int = 1
)

data class Preview(
    val metres: Int,
    val seconds: Int,
    val points: List<Place>,
    val source: String
)


data class Request(
    val pickup: String = "",
    val destination: String = "",
    val rideId: String = "",
    val passengers: Int = 1,
    val pickupLat: Double = 0.0,
    val pickupLon: Double = 0.0,
    val destinationLat: Double = 0.0,
    val destinationLon: Double = 0.0,
    val scheduledDate: String = "",
    val scheduledTime: String = "09:00",
    val paymentMethod: String = "Demo wallet"
)


data class Trip(
    val status: String = "SEARCHING",
    val fareWon: Long = 0,
    val driver: String = "",
    val updatedAt: Long = 0,
    val note: String = "",

    // Driver information
    val driverRating: Double = 0.0,
    val driverTrips: Int = 0,

    // Vehicle information
    val vehicle: String = "",
    val vehicleNumber: String = "",

    // Demo arrival estimate
    val estimatedArrival: String = ""
)

val terminalStatuses = setOf(
    "COMPLETED",
    "CANCELLED",
    "NO_DRIVERS"
)

val statuses = setOf(
    "SEARCHING",
    "ASSIGNED",
    "ARRIVING",
    "IN_PROGRESS"
) + terminalStatuses

fun fare(base: Long, metres: Int): Long {
    require(metres in 1..100000)
    require(base in 0..1000000)

    return base + ((metres + 999) / 1000) * 700L
}

fun canCancel(status: String) =
    status in setOf(
        "SEARCHING",
        "ASSIGNED",
        "ARRIVING"
    )

fun canMove(from: String, to: String): Boolean =
    when (from) {
        "SEARCHING" ->
            to in setOf("ASSIGNED", "CANCELLED", "NO_DRIVERS")

        "ASSIGNED" ->
            to in setOf("ARRIVING", "CANCELLED")

        "ARRIVING" ->
            to in setOf("IN_PROGRESS", "CANCELLED")

        "IN_PROGRESS" ->
            to == "COMPLETED"

        else -> false
    }
