package edu.kmu.campustaxi

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import edu.kmu.campustaxi.databinding.FragmentPaymentPreferenceBinding

class PaymentPreferenceFragment : Fragment() {

    private var _binding: FragmentPaymentPreferenceBinding? = null
    private val binding get() = _binding!!

    private val prefs by lazy {
        requireContext().getSharedPreferences(
            "ride_settings",
            Context.MODE_PRIVATE
        )
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPaymentPreferenceBinding.inflate(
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

        // 저장된 결제 방식 불러오기
        when (prefs.getString("payment_method", "Demo wallet")) {
            "Cash simulation" -> {
                binding.paymentOptions.check(R.id.paymentCashSimulation)
            }

            "Test decline" -> {
                binding.paymentOptions.check(R.id.paymentTestDecline)
            }

            else -> {
                binding.paymentOptions.check(R.id.paymentDemoWallet)
            }
        }

        // 결제 방식 저장
        binding.savePaymentPreference.setOnClickListener {

            val selectedMethod = when (
                binding.paymentOptions.checkedRadioButtonId
            ) {
                R.id.paymentCashSimulation -> "Cash simulation"
                R.id.paymentTestDecline -> "Test decline"
                else -> "Demo wallet"
            }

            prefs.edit()
                .putString("payment_method", selectedMethod)
                .apply()

            Toast.makeText(
                requireContext(),
                "Payment preference saved",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
