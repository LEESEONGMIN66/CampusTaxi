package edu.kmu.campustaxi

import android.app.DatePickerDialog
import android.app.TimePickerDialog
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Calendar
import java.util.Locale

class ReviewBookingFragment : Fragment() {

    private val model: BookingModel by activityViewModels()

    private var _binding:
            edu.kmu.campustaxi.databinding.FragmentReviewBookingBinding? = null

    private val binding get() = _binding!!

    private var submitting = false
    private var navigationStarted = false

    // 예약 택시인지 확인
    private val isScheduledRide: Boolean
        get() = arguments?.getBoolean("isScheduledRide", false) ?: false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        _binding =
            edu.kmu.campustaxi.databinding.FragmentReviewBookingBinding.inflate(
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

        if (
            model.state.value.route == null &&
            !model.state.value.busy &&
            model.state.value.id == null
        ) {
            model.preview()
        }

        // 날짜 선택
        binding.selectDate.setOnClickListener {
            showDatePicker()
        }

        // 시간 선택
        binding.selectTime.setOnClickListener {
            showTimePicker()
        }

        // 예약 확정
        binding.confirmBooking.setOnClickListener {

            val state = model.state.value

            if (submitting || state.busy) {
                return@setOnClickListener
            }

            if (state.route == null) {
                Toast.makeText(
                    requireContext(),
                    "Please wait for the route calculation.",
                    Toast.LENGTH_SHORT
                ).show()

                return@setOnClickListener
            }

            // 이미 예약이 생성된 경우
            if (state.id != null) {
                navigateAfterBooking()
                return@setOnClickListener
            }

            submitting = true
            binding.confirmBooking.isEnabled = false
            binding.confirmBooking.text = "Submitting booking..."

            viewLifecycleOwner.lifecycleScope.launch {

                try {
                    model.book()

                    val result = withTimeoutOrNull(10000L) {
                        model.state.first {
                            it.id != null
                        }
                    }

                    if (!isAdded || _binding == null) {
                        return@launch
                    }

                    if (result?.id != null) {

                        // 성공 후 택시 종류에 따라 이동
                        navigateAfterBooking()

                    } else {

                        submitting = false

                        binding.confirmBooking.isEnabled = true
                        binding.confirmBooking.text = "Confirm booking"

                        Toast.makeText(
                            requireContext(),
                            "Booking could not be created. Please try again.",
                            Toast.LENGTH_LONG
                        ).show()
                    }

                } catch (e: Exception) {

                    if (!isAdded || _binding == null) {
                        return@launch
                    }

                    submitting = false

                    binding.confirmBooking.isEnabled = true
                    binding.confirmBooking.text = "Confirm booking"

                    Toast.makeText(
                        requireContext(),
                        "Booking error: ${e.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

        // 예약 정보 표시
        viewLifecycleOwner.lifecycleScope.launch {

            viewLifecycleOwner.repeatOnLifecycle(
                Lifecycle.State.STARTED
            ) {

                model.state.collect { state ->

                    if (_binding == null) return@collect

                    val draft = state.draft

                    val pickup = Catalog.places[draft.pickup]
                    val destination = Catalog.places[draft.destination]

                    val selectedRide = rides[draft.ride]

                    binding.reviewPickup.text = pickup.label
                    binding.reviewDestination.text = destination.label

                    binding.reviewRide.text =
                        "${selectedRide.label} · ${selectedRide.seats} seats"

                    binding.reviewPassengers.text =
                        "Passengers: ${draft.passengers}"

                    binding.selectDate.text =
                        "📅  ${state.scheduledDate.replace("-", ".")}"

                    binding.selectTime.text =
                        "🕒  ${state.scheduledTime}"

                    val route = state.route

                    binding.reviewDistance.text =
                        route?.let {
                            "Distance: ${it.metres} m"
                        } ?: "Distance: Calculating..."

                    binding.reviewDuration.text =
                        route?.let {
                            "Estimated time: ${it.seconds / 60} min"
                        } ?: "Estimated time: Calculating..."

                    binding.reviewFare.text =
                        route?.let {
                            "₩${"%,d".format(
                                Locale.getDefault(),
                                fare(selectedRide.base, it.metres)
                            )}"
                        } ?: "Calculating..."

                    binding.confirmBooking.isEnabled =
                        !state.busy &&
                                route != null &&
                                !submitting &&
                                state.id == null

                    binding.selectDate.isEnabled =
                        state.id == null && !state.busy

                    binding.selectTime.isEnabled =
                        state.id == null && !state.busy

                    binding.confirmBooking.text =
                        when {
                            submitting -> "Submitting booking..."
                            state.busy -> "Please wait..."
                            state.id != null -> "Booking submitted"
                            route == null -> "Calculating route..."
                            else -> "Confirm booking"
                        }
                }
            }
        }
    }

    // 예약 종류에 따라 다음 화면 이동
    private fun navigateAfterBooking() {

        if (!isAdded || navigationStarted) return

        navigationStarted = true

        val nextFragment = if (isScheduledRide) {
            BookingConfirmedFragment()
        } else {
            FindingDriverFragment()
        }

        parentFragmentManager.beginTransaction()
            .replace(
                R.id.content,
                nextFragment
            )
            .addToBackStack(
                if (isScheduledRide) {
                    "booking_confirmed"
                } else {
                    "finding_driver"
                }
            )
            .commit()
    }

    // 날짜 선택 창
    private fun showDatePicker() {

        val currentDate = model.state.value.scheduledDate
        val parts = currentDate.split("-")

        val year = parts.getOrNull(0)?.toIntOrNull()
            ?: Calendar.getInstance().get(Calendar.YEAR)

        val month = parts.getOrNull(1)?.toIntOrNull()?.minus(1)
            ?: Calendar.getInstance().get(Calendar.MONTH)

        val day = parts.getOrNull(2)?.toIntOrNull()
            ?: Calendar.getInstance().get(Calendar.DAY_OF_MONTH)

        val today = Calendar.getInstance()

        val dialog = DatePickerDialog(
            requireContext(),
            { _, selectedYear, selectedMonth, selectedDay ->

                val selectedDate = String.format(
                    Locale.US,
                    "%04d-%02d-%02d",
                    selectedYear,
                    selectedMonth + 1,
                    selectedDay
                )

                model.setScheduledDate(selectedDate)

                checkSelectedTime()
            },
            year,
            month,
            day
        )

        dialog.datePicker.minDate = today.timeInMillis

        dialog.show()
    }

    // 시간 선택 창
    private fun showTimePicker() {

        val currentTime = model.state.value.scheduledTime
        val parts = currentTime.split(":")

        val hour = parts.getOrNull(0)?.toIntOrNull() ?: 9
        val minute = parts.getOrNull(1)?.toIntOrNull() ?: 0

        val dialog = TimePickerDialog(
            requireContext(),
            { _, selectedHour, selectedMinute ->

                val selectedTime = String.format(
                    Locale.US,
                    "%02d:%02d",
                    selectedHour,
                    selectedMinute
                )

                val today = Calendar.getInstance()

                val todayDate = String.format(
                    Locale.US,
                    "%04d-%02d-%02d",
                    today.get(Calendar.YEAR),
                    today.get(Calendar.MONTH) + 1,
                    today.get(Calendar.DAY_OF_MONTH)
                )

                val currentMinutes =
                    today.get(Calendar.HOUR_OF_DAY) * 60 +
                            today.get(Calendar.MINUTE)

                val selectedMinutes =
                    selectedHour * 60 + selectedMinute

                if (
                    model.state.value.scheduledDate == todayDate &&
                    selectedMinutes <= currentMinutes
                ) {
                    Toast.makeText(
                        requireContext(),
                        "Please select a future time.",
                        Toast.LENGTH_LONG
                    ).show()

                    return@TimePickerDialog
                }

                model.setScheduledTime(selectedTime)
            },
            hour,
            minute,
            true
        )

        dialog.show()
    }

    // 날짜 변경 후 기존 시간이 과거인지 확인
    private fun checkSelectedTime() {

        val today = Calendar.getInstance()

        val todayDate = String.format(
            Locale.US,
            "%04d-%02d-%02d",
            today.get(Calendar.YEAR),
            today.get(Calendar.MONTH) + 1,
            today.get(Calendar.DAY_OF_MONTH)
        )

        if (model.state.value.scheduledDate != todayDate) {
            return
        }

        val parts = model.state.value.scheduledTime.split(":")

        val hour = parts.getOrNull(0)?.toIntOrNull() ?: 0
        val minute = parts.getOrNull(1)?.toIntOrNull() ?: 0

        val selectedMinutes = hour * 60 + minute

        val currentMinutes =
            today.get(Calendar.HOUR_OF_DAY) * 60 +
                    today.get(Calendar.MINUTE)

        if (selectedMinutes <= currentMinutes) {

            val nextHour =
                (today.get(Calendar.HOUR_OF_DAY) + 1) % 24

            val nextTime = String.format(
                Locale.US,
                "%02d:%02d",
                nextHour,
                0
            )

            model.setScheduledTime(nextTime)

            Toast.makeText(
                requireContext(),
                "The previous time has passed. Please check your pickup time.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
