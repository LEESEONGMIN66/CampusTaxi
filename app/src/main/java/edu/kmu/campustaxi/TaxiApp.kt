package edu.kmu.campustaxi

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import androidx.room.Room
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase

class TaxiApp : Application() {

    var configError: String? = null

    lateinit var auth: FirebaseAuth
    lateinit var cloud: Cloud
    lateinit var db: TaxiDatabase

    override fun onCreate() {
        super.onCreate()

        // 저장된 화면 테마 불러오기
        applySavedTheme()

        // Room 데이터베이스 생성
        db = Room.databaseBuilder(
            this,
            TaxiDatabase::class.java,
            "campus-taxi.db"
        ).build()

        // Firebase 설정 확인
        if (
            listOf(
                BuildConfig.API_KEY,
                BuildConfig.APP_ID,
                BuildConfig.PROJECT_ID,
                BuildConfig.DATABASE_URL
            ).any {
                it.isBlank() || it.contains("replace-with")
            }
        ) {
            configError =
                "Complete firebase.properties, then Sync and rebuild."
            return
        }

        // Firebase 초기화
        try {

            val app = FirebaseApp.initializeApp(
                this,
                FirebaseOptions.Builder()
                    .setApiKey(BuildConfig.API_KEY)
                    .setApplicationId(BuildConfig.APP_ID)
                    .setProjectId(BuildConfig.PROJECT_ID)
                    .setDatabaseUrl(BuildConfig.DATABASE_URL)
                    .build()
            )

            if (app == null) {
                configError = "Firebase initialization failed."
                return
            }

            auth = FirebaseAuth.getInstance(app)

            cloud = Cloud(
                auth,
                FirebaseDatabase.getInstance(app),
                BuildConfig.DATABASE_URL
            )

        } catch (e: Exception) {

            configError =
                "Firebase configuration is invalid. Check the four properties and rebuild."
        }
    }

    // 저장된 테마 적용
    private fun applySavedTheme() {

        val prefs = getSharedPreferences(
            "ride_settings",
            MODE_PRIVATE
        )

        val appearance = prefs.getString(
            "appearance",
            "system"
        )

        val nightMode = when (appearance) {

            "light" ->
                AppCompatDelegate.MODE_NIGHT_NO

            "dark" ->
                AppCompatDelegate.MODE_NIGHT_YES

            else ->
                AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }

        AppCompatDelegate.setDefaultNightMode(nightMode)
    }
}
