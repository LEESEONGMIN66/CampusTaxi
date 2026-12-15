package edu.kmu.campustaxi

import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Spinner
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import edu.kmu.campustaxi.databinding.FragmentBookBinding
import edu.kmu.campustaxi.databinding.SheetRideBinding
import kotlinx.coroutines.launch
import org.maplibre.android.MapLibre
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.annotations.PolylineOptions
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.MapLibreMap

class BookFragment : Fragment() {

    private val model: BookingModel by activityViewModels()

    private var mapView: MapView? = null
    private var map: MapLibreMap? = null

    private var render: ((BookingState) -> Unit)? = null
    private var resizeStatus: ((Boolean) -> Unit)? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        val ctx = requireContext()

        MapLibre.getInstance(ctx)

        val b = FragmentBookBinding.inflate(
            inflater,
            container,
            false
        )

        val root = b.root

        // Map initialization
        mapView = b.mapView.also {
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
                    org.maplibre.android.maps.Style.Builder()
                        .fromJson(style)
                ) {

                    mapInstance.cameraPosition =
                        CameraPosition.Builder()
                            .target(LatLng(35.853, 128.479))
                            .zoom(14.5)
                            .build()

                    draw(model.state.value)
                }
            }
        }

        val draft = model.state.value.draft

        // Pickup and destination spinner adapters
        fun setupSpinner(
            spinner: Spinner,
            selected: Int,
            change: (Int) -> Unit
        ): Spinner {

            spinner.adapter = ArrayAdapter(
                ctx,
                android.R.layout.simple_spinner_dropdown_item,
                Catalog.places.map { it.label }
            )

            spinner.setSelection(selected)

            spinner.onItemSelectedListener =
                object : AdapterView.OnItemSelectedListener {

                    override fun onItemSelected(
                        parent: AdapterView<*>?,
                        view: View?,
                        position: Int,
                        id: Long
                    ) {
                        change(position)
                    }

                    override fun onNothingSelected(
                        parent: AdapterView<*>?
                    ) {
                    }
                }

            return spinner
        }

        val pickup = setupSpinner(
            b.pickup,
            draft.pickup
        ) { position ->

            if (position != model.state.value.draft.pickup) {

                model.change(
                    model.state.value.draft.copy(
                        pickup = position
                    )
                )
            }
        }

        // Hidden spinner retained for existing data binding.
        val destination = setupSpinner(
            b.destination,
            draft.destination
        ) { position ->

            if (position != model.state.value.draft.destination) {

                model.change(
                    model.state.value.draft.copy(
                        destination = position
                    )
                )
            }
        }

        val count = b.count
        val minus = b.minus
        val plus = b.plus

        minus.setOnClickListener {

            val current = model.state.value.draft

            model.change(
                current.copy(
                    passengers = (current.passengers - 1)
                        .coerceAtLeast(1)
                )
            )
        }

        plus.setOnClickListener {

            val current = model.state.value.draft

            model.change(
                current.copy(
                    passengers = (current.passengers + 1)
                        .coerceAtMost(4)
                )
            )
        }

        // Find a ride: open Destination screen.
        b.ride.setOnClickListener {

            parentFragmentManager.beginTransaction()
                .replace(
                    R.id.content,
                    DestinationFragment()
                )
                .addToBackStack("destination")
                .commit()
        }

        // Book a ride: open Schedule screen.
        b.scheduleRide.setOnClickListener {

            parentFragmentManager.beginTransaction()
                .replace(
                    R.id.content,
                    ScheduleRideFragment()
                )
                .addToBackStack("schedule_ride")
                .commit()
        }

        // Existing route preview functionality.
        val preview = b.preview

        preview.setOnClickListener {
            model.preview()
        }

        val quoteLabel = b.quote
        val status = b.status

        status.setTextIsSelectable(true)

        val progress = b.progress

        // Existing booking functionality.
        val book = b.book

        book.setOnClickListener {
            model.book()
        }

        // Existing cancellation functionality.
        val cancel = b.cancel

        cancel.setOnClickListener {

            MaterialAlertDialogBuilder(ctx)
                .setTitle("Cancel this ride?")
                .setMessage(
                    "The dispatcher must accept your request. " +
                            "No real ride has been booked."
                )
                .setNegativeButton("Keep ride", null)
                .setPositiveButton("Request cancellation") { _, _ ->
                    model.cancel()
                }
                .show()
        }

        // Existing new booking functionality.
        val again = b.again

        again.setOnClickListener {
            model.newBooking()
        }

        // Update screen from BookingModel.

        render = { state ->

            count.text =
                "Passengers: ${state.draft.passengers} / 4"

            // Keep the original first-screen button.
            b.ride.text = "Find a ride"

            pickup.isEnabled =
                state.id == null && !state.busy

            destination.isEnabled =
                pickup.isEnabled

            listOf(
                minus,
                plus,
                b.ride,
                preview
            ).forEach {
                it.isEnabled = pickup.isEnabled
            }

            // Keep the original pickup display.
            b.pickupLabel.text =
                Catalog.places[state.draft.pickup].label

            // Show progress only while a booking request is processing.
            progress.visibility =
                if (state.busy && state.id != null) {
                    View.VISIBLE
                } else {
                    View.GONE
                }

            // Route preview and estimated fare.
            quoteLabel.text = state.route?.let { route ->

                "${route.source}\n" +
                        "${route.metres} metres · " +
                        "${route.seconds / 60} min\n" +
                        "Estimate: " +
                        "${fare(rides[state.draft.ride].base, route.metres)} KRW"

            } ?: "No current quote"

            // Booking status and request ID.
            status.text = buildString {

                appendLine(
                    when {
                        state.busy && state.id != null ->
                            "BOOKING PENDING"

                        state.id != null && state.trip == null ->
                            "Waiting for booking confirmation."

                        state.id != null ->
                            "Booking status: ${state.trip?.status}"

                        state.route != null ->
                            "Route ready. You can book your ride."

                        else ->
                            state.message
                    }
                )

                appendLine()
                appendLine("Message: ${state.message}")
                appendLine("Request ID: ${state.id ?: "not submitted"}")
                appendLine("Trip status: ${state.trip?.status ?: "not received"}")
                appendLine("Driver: ${state.trip?.driver ?: "not assigned"}")
                appendLine("Dispatcher note: ${state.trip?.note ?: ""}")
                appendLine()
                append("Dispatch and payment are simulated.")
            }

            // Book or retry with the existing request ID.
            book.text =
                if (state.id == null) {
                    "Book ride"
                } else {
                    "Retry / reconcile"
                }

            val terminal =
                state.trip?.status in terminalStatuses

            book.isEnabled =
                !state.busy &&
                        (state.route != null || state.id != null) &&
                        !terminal

            // Cancellation button.
            cancel.visibility =
                if (
                    state.id != null &&
                    canCancel(state.trip?.status ?: "SEARCHING")
                ) {
                    View.VISIBLE
                } else {
                    View.GONE
                }

            cancel.isEnabled = !state.busy

            // New booking after a terminal result.
            again.visibility =
                if (terminal) {
                    View.VISIBLE
                } else {
                    View.GONE
                }

            draw(state)
        }


        resizeStatus = { large ->

            status.textSize =
                if (large) 22f else 16f
        }

        return root
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?
    ) {

        viewLifecycleOwner.lifecycleScope.launch {

            viewLifecycleOwner.repeatOnLifecycle(
                Lifecycle.State.STARTED
            ) {

                launch {
                    model.state.collect { state ->
                        render?.invoke(state)
                    }
                }

                launch {
                    model.largeText.collect { large ->
                        resizeStatus?.invoke(large)
                    }
                }
            }
        }
    }

    // Draw pickup, destination and route on map.
    private fun draw(state: BookingState) {

        val currentMap = map ?: return

        if (currentMap.style == null) return

        currentMap.clear()

        for ((label, index) in listOf(
            "Pickup" to state.draft.pickup,
            "Destination" to state.draft.destination
        )) {

            val place = Catalog.places[index]

            currentMap.addMarker(
                MarkerOptions()
                    .position(
                        LatLng(place.lat, place.lon)
                    )
                    .title(label)
            )
        }

        state.route?.let { route ->

            currentMap.addPolyline(
                PolylineOptions()
                    .addAll(
                        route.points.map {
                            LatLng(it.lat, it.lon)
                        }
                    )
                    .color(Color.rgb(0, 140, 149))
                    .width(5f)
            )
        }
    }

    // Existing ride selection dialog retained for the later ride screen.
    private fun chooseRide() {

        val ctx = requireContext()

        val sheet = BottomSheetDialog(ctx)

        val b = SheetRideBinding.inflate(layoutInflater)

        var selected = model.state.value.draft.ride

        b.standard.text =
            "${rides[0].label} · base ${rides[0].base} KRW"

        b.large.text =
            "${rides[1].label} · base ${rides[1].base} KRW"

        b.rideGroup.check(
            if (selected == 0) {
                R.id.standard
            } else {
                R.id.large
            }
        )

        b.rideGroup.setOnCheckedChangeListener { _, id ->

            selected =
                if (id == R.id.standard) 0 else 1
        }

        b.confirmRide.setOnClickListener {

            model.change(
                model.state.value.draft.copy(
                    ride = selected
                )
            )

            sheet.dismiss()
        }

        b.keepRide.setOnClickListener {
            sheet.dismiss()
        }

        sheet.setContentView(b.root)
        sheet.show()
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

        render = null
        resizeStatus = null

        map = null

        mapView?.onDestroy()
        mapView = null

        super.onDestroyView()
    }
}
