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
import edu.kmu.campustaxi.databinding.FragmentFindingDriverBinding
import kotlinx.coroutines.launch
import org.maplibre.android.MapLibre
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.annotations.PolylineOptions
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

class FindingDriverFragment : Fragment() {

    private val model: BookingModel by activityViewModels()

    private var _binding: FragmentFindingDriverBinding? = null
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

        val ctx = requireContext()

        MapLibre.getInstance(ctx)

        _binding = FragmentFindingDriverBinding.inflate(
            inflater,
            container,
            false
        )

        val root = binding.root

        // Map initialization - same approach as BookFragment
        mapView = binding.findingMapView.also {

            it.onCreate(savedInstanceState)

            it.getMapAsync { mapInstance ->

                map = mapInstance

                val style = """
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

                mapInstance.setStyle(
                    Style.Builder().fromJson(style)
                ) {

                    mapStyleLoaded = true

                    mapInstance.cameraPosition =
                        CameraPosition.Builder()
                            .target(LatLng(35.853, 128.479))
                            .zoom(14.5)
                            .build()

                    val state = model.state.value

                    val pickup =
                        Catalog.places[state.draft.pickup]

                    val destination =
                        Catalog.places[state.draft.destination]

                    drawRoute(
                        pickup,
                        destination,
                        state.route?.points
                    )
                }
            }
        }

        return root
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?
    ) {
        super.onViewCreated(view, savedInstanceState)

        setupCancelButton()
        observeBookingStatus()
    }

    private fun navigateTo(fragment: Fragment) {

        if (navigatedToNextScreen) return

        navigatedToNextScreen = true

        parentFragmentManager.beginTransaction()
            .replace(R.id.content, fragment)
            .commit()
    }

    private fun setupCancelButton() {

        binding.cancelRequest.setOnClickListener {

            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Cancel this request?")
                .setMessage(
                    "Your cancellation request will be sent to the dispatcher."
                )
                .setNegativeButton("Keep request", null)
                .setPositiveButton("Cancel request") { _, _ ->
                    model.cancel()
                }
                .show()
        }
    }

    private fun observeBookingStatus() {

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

                    binding.findingPickup.text =
                        "Pickup: ${pickup.label}"

                    binding.findingDestination.text =
                        "Destination: ${destination.label}"

                    drawRoute(
                        pickup,
                        destination,
                        state.route?.points
                    )

                    val trip = state.trip

                    when (trip?.status) {

                        "SEARCHING" -> {

                            binding.title.text =
                                "Finding your ride"

                            binding.subtitle.text =
                                "Searching near Keimyung University."

                            showStatus(
                                title = "Request received",
                                description =
                                    "${pickup.label} → ${destination.label}",
                                showProgress = false,
                                note = "Keep this screen open for updates."
                            )

                            binding.bookingNote.text =
                                "Taking longer? You can cancel and retry."

                            binding.cancelRequest.text =
                                "Cancel request"

                            binding.cancelRequest.visibility =
                                View.VISIBLE
                        }

                        "ASSIGNED", "ARRIVING" -> {

                            navigateTo(DriverArrivingFragment())
                            return@collect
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

                            showStatus(
                                title = "Request cancelled",
                                description =
                                    "This booking has been cancelled.",
                                showProgress = false,
                                note = "You can return to the booking screen to book again."
                            )

                            binding.bookingNote.text =
                                "Your cancellation has been recorded."

                            binding.cancelRequest.visibility =
                                View.GONE
                        }

                        "NO_DRIVERS" -> {

                            binding.title.text =
                                "No drivers available"

                            binding.subtitle.text =
                                "We couldn't find an available driver."

                            showStatus(
                                title = "No drivers available",
                                description =
                                    "We couldn't find an available driver.",
                                showProgress = false,
                                note = "Please try booking again later."
                            )

                            binding.bookingNote.text =
                                "You can try again with a new booking."

                            binding.cancelRequest.visibility =
                                View.GONE
                        }

                        else -> {

                            binding.title.text =
                                "Finding your ride"

                            binding.subtitle.text =
                                "Searching near Keimyung University."

                            showStatus(
                                title = "Waiting for driver...",
                                description =
                                    "Your booking request has been submitted.",
                                showProgress = true,
                                note = state.message.ifBlank {
                                    "Your booking status will update automatically."
                                }
                            )

                            binding.cancelRequest.text =
                                "Cancel request"

                            binding.cancelRequest.visibility =
                                View.VISIBLE
                        }
                    }
                }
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

    private fun showStatus(
        title: String,
        description: String,
        showProgress: Boolean,
        note: String
    ) {

        binding.statusTitle.text = title
        binding.statusDescription.text = description
        binding.bookingNote.text = note

        binding.findingProgress.visibility =
            if (showProgress) View.VISIBLE else View.GONE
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
