package edu.kmu.campustaxi

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import androidx.fragment.app.Fragment
import edu.kmu.campustaxi.databinding.FragmentSettingsBinding

class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private val prefs by lazy {
        requireContext().getSharedPreferences(
            "ride_settings",
            Context.MODE_PRIVATE
        )
    }

    companion object {
        private const val KEY_TRIP_UPDATES = "trip_updates"
        private const val KEY_PROMOTIONS = "promotional_offers"
        private const val KEY_RADIUS = "search_radius"
        private const val KEY_APPEARANCE = "appearance"
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        _binding = FragmentSettingsBinding.inflate(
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

        loadSettings()

        // 검색 반경 변경
        binding.searchRadius.addOnChangeListener {
                _, value, _ ->

            binding.radiusValue.text =
                "${value.toInt()} km"
        }

        // 설정 저장
        binding.savePreferences.setOnClickListener {
            saveSettings()
        }
    }

    // 저장된 설정 불러오기
    private fun loadSettings() {

        binding.tripUpdates.isChecked =
            prefs.getBoolean(KEY_TRIP_UPDATES, true)

        binding.promotionalOffers.isChecked =
            prefs.getBoolean(KEY_PROMOTIONS, false)

        val radius = prefs.getInt(KEY_RADIUS, 5)

        binding.searchRadius.value = radius.toFloat()
        binding.radiusValue.text = "$radius km"

        when (prefs.getString(KEY_APPEARANCE, "system")) {

            "light" -> {
                binding.appearanceGroup.check(
                    R.id.appearanceLight
                )
            }

            "dark" -> {
                binding.appearanceGroup.check(
                    R.id.appearanceDark
                )
            }

            else -> {
                binding.appearanceGroup.check(
                    R.id.appearanceSystem
                )
            }
        }
    }

    // 설정 저장 및 테마 적용
    private fun saveSettings() {

        val appearance = when (
            binding.appearanceGroup.checkedButtonId
        ) {

            R.id.appearanceLight -> "light"

            R.id.appearanceDark -> "dark"

            else -> "system"
        }

        // SharedPreferences에 설정 저장
        prefs.edit()
            .putBoolean(
                KEY_TRIP_UPDATES,
                binding.tripUpdates.isChecked
            )
            .putBoolean(
                KEY_PROMOTIONS,
                binding.promotionalOffers.isChecked
            )
            .putInt(
                KEY_RADIUS,
                binding.searchRadius.value.toInt()
            )
            .putString(
                KEY_APPEARANCE,
                appearance
            )
            .apply()

        // 선택한 테마 적용
        val nightMode = when (appearance) {

            "light" ->
                AppCompatDelegate.MODE_NIGHT_NO

            "dark" ->
                AppCompatDelegate.MODE_NIGHT_YES

            else ->
                AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }

        AppCompatDelegate.setDefaultNightMode(nightMode)

        Toast.makeText(
            requireContext(),
            "Preferences saved successfully",
            Toast.LENGTH_SHORT
        ).show()
    }

    override fun onDestroyView() {

        _binding = null

        super.onDestroyView()
    }
}
