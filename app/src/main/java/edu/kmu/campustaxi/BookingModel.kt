package edu.kmu.campustaxi

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.google.gson.Gson
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private fun todayDateString(): String {
    return SimpleDateFormat(
        "yyyy-MM-dd",
        Locale.getDefault()
    ).format(Date())
}

data class BookingState(
    val draft: Draft = Draft(),
    val route: Preview? = null,
    val busy: Boolean = false,
    val message: String = "Choose the two places, then preview.",
    val id: String? = null,
    val request: Request? = null,
    val trip: Trip? = null,
    val scheduledDate: String = todayDateString(),
    val scheduledTime: String = "09:00"
)

class BookingModel(
    app: Application,
    private val saved: SavedStateHandle
) : AndroidViewModel(app) {

    private val services = app as TaxiApp
    val uid = requireNotNull(services.auth.currentUser).uid
    private val dao = services.db.dao()
    private val gson = Gson()
    private val routes = Routes()

    private val _state = MutableStateFlow(
        BookingState(
            busy = true,
            draft = saved.get<String>("draft")?.let {
                gson.fromJson(it, Draft::class.java)
            } ?: Draft(),
            scheduledDate = saved.get<String>("scheduledDate")
                ?: todayDateString(),
            scheduledTime = saved.get<String>("scheduledTime")
                ?: "09:00"
        )
    )

    val state = _state.asStateFlow()

    val history = dao.history(uid).stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    // Firebase 예약 내역
    val scheduledBookings = services.cloud.observeRequests(uid).stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val largeText = app.largeText().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        false
    )

    private var routeJob: Job? = null
    private var tripJob: Job? = null
    private var revision = 0

    init {
        viewModelScope.launch {
            try {
                val pending = dao.pending(uid)

                if (pending != null) {
                    val restoredRequest = gson.fromJson(
                        pending.requestJson,
                        Request::class.java
                    )

                    val restoredDate = restoredRequest.scheduledDate
                        .orEmpty()
                        .ifBlank {
                            saved.get<String>("scheduledDate")
                                ?: todayDateString()
                        }

                    val restoredTime = restoredRequest.scheduledTime
                        .orEmpty()
                        .ifBlank {
                            saved.get<String>("scheduledTime")
                                ?: "09:00"
                        }

                    saved["scheduledDate"] = restoredDate
                    saved["scheduledTime"] = restoredTime

                    _state.update {
                        it.copy(
                            id = pending.id,
                            request = restoredRequest,
                            scheduledDate = restoredDate,
                            scheduledTime = restoredTime,
                            message = "Restored request. Retry/reconcile if its outcome is unknown."
                        )
                    }

                    Log.d(
                        "BookingModel",
                        "RESTORED REQUEST - pickup=${restoredRequest.pickup}, " +
                                "destination=${restoredRequest.destination}, " +
                                "date=${restoredRequest.scheduledDate}, " +
                                "time=${restoredRequest.scheduledTime}"
                    )

                    Log.d(
                        "BookingModel",
                        "Restored pending booking. UID=$uid, ID=${pending.id}"
                    )

                    watch(pending.id)

                } else {
                    Log.d(
                        "BookingModel",
                        "No pending booking found. UID=$uid"
                    )
                }

            } catch (e: Exception) {
                Log.e(
                    "BookingModel",
                    "Pending booking restore failed",
                    e
                )
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    fun change(draft: Draft) {
        if (
            _state.value.id != null ||
            (_state.value.busy && routeJob?.isActive != true)
        ) return

        routeJob?.cancel()
        revision++

        saved["draft"] = gson.toJson(draft)

        _state.update {
            it.copy(
                draft = draft,
                busy = false,
                route = null,
                message = "Draft changed. Preview again."
            )
        }
    }

    // 예약 날짜 변경
    fun setScheduledDate(date: String) {
        if (_state.value.id != null || _state.value.busy) return

        saved["scheduledDate"] = date

        _state.update {
            it.copy(scheduledDate = date)
        }
    }

    // 예약 시간 변경
    fun setScheduledTime(time: String) {
        if (_state.value.id != null || _state.value.busy) return

        saved["scheduledTime"] = time

        _state.update {
            it.copy(scheduledTime = time)
        }
    }

    // 경로 미리보기
    fun preview() {
        if (_state.value.id != null) return

        routeJob?.cancel()

        val expected = ++revision
        val draft = _state.value.draft

        routeJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    busy = true,
                    route = null,
                    message = "Loading route..."
                )
            }

            try {
                val route = routes.preview(
                    Catalog.places[draft.pickup],
                    Catalog.places[draft.destination]
                )

                if (expected == revision) {
                    _state.update {
                        it.copy(
                            busy = false,
                            route = route,
                            message = if (route == null)
                                "No route: choose different places."
                            else
                                "Route ready. Review and book."
                        )
                    }
                }

            } catch (e: CancellationException) {
                throw e

            } catch (e: Exception) {
                Log.e(
                    "BookingModel",
                    "Route preview failed",
                    e
                )

                if (expected == revision) {
                    _state.update {
                        it.copy(
                            busy = false,
                            message = "Route failed. Check connection and retry."
                        )
                    }
                }
            }
        }
    }

    override fun onCleared() {
        routeJob?.cancel()
        tripJob?.cancel()
        super.onCleared()
    }

    // 예약 생성
    fun book() {
        val current = _state.value

        if (current.busy || (current.id == null && current.route == null)) {
            Log.e(
                "BookingModel",
                "BOOK BLOCKED - busy=${current.busy}, route=${current.route}, ID=${current.id}"
            )
            return
        }

        viewModelScope.launch {
            _state.update { it.copy(busy = true) }

            try {
                val d = current.draft
                val from = Catalog.places[d.pickup]
                val to = Catalog.places[d.destination]

                val id = current.id ?: UUID.randomUUID().toString()


                val paymentMethod = getApplication<Application>()
                    .getSharedPreferences("ride_settings", Application.MODE_PRIVATE)
                    .getString("payment_method", "Demo wallet")
                    ?: "Demo wallet"

                val req = current.request ?: Request(
                    pickup = from.label,
                    destination = to.label,
                    rideId = rides[d.ride].id,
                    passengers = d.passengers,
                    pickupLat = from.lat,
                    pickupLon = from.lon,
                    destinationLat = to.lat,
                    destinationLon = to.lon,
                    scheduledDate = current.scheduledDate,
                    scheduledTime = current.scheduledTime,
                    paymentMethod = paymentMethod
                )


                // Firebase 전송 전에 로컬 DB에 저장
                dao.savePending(
                    Pending(uid, id, gson.toJson(req))
                )

                _state.update {
                    it.copy(
                        id = id,
                        request = req
                    )
                }

                Log.d(
                    "BookingModel",
                    "Submitting booking. UID=$uid, ID=$id"
                )

                Log.d(
                    "BookingModel",
                    "BOOK REQUEST - pickup=${req.pickup}, " +
                            "destination=${req.destination}, " +
                            "date=${req.scheduledDate}, " +
                            "time=${req.scheduledTime}"
                )

                services.cloud.submit(uid, id, req)

                _state.update {
                    it.copy(
                        message = "Request received. Waiting for dispatcher."
                    )
                }

                Log.d(
                    "BookingModel",
                    "Booking submitted successfully. ID=$id"
                )

                watch(id)

            } catch (e: CancellationException) {
                throw e

            } catch (e: Exception) {
                Log.e(
                    "BookingModel",
                    "Booking submission failed. UID=$uid, ID=${_state.value.id}",
                    e
                )

                _state.update {
                    it.copy(
                        message = "Booking submission failed: ${e.message}\n" +
                                "Your request ID is preserved: ${_state.value.id}\n" +
                                "Check your connection and Firebase rules, then retry using the same ID."
                    )
                }

            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    // 예약 상태 감시
    private fun watch(id: String) {
        tripJob?.cancel()

        tripJob = viewModelScope.launch {
            try {
                services.cloud.observe(uid, id).collect { trip ->
                    _state.update {
                        it.copy(trip = trip)
                    }

                    if (trip != null && trip.status in terminalStatuses) {
                        val req = requireNotNull(_state.value.request)
                        val old = dao.find(uid, id)

                        dao.save(
                            HistoryRow(
                                uid,
                                id,
                                gson.toJson(req),
                                gson.toJson(trip),
                                old?.paid ?: false,
                                old?.savedAt ?: System.currentTimeMillis()
                            )
                        )

                        _state.update {
                            it.copy(
                                message = "${trip.status}. Open Activity for the record."
                            )
                        }
                    }
                }

            } catch (e: CancellationException) {
                throw e

            } catch (e: Exception) {
                Log.e(
                    "BookingModel",
                    "Trip status observation failed",
                    e
                )

                _state.update {
                    it.copy(
                        message = "Status unavailable. Last received status may be stale. Retry/reconcile."
                    )
                }
            }
        }
    }

    // 예약 취소 및 기존 예약 정보 복구
    fun cancel() {
        val s = _state.value
        val id = s.id
        val request = s.request

        Log.e(
            "BookingModel",
            "CANCEL CHECK - UID=$uid, ID=$id, STATUS=${s.trip?.status}"
        )

        if (id == null || request == null) {
            Log.e(
                "BookingModel",
                "CANCEL BLOCKED - Booking ID or request is missing"
            )

            _state.update {
                it.copy(
                    message = "Cannot cancel: booking ID or request is missing."
                )
            }
            return
        }

        if (s.busy || !canCancel(s.trip?.status ?: "SEARCHING")) {
            Log.e(
                "BookingModel",
                "CANCEL BLOCKED - busy=${s.busy}, status=${s.trip?.status}"
            )
            return
        }

        viewModelScope.launch {
            _state.update {
                it.copy(
                    busy = true,
                    message = "Restoring booking information..."
                )
            }

            try {
                // 기존 ID와 기존 요청 내용을 그대로 사용
                Log.d(
                    "BookingModel",
                    "Restoring booking. UID=$uid, ID=$id"
                )

                services.cloud.submit(uid, id, request)

                Log.d(
                    "BookingModel",
                    "Booking restored successfully. ID=$id"
                )

                // 복구 성공 후 동일한 ID로 취소 요청
                _state.update {
                    it.copy(
                        message = "Sending cancellation request..."
                    )
                }

                Log.d(
                    "BookingModel",
                    "Sending cancellation request. UID=$uid, ID=$id"
                )

                services.cloud.cancel(uid, id)

                _state.update {
                    it.copy(
                        message = "Cancellation requested. Waiting for dispatcher decision."
                    )
                }

                Log.d(
                    "BookingModel",
                    "Cancellation request submitted successfully. ID=$id"
                )

            } catch (e: CancellationException) {
                throw e

            } catch (e: Exception) {
                Log.e(
                    "BookingModel",
                    "Booking restoration or cancellation failed. UID=$uid, ID=$id",
                    e
                )

                _state.update {
                    it.copy(
                        message = "Booking restoration or cancellation failed. Check Firebase rules and connection."
                    )
                }

            } finally {
                _state.update {
                    it.copy(busy = false)
                }
            }
        }
    }

    // 새 예약
    fun newBooking() {
        if (
            _state.value.trip?.status !in terminalStatuses ||
            _state.value.busy
        ) return

        viewModelScope.launch {
            dao.clearPending(uid)
            tripJob?.cancel()

            val today = todayDateString()
            val defaultTime = "09:00"

            saved["scheduledDate"] = today
            saved["scheduledTime"] = defaultTime

            _state.value = BookingState(
                draft = _state.value.draft,
                scheduledDate = today,
                scheduledTime = defaultTime
            )
        }
    }

    // 결제
    fun pay(row: HistoryRow, fail: Boolean) {
        if (
            gson.fromJson(row.tripJson, Trip::class.java).status != "COMPLETED" ||
            row.paid
        ) return

        viewModelScope.launch {
            if (fail) {
                _state.update {
                    it.copy(
                        message = "Demo payment failed. Retry from the same receipt."
                    )
                }
            } else {
                dao.pay(uid, row.id)

                _state.update {
                    it.copy(
                        message = "Demo payment marked Paid. No money charged."
                    )
                }
            }
        }
    }

    // 큰 글씨 설정
    fun large(enabled: Boolean) {
        viewModelScope.launch {
            services.saveLargeText(enabled)
        }
    }
}
