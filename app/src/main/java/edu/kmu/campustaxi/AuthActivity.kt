package edu.kmu.campustaxi

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.firebase.auth.UserProfileChangeRequest
import edu.kmu.campustaxi.databinding.ActivityWelcomeBinding
import edu.kmu.campustaxi.databinding.ActivityAuthBinding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class AuthActivity : AppCompatActivity() {

    private val services get() = application as TaxiApp

    private val preferences by lazy {
        getSharedPreferences("campus_taxi_preferences", MODE_PRIVATE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (services.configError == null &&
            services.auth.currentUser != null
        ) {
            enter()
        } else {
            welcome()
        }
    }

    private fun enter() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    private fun welcome() {
        val b = ActivityWelcomeBinding.inflate(layoutInflater)

        b.signIn.setOnClickListener {
            form(false)
        }

        b.register.setOnClickListener {
            form(true)
        }

        b.configError.text = services.configError.orEmpty()

        setContentView(b.root)
        b.root.systemPadding()
    }

    private fun form(register: Boolean) {

        val b = ActivityAuthBinding.inflate(layoutInflater)

        b.formTitle.text =
            if (register) "Create account" else "Sign in"

        b.nameBox.visibility =
            if (register) View.VISIBLE else View.GONE

        b.confirmationBox.visibility =
            if (register) View.VISIBLE else View.GONE

        b.agreeTerms.visibility =
            if (register) View.VISIBLE else View.GONE

        b.receiveOffers.visibility =
            if (register) View.VISIBLE else View.GONE

        b.rememberEmail.visibility =
            if (register) View.GONE else View.VISIBLE

        b.reset.visibility =
            if (register) View.GONE else View.VISIBLE

        val name = Field(b.nameBox, b.fullName)
        val email = Field(b.emailBox, b.email)
        val password = Field(b.passwordBox, b.password)

        val confirmation =
            if (register) Field(b.confirmationBox, b.confirmation)
            else null

        val status = b.authStatus
        val submit = b.submit

        var busy = false

        // Restore remembered email.
        if (!register) {
            b.email.setText(
                preferences.getString("remembered_email", "")
            )

            b.rememberEmail.isChecked =
                preferences.getBoolean("remember_email", false)
        }

        submit.text =
            if (register) "Create account" else "Sign in"

        submit.setOnClickListener {

            if (busy) return@setOnClickListener

            name.box.error = null
            email.box.error = null
            password.box.error = null
            confirmation?.box?.error = null

            status.text = ""

            val fullName = b.fullName.text.toString().trim()
            val e = b.email.text.toString().trim()
            val p = b.password.text.toString()
            val confirm = b.confirmation.text.toString()

            when {

                register && fullName.isBlank() -> {
                    name.box.error = "Enter your full name"
                }

                !android.util.Patterns.EMAIL_ADDRESS
                    .matcher(e).matches() -> {
                    email.box.error = "Enter a valid email address"
                }

                p.isBlank() -> {
                    password.box.error = "Enter your password"
                }

                register && p.length < 6 -> {
                    password.box.error =
                        "Password must be at least 6 characters"
                }

                register && p != confirm -> {
                    confirmation?.box?.error =
                        "Passwords do not match"
                }

                register && !b.agreeTerms.isChecked -> {
                    status.text =
                        "Please agree to the terms and conditions."
                }

                services.configError != null -> {
                    status.text = services.configError
                }

                else -> {

                    lifecycleScope.launch {

                        busy = true
                        submit.isEnabled = false
                        status.text = "Please wait..."

                        try {

                            if (register) {

                                val result = services.auth
                                    .createUserWithEmailAndPassword(e, p)
                                    .await()

                                val profile =
                                    UserProfileChangeRequest.Builder()
                                        .setDisplayName(fullName)
                                        .build()

                                result.user
                                    ?.updateProfile(profile)
                                    ?.await()

                                status.text = "Account created."

                            } else {

                                services.auth
                                    .signInWithEmailAndPassword(e, p)
                                    .await()

                                // Save or clear remembered email.
                                preferences.edit()
                                    .putBoolean(
                                        "remember_email",
                                        b.rememberEmail.isChecked
                                    )
                                    .putString(
                                        "remembered_email",
                                        if (b.rememberEmail.isChecked) e else ""
                                    )
                                    .apply()
                            }

                            enter()

                        } catch (cancelled: CancellationException) {

                            throw cancelled

                        } catch (error: Exception) {

                            status.text = when {
                                error.message?.contains(
                                    "email address is already in use",
                                    ignoreCase = true
                                ) == true ->
                                    "This email is already registered."

                                error.message?.contains(
                                    "password",
                                    ignoreCase = true
                                ) == true ->
                                    "Please check your password."

                                error.message?.contains(
                                    "network",
                                    ignoreCase = true
                                ) == true ->
                                    "Connection error. Please try again."

                                else ->
                                    "Authentication failed. Check your email, password and connection."
                            }

                        } finally {

                            busy = false
                            submit.isEnabled = true
                        }
                    }
                }
            }
        }

        // Password reset.
        b.reset.setOnClickListener {

            val e = b.email.text.toString().trim()

            if (
                services.configError == null &&
                android.util.Patterns.EMAIL_ADDRESS.matcher(e).matches()
            ) {

                lifecycleScope.launch {

                    try {

                        services.auth
                            .sendPasswordResetEmail(e)
                            .await()

                        status.text =
                            "Password reset email sent. Check your inbox."

                    } catch (cancelled: CancellationException) {

                        throw cancelled

                    } catch (_: Exception) {

                        status.text =
                            "If this address can receive a reset, check its inbox."
                    }
                }

            } else {

                email.box.error =
                    "Enter a valid email and finish Firebase setup"
            }
        }

        b.switchForm.text =
            if (register) {
                "Already registered? Sign in"
            } else {
                "New here? Create your account"
            }

        b.switchForm.setOnClickListener {

            if (!busy) {
                form(!register)
            }
        }

        b.welcome.setOnClickListener {

            if (!busy) {
                welcome()
            }
        }

        setContentView(b.root)
        b.root.systemPadding()
    }
}
