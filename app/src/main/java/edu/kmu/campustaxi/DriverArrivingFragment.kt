package edu.kmu.campustaxi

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
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import edu.kmu.campustaxi.databinding.FragmentDriverArrivingBinding
import kotlinx.coroutines.launch
import org.maplibre.android.MapLibre
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.annotations.PolylineOptions
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

class DriverArrivingFragment : Fragment() {

    private val model: BookingModel by activityViewModels()

    private var _binding: FragmentDriverArrivingBinding? = null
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

        _binding = FragmentDriverArrivingBinding.inflate(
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
        observeTripStatus()
    }

    private fun navigateTo(fragment: Fragment) {
        if (navigatedToNextScreen) return

        navigatedToNextScreen = true

        parentFragmentManager.beginTransaction()
            .replace(R.id.content, fragment)
            .commit()
    }

    private fun setupButtons() {
        binding.messageDriver.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Message driver")
                .setMessage("Messaging is simulated in this demo.")
                .setPositiveButton("OK", null)
                .show()
        }

        binding.callDriver.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Call driver")
                .setMessage("Calling is simulated in this demo.")
                .setPositiveButton("OK", null)
                .show()
        }

        binding.cancelRide.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Cancel this ride?")
                .setMessage(
                    "Your cancellation request will be sent to the dispatcher."
                )
                .setNegativeButton("Keep ride", null)
                .setPositiveButton("Cancel ride") { _, _ ->
                    model.cancel()
                }
                .show()
        }
    }

    private fun observeTripStatus() {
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

                    binding.arrivalNote.text =
                        "Meet at ${pickup.label}."

                    binding.driverName.text =
                        trip?.driver
                            ?.takeIf { it.isNotBlank() }
                            ?: "Driver information unavailable"

                    val ratingText =
                        if (trip != null && trip.driverRating > 0.0) {
                            String.format(
                                java.util.Locale.US,
                                "%.1f rating",
                                trip.driverRating
                            )
                        } else {
                            "Rating not available"
                        }

                    val tripsText =
                        if (trip != null && trip.driverTrips > 0) {
                            "${trip.driverTrips} trips"
                        } else {
                            "Trip count not available"
                        }

                    binding.driverRating.text =
                        "$ratingText · $tripsText"

                    val vehicle =
                        trip?.vehicle
                            ?.takeIf { it.isNotBlank() }
                            ?: "Vehicle information unavailable"

                    val vehicleNumber =
                        trip?.vehicleNumber
                            ?.takeIf { it.isNotBlank() }

                    binding.vehicleInfo.text =
                        if (vehicleNumber != null) {
                            "$vehicle / $vehicleNumber"
                        } else {
                            vehicle
                        }

                    drawRoute(
                        pickup,
                        destination,
                        state.route?.points
                    )

                    when (trip?.status) {

                        "SEARCHING" -> {
                            navigateTo(FindingDriverFragment())
                            return@collect
                        }

                        "ASSIGNED" -> {
                            binding.title.text =
                                "Your ride is on its way"

                            binding.subtitle.text =
                                "Meet at your confirmed campus pickup."

                            binding.driverStatus.text =
                                "Your driver has been assigned."

                            binding.arrivalBadge.text =
                                trip.estimatedArrival.ifBlank {
                                    "Demo · Driver assigned"
                                }

                            binding.arrivalProgress.visibility =
                                View.VISIBLE

                            binding.cancelRide.visibility =
                                View.VISIBLE
                        }

                        "ARRIVING" -> {
                            binding.title.text =
                                "Your ride is on its way"

                            binding.subtitle.text =
                                "Meet at your confirmed campus pickup."

                            binding.driverStatus.text =
                                "Your driver is on the way to the pickup."

                            binding.arrivalBadge.text =
                                trip.estimatedArrival.ifBlank {
                                    "Demo · 3 min away"
                                }

                            binding.arrivalProgress.visibility =
                                View.VISIBLE

                            binding.cancelRide.visibility =
                                View.VISIBLE
                        }

                        "IN_PROGRESS" -> {
                            navigateTo(TripProgressFragment())
                            return@collect
                        }

                        "COMPLETED" -> {
                            navigateTo(ReceiptFragment())
                            return@collect
                        }

                        "CANCELLED" -> {
                            binding.title.text =
                                "Booking cancelled"

                            binding.subtitle.text =
                                "This booking has been cancelled."

                            binding.driverStatus.text =
                                "Your booking was cancelled."

                            binding.arrivalBadge.text =
                                "Cancelled"

                            binding.arrivalProgress.visibility =
                                View.GONE

                            binding.cancelRide.visibility =
                                View.GONE
                        }

                        "NO_DRIVERS" -> {
                            navigateTo(FindingDriverFragment())
                            return@collect
                        }

                        else -> {
                            binding.title.text =
                                "Your ride is on its way"

                            binding.subtitle.text =
                                "Waiting for the latest driver update."

                            binding.driverStatus.text =
                                "Your booking status will update automatically."

                            binding.arrivalBadge.text =
                                "Demo · Waiting"

                            binding.arrivalProgress.visibility =
                                View.VISIBLE

                            binding.cancelRide.visibility =
                                View.VISIBLE
                        }
                    }
                }
            }
        }
    }

    private fun setupMap(savedInstanceState: Bundle?) {
        mapView = binding.arrivingMapView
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
                .position(LatLng(pickup.lat, pickup.lon))
                .title("Pickup")
        )

        currentMap.addMarker(
            MarkerOptions()
                .position(LatLng(destination.lat, destination.lon))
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