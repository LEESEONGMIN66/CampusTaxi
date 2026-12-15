package edu.kmu.campustaxi

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await


data class BookingRequestRecord(
    val id: String = "",
    val request: Request = Request()
)

class Cloud(
    private val auth: FirebaseAuth,
    private val database: FirebaseDatabase,
    url: String
) {

    companion object {
        private const val TAG = "Cloud"
    }

    private suspend fun token(uid: String) {
        val user = requireNotNull(auth.currentUser) {
            "Sign in again"
        }

        check(user.uid == uid) {
            "Account changed"
        }

        requireNotNull(user.getIdToken(false).await().token)
    }

    suspend fun submit(uid: String, id: String, request: Request) {
        token(uid)

        val ref = database
            .getReference("bookingRequests")
            .child(uid)
            .child(id)

        val snapshot = ref.get().await()

        if (snapshot.exists()) {
            val existing = snapshot.getValue(Request::class.java)

            check(existing == request) {
                "Request ID conflicts with stored data"
            }

            Log.d(TAG, "Existing booking request found: $id")
            return
        }

        ref.setValue(request).await()

        Log.d(TAG, "Booking request submitted: UID=$uid, ID=$id")
    }

    fun observe(uid: String, id: String): Flow<Trip?> = callbackFlow {

        val ref = database
            .getReference("trips")
            .child(uid)
            .child(id)

        Log.d(TAG, "Start observing trip: UID=$uid, ID=$id")

        val listener = object : ValueEventListener {

            override fun onDataChange(snapshot: DataSnapshot) {
                try {
                    Log.d(TAG, "Firebase data received: ${snapshot.value}")

                    if (!snapshot.exists()) {
                        Log.w(TAG, "Trip data does not exist: $id")
                        trySend(null)
                        return
                    }

                    val trip = snapshot.getValue(Trip::class.java)
                        ?: throw IllegalStateException(
                            "Trip data could not be converted"
                        )

                    require(trip.status in statuses) {
                        "Invalid trip status: ${trip.status}"
                    }

                    require(trip.fareWon in 0..1000000) {
                        "Invalid fare: ${trip.fareWon}"
                    }

                    Log.d(
                        TAG,
                        "Trip status updated: ${trip.status}, " +
                                "Driver=${trip.driver}, Fare=${trip.fareWon}"
                    )

                    val result = trySend(trip)

                    if (result.isFailure) {
                        Log.e(
                            TAG,
                            "Failed to send trip to BookingModel",
                            result.exceptionOrNull()
                        )
                    }

                } catch (e: Exception) {

                    Log.e(
                        TAG,
                        "Failed to process Firebase trip data",
                        e
                    )

                    // 잘못된 데이터가 들어와도 감시를 종료하지 않음
                    trySend(null)
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e(
                    TAG,
                    "Firebase observation cancelled: ${error.message}",
                    error.toException()
                )

                close(error.toException())
            }
        }

        ref.addValueEventListener(listener)

        awaitClose {
            Log.d(TAG, "Stop observing trip: $id")
            ref.removeEventListener(listener)
        }
    }

    suspend fun cancel(uid: String, id: String) {
        token(uid)

        val ref = database
            .getReference("cancellationRequests")
            .child(uid)
            .child(id)

        val existing = ref.get().await()

        if (!existing.exists()) {
            ref.setValue(
                mapOf(
                    "reason" to "Passenger requested cancellation"
                )
            ).await()

            Log.d(TAG, "Cancellation request submitted: $id")
        }
    }


    // Firebase에 저장된 예약 목록 조회
    fun observeRequests(uid: String): Flow<List<BookingRequestRecord>> =
        callbackFlow {

            val ref = database
                .getReference("bookingRequests")
                .child(uid)

            val listener = object : ValueEventListener {

                override fun onDataChange(snapshot: DataSnapshot) {

                    val records = snapshot.children.mapNotNull { child ->

                        val request = child.getValue(Request::class.java)

                        if (request != null) {
                            BookingRequestRecord(
                                id = child.key ?: return@mapNotNull null,
                                request = request
                            )
                        } else {
                            null
                        }
                    }

                    trySend(records)
                }

                override fun onCancelled(error: DatabaseError) {
                    close(error.toException())
                }
            }

            ref.addValueEventListener(listener)

            awaitClose {
                ref.removeEventListener(listener)
            }
        }

}
