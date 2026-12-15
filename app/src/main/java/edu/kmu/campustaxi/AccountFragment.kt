package edu.kmu.campustaxi

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import edu.kmu.campustaxi.databinding.FragmentAccountBinding
import kotlinx.coroutines.launch

class AccountFragment : Fragment() {

    private val model: BookingModel by activityViewModels()

    private var render: ((Boolean) -> Unit)? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        val app = requireActivity().application as TaxiApp

        val b = FragmentAccountBinding.inflate(
            inflater,
            container,
            false
        )

        // 로그인한 사용자 정보 표시
        b.email.text = app.auth.currentUser?.email ?: "Signed out"
        b.uid.text = "UID: ${model.uid}"

        // 큰 글씨 설정
        val large = b.largeText
        val sample = b.sample

        render = { on ->
            large.isChecked = on
            sample.textSize = if (on) 22f else 16f
        }

        large.setOnCheckedChangeListener { _, on ->
            model.large(on)
        }

        // 로그아웃
        b.signOut.setOnClickListener {
            app.auth.signOut()
        }

        return b.root
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?
    ) {

        viewLifecycleOwner.lifecycleScope.launch {

            viewLifecycleOwner.repeatOnLifecycle(
                Lifecycle.State.STARTED
            ) {

                model.largeText.collect { value ->
                    render?.invoke(value)
                }

            }
        }
    }

    override fun onDestroyView() {
        render = null
        super.onDestroyView()
    }
}
