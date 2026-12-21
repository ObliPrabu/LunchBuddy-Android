package com.obliprabu.lunchbuddy

import android.app.Activity
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CredentialManagerCallback
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider

/**
 * Signing in and up through Firebase, with Google or with an email and password.
 * Needs app/google-services.json. The app never stores or logs a password; it
 * goes straight to Firebase.
 */
object Account {
    /**
     * Only hides or shows screens on this phone. Anything that has to be truly
     * protected needs the same check in Firebase security rules.
     */

    private fun user(context: Context) = if (isSetUp(context)) FirebaseAuth.getInstance().currentUser else null

    fun needsConfirming(context: Context) = user(context)?.isEmailVerified == false

    /** The address must be confirmed, or anyone could sign up as the admin. */
    fun isAdmin(context: Context) =
        user(context)?.let { it.isEmailVerified && it.email.equals(BuildConfig.ADMIN_EMAIL, ignoreCase = true) } == true

    /** Asks Firebase again, to notice an email that has since been confirmed. */
    fun refresh(context: Context, done: () -> Unit) {
        // A fresh token too, or the database would still think the email is unconfirmed.
        user(context)?.reload()?.addOnCompleteListener {
            user(context)?.getIdToken(true)?.addOnCompleteListener { done() }
        }
    }

    fun resendConfirmation(context: Context, done: (String) -> Unit) {
        user(context)?.sendEmailVerification()?.addOnCompleteListener {
            done(if (it.isSuccessful) "Email sent. Check your inbox and spam." else "Couldn't send it. Try again later.")
        }
    }

    /** [done] gets null on success, otherwise what to tell the person. */
    fun signInWithEmail(activity: Activity, email: String, password: String, newAccount: Boolean, done: (String?) -> Unit) {
        if (!isSetUp(activity)) return done("Sign-in isn't set up yet. You can continue without an account.")
        if (email.isBlank() || password.isEmpty()) return done("Type your email and password.")
        val auth = FirebaseAuth.getInstance()
        val task =
            if (newAccount) auth.createUserWithEmailAndPassword(email.trim(), password)
            else auth.signInWithEmailAndPassword(email.trim(), password)
        task.addOnCompleteListener(activity) {
            if (it.isSuccessful) {
                if (newAccount) auth.currentUser?.sendEmailVerification()
                done(null)
            } else {
                done(it.exception?.localizedMessage ?: "That didn't work. Please try again.")
            }
        }
    }

    fun resetPassword(context: Context, email: String, done: (String) -> Unit) {
        if (!isSetUp(context) || email.isBlank()) return done("Type your email first.")
        FirebaseAuth.getInstance().sendPasswordResetEmail(email.trim()).addOnCompleteListener {
            done(if (it.isSuccessful) "If that account exists, a reset email is on its way." else "Couldn't send it. Check the address.")
        }
    }
    private fun isSetUp(context: Context) = FirebaseApp.getApps(context).isNotEmpty()

    fun email(context: Context): String? =
        if (isSetUp(context)) FirebaseAuth.getInstance().currentUser?.email else null

    /** [done] gets null on success, otherwise what to tell the person. An empty message means they cancelled. */
    fun signIn(activity: Activity, done: (String?) -> Unit) {
        // The config file's plugin writes this string; it is missing until Google sign-in is switched on in Firebase.
        val id = activity.resources.getIdentifier("default_web_client_id", "string", activity.packageName)
        if (!isSetUp(activity) || id == 0) {
            done("Google sign-in isn't set up yet. You can continue without an account.")
            return
        }
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(GetSignInWithGoogleOption.Builder(activity.getString(id)).build())
            .build()
        CredentialManager.create(activity).getCredentialAsync(
            activity,
            request,
            null,
            ContextCompat.getMainExecutor(activity),
            object : CredentialManagerCallback<GetCredentialResponse, GetCredentialException> {
                override fun onResult(result: GetCredentialResponse) {
                    val credential = result.credential
                    if (credential !is CustomCredential ||
                        credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                    ) {
                        done("Google sign-in didn't work. Please try again.")
                        return
                    }
                    val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
                    FirebaseAuth.getInstance()
                        .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                        .addOnCompleteListener(activity) { task ->
                            done(if (task.isSuccessful) null else "Google sign-in didn't work. Please try again.")
                        }
                }

                override fun onError(e: GetCredentialException) {
                    done(
                        if (e is GetCredentialCancellationException) "" else
                            "Google sign-in didn't work. Check that a Google account is on this phone.",
                    )
                }
            },
        )
    }

    fun signOut(context: Context) {
        if (!isSetUp(context)) return
        FirebaseAuth.getInstance().signOut()
        CredentialManager.create(context).clearCredentialStateAsync(
            ClearCredentialStateRequest(),
            null,
            ContextCompat.getMainExecutor(context),
            object : CredentialManagerCallback<Void?, ClearCredentialException> {
                override fun onResult(result: Void?) = Unit
                override fun onError(e: ClearCredentialException) = Unit
            },
        )
    }
}
