package edu.kmu.campustaxi

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.tabs.TabLayout
import com.google.gson.Gson
import edu.kmu.campustaxi.databinding.FragmentHistoryBinding
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

// 완료 / 취소 내역과 Firebase 예약 내역을 구분
sealed class HistoryListItem {
    data class Past(val row: HistoryRow) : HistoryListItem()
    data class Upcoming(val booking: BookingRequestRecord) : HistoryListItem()
}

class HistoryFragment : Fragment() {

    private val model: BookingModel by activityViewModels()
    private val gson = Gson()

    private var _binding: FragmentHistoryBinding? = null
    private val binding get() = _binding!!

    private var all = emptyList<HistoryRow>()
    private var upcoming = emptyList<BookingRequestRecord>()

    private lateinit var adapter: HistoryAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        _binding = FragmentHistoryBinding.inflate(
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

        setupList()
        setupTabs()
        observeHistory()
    }

    // 목록 설정
    private fun setupList() {

        adapter = HistoryAdapter { item ->
            when (item) {
                is HistoryListItem.Past -> receipt(item.row)
                is HistoryListItem.Upcoming -> bookingDetails(item.booking)
            }
        }

        binding.historyList.layoutManager =
            LinearLayoutManager(requireContext())

        binding.historyList.adapter = adapter
    }

    // 탭 설정
    private fun setupTabs() {

        if (binding.tabs.tabCount < 3) {
            binding.tabs.addTab(binding.tabs.newTab())
        }

        binding.tabs.getTabAt(0)?.text = "UPCOMING"
        binding.tabs.getTabAt(1)?.text = "COMPLETED"
        binding.tabs.getTabAt(2)?.text = "CANCELLED"

        binding.tabs.addOnTabSelectedListener(
            object : TabLayout.OnTabSelectedListener {

                override fun onTabSelected(tab: TabLayout.Tab?) {
                    updateList()
                }

                override fun onTabUnselected(tab: TabLayout.Tab?) {}

                override fun onTabReselected(tab: TabLayout.Tab?) {}
            }
        )
    }

    // 예약 및 탑승 내역 관찰
    private fun observeHistory() {

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(
                Lifecycle.State.STARTED
            ) {

                launch {
                    model.history.collect { records ->
                        all = records
                        updateList()
                    }
                }

                launch {
                    model.scheduledBookings.collect { records ->
                        upcoming = records
                        updateList()
                    }
                }
            }
        }
    }

    // 선택한 탭에 맞는 목록 표시
    private fun updateList() {

        if (_binding == null) return

        val selectedTab = binding.tabs.selectedTabPosition

        val visible: List<HistoryListItem> = when (selectedTab) {

            // 예약 목록
            0 -> upcoming.map {
                HistoryListItem.Upcoming(it)
            }

            // 완료된 탑승 내역
            1 -> all.filter { row ->
                val trip = gson.fromJson(
                    row.tripJson,
                    Trip::class.java
                )
                trip.status == "COMPLETED"
            }.map {
                HistoryListItem.Past(it)
            }

            // 취소된 탑승 내역
            2 -> all.filter { row ->
                val trip = gson.fromJson(
                    row.tripJson,
                    Trip::class.java
                )
                trip.status == "CANCELLED"
            }.map {
                HistoryListItem.Past(it)
            }

            else -> emptyList()
        }

        adapter.rows = visible
        adapter.notifyDataSetChanged()

        binding.info.text = when (selectedTab) {

            0 -> if (visible.isEmpty()) {
                "No upcoming bookings yet."
            } else {
                "${visible.size} upcoming booking(s)."
            }

            1 -> if (visible.isEmpty()) {
                "No completed trips yet."
            } else {
                "${visible.size} completed ride(s)."
            }

            2 -> if (visible.isEmpty()) {
                "No cancelled trips yet."
            } else {
                "${visible.size} cancelled ride(s)."
            }

            else -> ""
        }
    }

    // Firebase 예약 상세 정보
    private fun bookingDetails(booking: BookingRequestRecord) {

        val request = booking.request

        val details =
            "Booking ID: ${booking.id}\n\n" +
                    "From: ${request.pickup}\n" +
                    "To: ${request.destination}\n" +
                    "Ride: ${request.rideId}\n" +
                    "Passengers: ${request.passengers}\n" +
                    "Date: ${request.scheduledDate}\n" +
                    "Time: ${request.scheduledTime}\n" +
                    "Payment: ${request.paymentMethod}\n\n" +
                    "Status: Scheduled"

        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Upcoming booking")
            .setMessage(details)
            .setPositiveButton("Close", null)
            .show()
    }

    // 기존 탑승 상세 정보 및 영수증
    private fun receipt(row: HistoryRow) {

        val request = gson.fromJson(
            row.requestJson,
            Request::class.java
        )

        val trip = gson.fromJson(
            row.tripJson,
            Trip::class.java
        )

        val paymentDetails = if (trip.status == "COMPLETED") {
            "Accepted fare: ₩${"%,d".format(trip.fareWon)}\n" +
                    "Demo payment: ${if (row.paid) "Paid" else "Pending"}\n\n" +
                    "No real money is charged."
        } else {
            "No payment or receipt for this outcome."
        }

        val details =
            "Trip: ${row.id}\n\n" +
                    "From: ${request.pickup}\n" +
                    "To: ${request.destination}\n" +
                    "Ride: ${request.rideId}\n" +
                    "Passengers: ${request.passengers}\n" +
                    "Status: ${trip.status}\n" +
                    "Saved: ${
                        DateFormat.getDateTimeInstance().format(
                            Date(row.savedAt)
                        )
                    }\n\n" +
                    paymentDetails

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle("Ride details")
            .setMessage(details)
            .setNegativeButton("Close", null)

        if (trip.status == "COMPLETED" && !row.paid) {

            dialog.setPositiveButton("Simulate paid") { _, _ ->

                model.pay(row, false)

                Toast.makeText(
                    requireContext(),
                    "Demo payment marked as Paid.",
                    Toast.LENGTH_SHORT
                ).show()
            }

            dialog.setNeutralButton("Simulate failure") { _, _ ->

                model.pay(row, true)

                Toast.makeText(
                    requireContext(),
                    "Demo payment failed. Reopen this record to retry.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        dialog.show()
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}

// 예약 및 탑승 내역 RecyclerView 어댑터
class HistoryAdapter(
    private val open: (HistoryListItem) -> Unit
) : RecyclerView.Adapter<HistoryAdapter.Holder>() {

    var rows = emptyList<HistoryListItem>()

    class Holder(
        val text: TextView
    ) : RecyclerView.ViewHolder(text)

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): Holder {

        val text = LayoutInflater.from(parent.context)
            .inflate(
                R.layout.item_history,
                parent,
                false
            ) as TextView

        return Holder(text)
    }

    override fun getItemCount(): Int = rows.size

    override fun onBindViewHolder(
        holder: Holder,
        position: Int
    ) {

        val item = rows[position]

        when (item) {

            // Firebase 예약 목록
            is HistoryListItem.Upcoming -> {

                val booking = item.booking
                val request = booking.request

                holder.text.text =
                    "Upcoming · Scheduled\n" +
                            "${request.pickup} → ${request.destination}\n" +
                            "${request.scheduledDate} ${request.scheduledTime}\n" +
                            "Booking ID: ${booking.id.take(12)}..."
            }

            // 기존 완료 / 취소 내역
            is HistoryListItem.Past -> {

                val row = item.row

                val trip = Gson().fromJson(
                    row.tripJson,
                    Trip::class.java
                )

                val statusText = when (trip.status) {
                    "COMPLETED" -> "Completed"
                    "CANCELLED" -> "Cancelled"
                    "NO_DRIVERS" -> "No drivers"
                    else -> trip.status
                }

                val paymentText =
                    if (row.paid) "Demo paid" else "View details"

                holder.text.text =
                    "$statusText · $paymentText\n" +
                            "${row.id.take(12)}..."
            }
        }

        holder.text.setOnClickListener {
            open(item)
        }
    }
}
