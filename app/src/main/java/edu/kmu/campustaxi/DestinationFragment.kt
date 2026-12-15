package edu.kmu.campustaxi

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import edu.kmu.campustaxi.databinding.FragmentDestinationBinding

class DestinationFragment : Fragment() {

    private val model: BookingModel by activityViewModels()

    private var _binding: FragmentDestinationBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        _binding = FragmentDestinationBinding.inflate(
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

        val draft = model.state.value.draft

        binding.fromLocation.text =
            Catalog.places[draft.pickup].label

        binding.toLocation.text =
            Catalog.places[draft.destination].label

        val destinationButtonId = when (draft.destination) {
            1 -> R.id.placeStation
            2 -> R.id.placeGangchang
            3 -> R.id.placeHospital
            else -> View.NO_ID
        }

        if (destinationButtonId != View.NO_ID) {
            binding.destinationGroup.check(destinationButtonId)
        } else {
            binding.destinationGroup.clearCheck()
        }

        binding.placeStation.isEnabled = draft.pickup != 1
        binding.placeGangchang.isEnabled = draft.pickup != 2
        binding.placeHospital.isEnabled = draft.pickup != 3

        // Update destination preview.
        binding.destinationGroup.setOnCheckedChangeListener { _, checkedId ->

            val selectedIndex = when (checkedId) {
                R.id.placeStation -> 1
                R.id.placeGangchang -> 2
                R.id.placeHospital -> 3
                else -> -1
            }

            if (selectedIndex >= 0) {
                binding.toLocation.text =
                    Catalog.places[selectedIndex].label
            }
        }

        // Search registered destinations.
        binding.destinationSearch.addTextChangedListener(
            object : TextWatcher {

                override fun beforeTextChanged(
                    s: CharSequence?,
                    start: Int,
                    count: Int,
                    after: Int
                ) {}

                override fun onTextChanged(
                    s: CharSequence?,
                    start: Int,
                    before: Int,
                    count: Int
                ) {

                    val query = s.toString().trim()

                    val stationMatches =
                        "Keimyung University Station"
                            .contains(query, ignoreCase = true) &&
                                draft.pickup != 1

                    val gangchangMatches =
                        "Gangchang Station"
                            .contains(query, ignoreCase = true) &&
                                draft.pickup != 2

                    val hospitalMatches =
                        "Dongsan Hospital"
                            .contains(query, ignoreCase = true) &&
                                draft.pickup != 3

                    binding.placeStation.visibility =
                        if (stationMatches) View.VISIBLE else View.GONE

                    binding.placeGangchang.visibility =
                        if (gangchangMatches) View.VISIBLE else View.GONE

                    binding.placeHospital.visibility =
                        if (hospitalMatches) View.VISIBLE else View.GONE

                    // Hide separators when adjacent results are hidden.
                    binding.destinationGroup.getChildAt(1).visibility =
                        if (stationMatches && gangchangMatches) {
                            View.VISIBLE
                        } else {
                            View.GONE
                        }

                    binding.destinationGroup.getChildAt(3).visibility =
                        if (gangchangMatches && hospitalMatches) {
                            View.VISIBLE
                        } else {
                            View.GONE
                        }

                    val hasResults =
                        stationMatches || gangchangMatches || hospitalMatches

                    binding.noSearchResults.visibility =
                        if (hasResults) View.GONE else View.VISIBLE
                }

                override fun afterTextChanged(s: Editable?) {}
            }
        )

        // Confirm destination and continue to Choose Ride.
        binding.confirmDestination.setOnClickListener {

            val selectedIndex = when (
                binding.destinationGroup.checkedRadioButtonId
            ) {
                R.id.placeStation -> 1
                R.id.placeGangchang -> 2
                R.id.placeHospital -> 3
                else -> -1
            }

            if (selectedIndex < 0) {
                Toast.makeText(
                    requireContext(),
                    "Please select a destination.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val current = model.state.value

            if (selectedIndex == current.draft.pickup) {
                Toast.makeText(
                    requireContext(),
                    "Pickup and destination cannot be the same.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            model.change(
                current.draft.copy(
                    destination = selectedIndex
                )
            )

            parentFragmentManager.beginTransaction()
                .replace(
                    R.id.content,
                    ChooseRideFragment()
                )
                .addToBackStack("choose_ride")
                .commit()
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
