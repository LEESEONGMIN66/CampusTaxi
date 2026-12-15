package edu.kmu.campustaxi

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.GravityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import com.google.firebase.auth.FirebaseAuth
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import edu.kmu.campustaxi.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private var listener: FirebaseAuth.AuthStateListener? = null

    private val services
        get() = application as TaxiApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (
            services.configError != null ||
            services.auth.currentUser == null
        ) {
            signOutScreen()
            return
        }

        val owner = services.auth.currentUser!!.uid

        // 시스템 영역 처리
        WindowCompat.setDecorFitsSystemWindows(window, false)

        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT

        WindowInsetsControllerCompat(
            window,
            window.decorView
        ).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = true
        }

        // 화면 연결
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupWindowInsets()

        // 상단 툴바
        binding.toolbar.visibility = View.VISIBLE
        binding.toolbar.title = "Campus Taxi"
        binding.toolbar.setBackgroundColor(
            Color.parseColor("#167568")
        )
        binding.toolbar.setTitleTextColor(Color.WHITE)

        // 메뉴 아이콘
        binding.toolbar.setNavigationIcon(
            android.R.drawable.ic_menu_sort_by_size
        )

        binding.toolbar.navigationIcon?.setTint(Color.WHITE)
        binding.toolbar.navigationContentDescription = "Open menu"

        binding.toolbar.setNavigationOnClickListener {
            binding.drawer.openDrawer(GravityCompat.START)
        }

        // 드로어 프로필 정보
        val header = binding.drawerMenu.getHeaderView(0)

        val drawerName =
            header.findViewById<TextView>(R.id.drawerName)

        val drawerEmail =
            header.findViewById<TextView>(R.id.drawerEmail)

        val user = services.auth.currentUser

        drawerName.text = user?.displayName
            ?.takeIf { it.isNotBlank() }
            ?: "Campus Taxi User"

        drawerEmail.text = user?.email ?: ""

        // 하단 메뉴
        binding.nav.setOnItemSelectedListener {

            show(
                when (it.itemId) {
                    R.id.nav_history -> HistoryFragment()
                    R.id.nav_account -> AccountFragment()
                    else -> BookFragment()
                }
            )

            true
        }

        // 드로어 메뉴
        binding.drawerMenu.setNavigationItemSelectedListener { item ->

            binding.drawer.closeDrawers()

            when (item.itemId) {

                R.id.drawer_settings -> {
                    show(SettingsFragment())
                }

                R.id.drawer_payment -> {
                    show(PaymentPreferenceFragment())
                }

                R.id.drawer_help -> {
                    MaterialAlertDialogBuilder(this)
                        .setTitle("Campus Taxi")
                        .setMessage(
                            "Keimyung University capstone. " +
                                    "Manual pickup requires no location permission. " +
                                    "Demo lines are not road directions. " +
                                    "No real driver or payment is booked. " +
                                    "Map data © OpenStreetMap contributors."
                        )
                        .setPositiveButton("OK", null)
                        .show()
                }
            }

            true
        }

        // 뒤로 가기
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {

                override fun handleOnBackPressed() {

                    if (
                        binding.drawer.isDrawerOpen(
                            GravityCompat.START
                        )
                    ) {

                        binding.drawer.closeDrawers()

                    } else {

                        val currentFragment =
                            supportFragmentManager.findFragmentById(
                                R.id.content
                            )

                        if (currentFragment !is BookFragment) {

                            binding.nav.selectedItemId = R.id.nav_book

                            show(BookFragment())

                        } else {

                            finish()
                        }
                    }
                }
            }
        )

        // 첫 화면
        if (savedInstanceState == null) {
            show(BookFragment())
        }

        // 로그인 계정 변경 감지
        listener = FirebaseAuth.AuthStateListener {

            if (it.currentUser?.uid != owner) {
                signOutScreen()
            }

        }.also {
            services.auth.addAuthStateListener(it)
        }
    }

    // 폴드폰 및 일반 휴대폰 시스템 영역 처리
    private fun setupWindowInsets() {

        val toolbarHeight =
            (56 * resources.displayMetrics.density).toInt()

        val originalNavBottom = binding.nav.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(
            binding.root
        ) { _, insets ->

            val statusInsets = insets.getInsets(
                WindowInsetsCompat.Type.statusBars() or
                        WindowInsetsCompat.Type.displayCutout()
            )

            val navigationInsets = insets.getInsets(
                WindowInsetsCompat.Type.navigationBars()
            )

            // 상단 상태 표시줄 공간 확보
            binding.toolbar.updateLayoutParams {
                height = toolbarHeight + statusInsets.top
            }

            binding.toolbar.updatePadding(
                top = statusInsets.top
            )

            // 하단 내비게이션 공간 확보
            binding.nav.updatePadding(
                bottom = originalNavBottom + navigationInsets.bottom
            )

            insets
        }

        ViewCompat.requestApplyInsets(binding.root)
    }

    // 프래그먼트 화면 전환
    private fun show(fragment: Fragment) {

        supportFragmentManager.beginTransaction()
            .replace(R.id.content, fragment)
            .commit()
    }

    // 로그인 화면으로 이동
    private fun signOutScreen() {

        startActivity(
            Intent(
                this,
                AuthActivity::class.java
            ).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TASK
            )
        )

        finish()
    }

    override fun onDestroy() {

        listener?.let {
            services.auth.removeAuthStateListener(it)
        }

        super.onDestroy()
    }
}
