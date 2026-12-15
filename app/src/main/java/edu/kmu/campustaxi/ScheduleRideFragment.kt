package edu.kmu.campustaxi

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import edu.kmu.campustaxi.databinding.FragmentScheduleRideBinding
import java.util.Calendar
import java.util.Locale

class ScheduleRideFragment : Fragment() {

    private val model: BookingModel by activityViewModels()

    private var _binding: FragmentScheduleRideBinding? = null
    private val binding get() = _binding!!

    private var passengerCount = 1

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        _binding = FragmentScheduleRideBinding.inflate(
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

        val state = model.state.value
        val draft = state.draft

        passengerCount = draft.passengers

        // 출발지 및 도착지 목록
        val placeNames = Catalog.places.map { it.label }

        val placeAdapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_item,
            placeNames
        )

        placeAdapter.setDropDownViewResource(
            android.R.layout.simple_spinner_dropdown_item
        )

        binding.schedulePickup.adapter = placeAdapter
        binding.scheduleDestination.adapter = placeAdapter

        binding.schedulePickup.setSelection(draft.pickup)
        binding.scheduleDestination.setSelection(draft.destination)

        // 차량 종류 목록
        val rideNames = rides.map { it.label }

        val rideAdapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_item,
            rideNames
        )

        rideAdapter.setDropDownViewResource(
            android.R.layout.simple_spinner_dropdown_item
        )

        binding.scheduleRideType.adapter = rideAdapter
        binding.scheduleRideType.setSelection(draft.ride)

        // 인원 표시
        updatePassengerText()

        // 인원 감소
        binding.scheduleMinus.setOnClickListener {
            passengerCount = (passengerCount - 1).coerceAtLeast(1)
            updatePassengerText()
        }

        // 인원 증가
        binding.schedulePlus.setOnClickListener {
            passengerCount = (passengerCount + 1).coerceAtMost(4)
            updatePassengerText()
        }

        // 날짜 표시 및 선택
        updateDateText()

        binding.scheduleDate.setOnClickListener {
            showDatePicker()
        }

        // 시간 표시 및 선택
        updateTimeText()

        binding.scheduleTime.setOnClickListener {
            showTimePicker()
        }

        // 다음 단계
        binding.continueSchedule.setOnClickListener {

            val pickup =
                binding.schedulePickup.selectedItemPosition

            val destination =
                binding.scheduleDestination.selectedItemPosition

            val ride =
                binding.scheduleRideType.selectedItemPosition

            if (pickup == destination) {

                Toast.makeText(
                    requireContext(),
                    "Please select different pickup and destination locations.",
                    Toast.LENGTH_LONG
                ).show()

                return@setOnClickListener
            }

            if (model.state.value.id != null) {

                Toast.makeText(
                    requireContext(),
                    "Please start a new booking first.",
                    Toast.LENGTH_LONG
                ).show()

                return@setOnClickListener
            }

            // 선택한 예약 정보를 BookingModel에 저장
            model.change(
                model.state.value.draft.copy(
                    pickup = pickup,
                    destination = destination,
                    ride = ride,
                    passengers = passengerCount
                )
            )

            // 예약 날짜와 시간 저장
            model.setScheduledDate(selectedDate)
            model.setScheduledTime(selectedTime)

            // 경로 미리보기
            model.preview()

            // 예약 확인 화면으로 이동
            // 예약 택시라는 정보를 전달
            val reviewFragment = ReviewBookingFragment().apply {
                arguments = Bundle().apply {
                    putBoolean("isScheduledRide", true)
                }
            }

            parentFragmentManager.beginTransaction()
                .replace(
                    R.id.content,
                    reviewFragment
                )
                .addToBackStack("review_booking")
                .commit()
        }
    }

    // 선택 날짜
    private var selectedDate: String
        get() = model.state.value.scheduledDate
        set(value) {
            model.setScheduledDate(value)
        }

    // 선택 시간
    private var selectedTime: String
        get() = model.state.value.scheduledTime
        set(value) {
            model.setScheduledTime(value)
        }

    // 인원 표시
    private fun updatePassengerText() {
        binding.schedulePassengerCount.text =
            passengerCount.toString()
    }

    // 날짜 표시
    private fun updateDateText() {
        binding.scheduleDate.text =
            "📅  ${selectedDate.replace("-", ".")}"
    }

    // 시간 표시
    private fun updateTimeText() {
        binding.scheduleTime.text =
            "🕒  $selectedTime"
    }

    // 날짜 선택 창
    private fun showDatePicker() {

        val parts = selectedDate.split("-")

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

                val date = String.format(
                    Locale.US,
                    "%04d-%02d-%02d",
                    selectedYear,
                    selectedMonth + 1,
                    selectedDay
                )

                selectedDate = date
                updateDateText()
            },
            year,
            month,
            day
        )

        // 오늘 이전 날짜 선택 방지
        dialog.datePicker.minDate = today.timeInMillis

        dialog.show()
    }

    // 시간 선택 창
    private fun showTimePicker() {

        val parts = selectedTime.split(":")

        val hour = parts.getOrNull(0)?.toIntOrNull() ?: 9
        val minute = parts.getOrNull(1)?.toIntOrNull() ?: 0

        val dialog = TimePickerDialog(
            requireContext(),
            { _, selectedHour, selectedMinute ->

                val now = Calendar.getInstance()

                val todayDate = String.format(
                    Locale.US,
                    "%04d-%02d-%02d",
                    now.get(Calendar.YEAR),
                    now.get(Calendar.MONTH) + 1,
                    now.get(Calendar.DAY_OF_MONTH)
                )

                val currentMinutes =
                    now.get(Calendar.HOUR_OF_DAY) * 60 +
                            now.get(Calendar.MINUTE)

                val selectedMinutes =
                    selectedHour * 60 + selectedMinute

                // 오늘 예약이면 현재 시간보다 이후만 허용
                if (
                    selectedDate == todayDate &&
                    selectedMinutes <= currentMinutes
                ) {

                    Toast.makeText(
                        requireContext(),
                        "Please select a future time.",
                        Toast.LENGTH_LONG
                    ).show()

                    return@TimePickerDialog
                }

                val time = String.format(
                    Locale.US,
                    "%02d:%02d",
                    selectedHour,
                    selectedMinute
                )

                selectedTime = time
                updateTimeText()
            },
            hour,
            minute,
            true
        )

        dialog.show()
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
