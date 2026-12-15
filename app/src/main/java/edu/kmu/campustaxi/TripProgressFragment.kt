package edu.kmu.campustaxi

import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import edu.kmu.campustaxi.databinding.FragmentTripProgressBinding
import kotlinx.coroutines.launch
import org.maplibre.android.MapLibre
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.annotations.PolylineOptions
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import java.util.Locale

class TripProgressFragment : Fragment() {

    private val model: BookingModel by activityViewModels()

    private var _binding: FragmentTripProgressBinding? = null
    private val binding get() = _binding!!

    private var mapView: MapView? = null
    private var map: MapLibreMap? = null
    private var mapStyleLoaded = false
    private var navigatedToNextScreen = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        MapLibre.getInstance(requireContext())

        _binding = FragmentTripProgressBinding.inflate(
            inflater,
            container,
            false
        )
        return binding.root
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?
    ) {
        super.onViewCreated(view, savedInstanceState)

        setupMap(savedInstanceState)
        setupButtons()
        observeTrip()
    }

    private fun navigateTo(fragment: Fragment) {
        if (navigatedToNextScreen) return

        navigatedToNextScreen = true

        parentFragmentManager.beginTransaction()
            .replace(R.id.content, fragment)
            .commit()
    }

    private fun setupButtons() {
        binding.tripHelp.setOnClickListener {
            AlertDialog.Builder(requireContext())
                .setTitle("Trip help")
                .setMessage(
                    "This is a demo trip.\n\n" +
                            "If you need assistance, please contact the campus taxi service."
                )
                .setPositiveButton("OK", null)
                .show()
        }
    }

    private fun observeTrip() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(
                Lifecycle.State.STARTED
            ) {
                model.state.collect { state ->

                    if (_binding == null) return@collect

                    val pickup =
                        Catalog.places[state.draft.pickup]

                    val destination =
                        Catalog.places[state.draft.destination]

                    val trip = state.trip

                    // 목적지
                    binding.tripDestination.text =
                        destination.label

                    // 운전자 이름
                    binding.tripDriver.text =
                        trip?.driver
                            ?.takeIf { it.isNotBlank() }
                            ?: "Driver information unavailable"

                    // 운전자 평점 및 운행 횟수
                    val ratingText =
                        if (trip != null && trip.driverRating > 0.0) {
                            String.format(
                                Locale.US,
                                "%.1f rating",
                                trip.driverRating
                            )
                        } else {
                            "Rating information unavailable"
                        }

                    val tripsText =
                        if (trip != null && trip.driverTrips > 0) {
                            "${trip.driverTrips} trips"
                        } else {
                            "Trip count unavailable"
                        }

                    binding.tripDriverDetails.text =
                        "$ratingText · $tripsText"

                    // 차량 정보
                    val vehicle =
                        trip?.vehicle
                            ?.takeIf { it.isNotBlank() }

                    val vehicleNumber =
                        trip?.vehicleNumber
                            ?.takeIf { it.isNotBlank() }

                    binding.tripVehicle.text =
                        when {
                            vehicle != null && vehicleNumber != null ->
                                "$vehicle / $vehicleNumber"

                            vehicle != null ->
                                vehicle

                            vehicleNumber != null ->
                                vehicleNumber

                            else ->
                                "Vehicle information unavailable"
                        }

                    // 도착 예정 시간
                    binding.tripEta.text =
                        trip?.estimatedArrival
                            ?.takeIf { it.isNotBlank() }
                            ?: "Demo arrival estimate unavailable"

                    // 지도 경로
                    drawRoute(
                        pickup,
                        destination,
                        state.route?.points
                    )

                    // 상태에 따른 화면 표시 및 이동
                    when (trip?.status) {

                        "SEARCHING" -> {
                            navigateTo(FindingDriverFragment())
                            return@collect
                        }

                        "ASSIGNED", "ARRIVING" -> {
                            navigateTo(DriverArrivingFragment())
                            return@collect
                        }

                        "IN_PROGRESS" -> {
                            binding.title.text =
                                "Enjoy the journey"

                            binding.tripSubtitle.text =
                                "To ${destination.label} · demo trip"

                            binding.tripStatus.text =
                                "Your trip is in progress."

                            binding.tripNote.text =
                                "Sit back and enjoy the journey."
                        }

                        "COMPLETED" -> {
                            navigateTo(ReceiptFragment())
                            return@collect
                        }

                        "CANCELLED" -> {
                            binding.title.text =
                                "Booking cancelled"

                            binding.tripSubtitle.text =
                                "This booking has been cancelled."

                            binding.tripStatus.text =
                                "Your trip was cancelled."

                            binding.tripNote.text =
                                "Please make a new booking if needed."
                        }

                        "NO_DRIVERS" -> {
                            navigateTo(FindingDriverFragment())
                            return@collect
                        }

                        else -> {
                            binding.title.text =
                                "Your campus ride"

                            binding.tripSubtitle.text =
                                "Waiting for the latest trip update."

                            binding.tripStatus.text =
                                "Waiting for trip status..."

                            binding.tripNote.text =
                                "Your booking status will update automatically."
                        }
                    }
                }
            }
        }
    }

    private fun setupMap(savedInstanceState: Bundle?) {
        mapView = binding.tripMapView
        mapView?.onCreate(savedInstanceState)

        mapView?.getMapAsync { mapLibreMap ->

            map = mapLibreMap

            val osmStyle = """
                {
                  "version": 8,
                  "sources": {
                    "osm": {
                      "type": "raster",
                      "tiles": ["${MapConfig.TILE}"],
                      "tileSize": 256,
                      "attribution": "© OpenStreetMap contributors"
                    }
                  },
                  "layers": [
                    {
                      "id": "base",
                      "type": "raster",
                      "source": "osm"
                    }
                  ]
                }
            """.trimIndent()

            mapLibreMap.setStyle(
                Style.Builder().fromJson(osmStyle)
            ) {
                mapStyleLoaded = true

                val state = model.state.value

                val pickup =
                    Catalog.places[state.draft.pickup]

                val destination =
                    Catalog.places[state.draft.destination]

                mapLibreMap.cameraPosition =
                    CameraPosition.Builder()
                        .target(
                            LatLng(pickup.lat, pickup.lon)
                        )
                        .zoom(14.5)
                        .build()

                drawRoute(
                    pickup,
                    destination,
                    state.route?.points
                )
            }
        }
    }

    private fun drawRoute(
        pickup: Place,
        destination: Place,
        points: List<Place>?
    ) {
        val currentMap = map ?: return
        if (!mapStyleLoaded) return

        currentMap.clear()

        currentMap.addMarker(
            MarkerOptions()
                .position(
                    LatLng(pickup.lat, pickup.lon)
                )
                .title("Pickup")
        )

        currentMap.addMarker(
            MarkerOptions()
                .position(
                    LatLng(destination.lat, destination.lon)
                )
                .title("Destination")
        )

        if (!points.isNullOrEmpty()) {

            val coordinates = points.map {
                LatLng(it.lat, it.lon)
            }

            if (coordinates.size >= 2) {
                currentMap.addPolyline(
                    PolylineOptions()
                        .addAll(coordinates)
                        .color(Color.rgb(22, 117, 104))
                        .width(4f)
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        mapView?.onStart()
    }

    override fun onResume() {
        super.onResume()
        mapView?.onResume()
    }

    override fun onPause() {
        mapView?.onPause()
        super.onPause()
    }

    override fun onStop() {
        mapView?.onStop()
        super.onStop()
    }

    override fun onLowMemory() {
        super.onLowMemory()
        mapView?.onLowMemory()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        mapView?.onSaveInstanceState(outState)
    }

    override fun onDestroyView() {
        mapView?.onDestroy()
        mapView = null
        map = null
        mapStyleLoaded = false
        _binding = null
        super.onDestroyView()
    }
}