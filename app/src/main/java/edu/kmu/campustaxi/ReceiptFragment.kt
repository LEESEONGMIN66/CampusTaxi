package edu.kmu.campustaxi

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import edu.kmu.campustaxi.databinding.FragmentReceiptBinding
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class ReceiptFragment : Fragment() {

    private val model: BookingModel by activityViewModels()

    private var _binding: FragmentReceiptBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        _binding = FragmentReceiptBinding.inflate(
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

        observeReceipt()

        binding.rateRide.setOnClickListener {

            parentFragmentManager.beginTransaction()
                .replace(
                    R.id.content,
                    RateRideFragment()
                )
                .addToBackStack("rate_ride")
                .commit()
        }
    }

    private fun observeReceipt() {

        viewLifecycleOwner.lifecycleScope.launch {

            viewLifecycleOwner.repeatOnLifecycle(
                Lifecycle.State.STARTED
            ) {

                combine(
                    model.state,
                    model.history
                ) { state, history ->
                    state to history
                }.collect { (state, history) ->

                    if (_binding == null) return@collect

                    val draft = state.draft

                    val pickup =
                        Catalog.places[draft.pickup]

                    val destination =
                        Catalog.places[draft.destination]

                    val selectedRide =
                        rides[draft.ride]

                    val route = state.route
                    val trip = state.trip

                    val historyRow = history.firstOrNull {
                        it.id == state.id
                    }

                    val fareAmount =
                        trip?.fareWon
                            ?: route?.let {
                                fare(selectedRide.base, it.metres)
                            }
                            ?: selectedRide.base

                    binding.receiptFare.text =
                        "₩${"%,d".format(fareAmount)}"

                    binding.receiptPickup.text =
                        "From: ${pickup.label}"

                    binding.receiptDestination.text =
                        "To: ${destination.label}"

                    binding.receiptRide.text =
                        "Vehicle: ${selectedRide.label}"

                    binding.receiptPassengers.text =
                        "Passengers: ${draft.passengers}"

                    binding.receiptDistance.text =
                        "Distance: ${route?.metres?.let {
                            "%,d".format(it)
                        } ?: "Unavailable"} m"

                    binding.receiptDuration.text =
                        "Duration: ${route?.seconds?.let {
                            "${it / 60} min"
                        } ?: "Unavailable"}"

                    binding.paymentStatus.text =
                        when {
                            historyRow?.paid == true -> "Paid"
                            trip?.status == "COMPLETED" -> "Payment pending"
                            else -> "Awaiting trip completion"
                        }

                    binding.paymentMethod.text =
                        "Demo payment · No real money charged"

                    binding.rateRide.isEnabled =
                        trip?.status == "COMPLETED"
                }
            }
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
