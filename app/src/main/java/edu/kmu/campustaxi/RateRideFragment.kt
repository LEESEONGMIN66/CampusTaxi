package edu.kmu.campustaxi

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import edu.kmu.campustaxi.databinding.FragmentRateRideBinding

class RateRideFragment : Fragment() {

    private var _binding: FragmentRateRideBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        _binding = FragmentRateRideBinding.inflate(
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

        setupRating()

        binding.submitRating.setOnClickListener {

            val rating = binding.rideRating.rating.toInt()
            val feedback =
                binding.feedbackInput.text?.toString()?.trim().orEmpty()

            if (rating !in 1..5) {
                Toast.makeText(
                    requireContext(),
                    "Please select a rating.",
                    Toast.LENGTH_SHORT
                ).show()

                return@setOnClickListener
            }

            Toast.makeText(
                requireContext(),
                "Thank you for your feedback!",
                Toast.LENGTH_LONG
            ).show()

            openActivityScreen()
        }

        binding.skipRating.setOnClickListener {
            openActivityScreen()
        }
    }

    private fun setupRating() {

        binding.rideRating.setOnRatingBarChangeListener {
                _, rating, _ ->

            binding.ratingLabel.text =
                when (rating.toInt()) {
                    1 -> "Poor"
                    2 -> "Fair"
                    3 -> "Good"
                    4 -> "Very good"
                    5 -> "Excellent!"
                    else -> "Select your rating"
                }
        }
    }

    private fun openActivityScreen() {

        if (!isAdded) return

        parentFragmentManager.beginTransaction()
            .replace(
                R.id.content,
                HistoryFragment()
            )
            .commit()
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
