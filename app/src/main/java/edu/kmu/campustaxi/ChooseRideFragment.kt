package edu.kmu.campustaxi

import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import edu.kmu.campustaxi.databinding.FragmentChooseRideBinding
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.annotations.PolylineOptions
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

class ChooseRideFragment : Fragment() {

    private val model: BookingModel by activityViewModels()

    private var _binding: FragmentChooseRideBinding? = null
    private val binding get() = _binding!!

    private var mapView: MapView? = null
    private var map: MapLibreMap? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        _binding = FragmentChooseRideBinding.inflate(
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
        setupRideSelection()
        setupContinueButton()
        observeState()
    }

    private fun setupRideSelection() {

        binding.miniRide.setOnClickListener {
            selectRide(0)
        }

        binding.plusRide.setOnClickListener {
            selectRide(1)
        }

        binding.xlRide.setOnClickListener {
            selectRide(2)
        }

        binding.miniCard.setOnClickListener {
            selectRide(0)
        }

        binding.plusCard.setOnClickListener {
            selectRide(1)
        }

        binding.xlCard.setOnClickListener {
            selectRide(2)
        }
    }

    private fun selectRide(index: Int) {

        val current = model.state.value

        if (current.busy || current.id != null) return

        if (current.draft.ride != index) {
            model.change(
                current.draft.copy(ride = index)
            )
        }

        updateSelection(index)
        updateFare()
    }

    private fun updateSelection(index: Int) {

        binding.miniRide.isChecked = index == 0
        binding.plusRide.isChecked = index == 1
        binding.xlRide.isChecked = index == 2
    }

    private fun updateFare() {

        val state = model.state.value
        val selectedRide = rides[state.draft.ride]

        val distance = state.route?.metres ?: 1250
        val estimatedFare = fare(selectedRide.base, distance)

        binding.rideFare.text =
            "Estimated fare: ₩${"%,d".format(estimatedFare)}"

        binding.continueRide.isEnabled =
            !state.busy && state.id == null
    }

    private fun setupContinueButton() {

        binding.continueRide.setOnClickListener {

            val current = model.state.value

            if (current.busy || current.id != null) {
                return@setOnClickListener
            }

            binding.continueRide.isEnabled = false
            binding.continueRide.text = "Calculating route..."

            viewLifecycleOwner.lifecycleScope.launch {

                model.preview()

                // 경로 계산이 시작될 때까지 기다림
                model.state.first {
                    it.busy
                }

                // 경로 계산이 끝날 때까지 기다림
                val result = model.state.first {
                    !it.busy
                }

                if (!isAdded || _binding == null) {
                    return@launch
                }

                if (result.route == null) {

                    Toast.makeText(
                        requireContext(),
                        "Unable to calculate this route. Please check your locations.",
                        Toast.LENGTH_LONG
                    ).show()

                    binding.continueRide.text = "Continue"
                    binding.continueRide.isEnabled = true

                    return@launch
                }

                // 경로 계산 성공 → 예약 정보 확인 화면으로 이동
                parentFragmentManager.beginTransaction()
                    .replace(
                        R.id.content,
                        ReviewBookingFragment()
                    )
                    .addToBackStack("review_booking")
                    .commit()
            }
        }
    }

    private fun observeState() {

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

                    binding.routeSubtitle.text =
                        "${pickup.label} → ${destination.label}"

                    updateSelection(state.draft.ride)
                    updateFare()

                    binding.continueRide.isEnabled =
                        !state.busy && state.id == null

                    binding.continueRide.text =
                        if (state.busy) {
                            "Please wait..."
                        } else {
                            "Continue"
                        }

                    drawRoute(state.route?.points)
                }
            }
        }
    }

    // 지도 설정
    private fun setupMap(savedInstanceState: Bundle?) {

        mapView = binding.rideMapView

        mapView?.onCreate(savedInstanceState)

        mapView?.getMapAsync { mapLibreMap ->

            map = mapLibreMap

            val styleJson = """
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
                Style.Builder().fromJson(styleJson)
            ) {

                drawRoute(model.state.value.route?.points)
            }
        }
    }

    // 출발지, 목적지 및 경로 표시
    private fun drawRoute(points: List<Place>?) {

        val currentMap = map ?: return

        if (currentMap.style == null) return

        currentMap.clear()

        val state = model.state.value

        val pickup =
            Catalog.places[state.draft.pickup]

        val destination =
            Catalog.places[state.draft.destination]

        val pickupPosition = LatLng(
            pickup.lat,
            pickup.lon
        )

        val destinationPosition = LatLng(
            destination.lat,
            destination.lon
        )

        // 출발지 마커
        currentMap.addMarker(
            MarkerOptions()
                .position(pickupPosition)
                .title("Pickup: ${pickup.label}")
        )

        // 목적지 마커
        currentMap.addMarker(
            MarkerOptions()
                .position(destinationPosition)
                .title("Destination: ${destination.label}")
        )

        // 경로 표시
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

        // 출발지와 목적지 중간으로 카메라 이동
        val centerLatitude =
            (pickup.lat + destination.lat) / 2.0

        val centerLongitude =
            (pickup.lon + destination.lon) / 2.0

        val latitudeDifference =
            kotlin.math.abs(pickup.lat - destination.lat)

        val longitudeDifference =
            kotlin.math.abs(pickup.lon - destination.lon)

        val zoom = if (
            latitudeDifference > 0.01 ||
            longitudeDifference > 0.01
        ) {
            11.5
        } else {
            14.5
        }

        currentMap.cameraPosition =
            CameraPosition.Builder()
                .target(
                    LatLng(
                        centerLatitude,
                        centerLongitude
                    )
                )
                .zoom(zoom)
                .build()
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
        _binding = null
        super.onDestroyView()
    }
}
