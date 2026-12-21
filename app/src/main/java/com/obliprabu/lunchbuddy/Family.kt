package com.obliprabu.lunchbuddy

import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.security.SecureRandom

// Sharing with another parent, and deleting everything. [done] messages are shown to the person.

private val db get() = FirebaseFirestore.getInstance()
private val me get() = FirebaseAuth.getInstance().currentUser

/** No letters or digits that look alike. 12 of them can't realistically be guessed. */
private fun newCode(): String {
    val letters = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    val random = SecureRandom()
    return (1..12).map { letters[random.nextInt(letters.length)] }.joinToString("")
}

fun startSharing(store: Store, done: (String?) -> Unit) {
    val uid = me?.uid ?: return done("Sign in first.")
    val code = newCode()
    db.collection("families").document(code)
        .set(mapOf("owner" to uid, "device" to "new", "data" to store.export()))
        .continueWithTask { made ->
            if (!made.isSuccessful) throw made.exception!!
            db.collection("profiles").document(uid).set(mapOf("family" to code), SetOptions.merge())
        }
        .addOnCompleteListener {
            if (it.isSuccessful) store.family = code
            done(if (it.isSuccessful) null else "Couldn't start sharing. Are the newest rules published?")
        }
}

fun joinFamily(store: Store, typed: String, done: (String?) -> Unit) {
    val uid = me?.uid ?: return done("Sign in first.")
    val code = typed.uppercase().filter { it.isLetterOrDigit() }
    if (code.length != 12) return done("A family code has 12 letters and numbers.")
    db.collection("families").document(code).get().addOnCompleteListener { found ->
        if (!found.isSuccessful || !found.result.exists()) return@addOnCompleteListener done("No family has that code.")
        db.collection("profiles").document(uid).set(mapOf("family" to code), SetOptions.merge())
            .addOnCompleteListener {
                if (it.isSuccessful) store.family = code
                done(if (it.isSuccessful) null else "Couldn't join. Try again.")
            }
    }
}

/** The parent who made the family ends it for both; the other one just leaves. Both keep a copy. */
fun stopSharing(store: Store, done: (String?) -> Unit) {
    val uid = me?.uid ?: return done("Sign in first.")
    val code = store.family ?: return done(null)
    val shared = db.collection("families").document(code)
    shared.get().addOnCompleteListener { found ->
        val owned = found.isSuccessful && found.result.getString("owner") == uid
        val ended: Task<Void> = if (owned) shared.delete() else Tasks.forResult(null)
        ended.continueWithTask {
            db.collection("profiles").document(uid).set(mapOf("device" to "left", "data" to store.export()))
        }.addOnCompleteListener {
            if (it.isSuccessful) store.family = null
            done(if (it.isSuccessful) null else "Couldn't stop sharing. Try again.")
        }
    }
}

/**
 * Deletes what is stored online for this account, then the account itself. Call
 * with syncing stopped, or it would save everything straight back.
 */
fun deleteAccount(done: (String) -> Unit) {
    val user = me ?: return done("Sign in first.")
    val profile = db.collection("profiles").document(user.uid)
    profile.get().continueWithTask { found ->
        val code = if (found.isSuccessful) found.result.getString("family") else null
        val family = if (code == null) Tasks.forResult(null) else db.collection("families").document(code).let { shared ->
            shared.get().continueWithTask {
                if (it.isSuccessful && it.result.getString("owner") == user.uid) shared.delete() else Tasks.forResult(null)
            }
        }
        val messages = db.collection("feedback").whereEqualTo("uid", user.uid).get().continueWithTask { list ->
            if (!list.isSuccessful) throw list.exception!!
            Tasks.whenAll(list.result.map { it.reference.delete() })
        }
        Tasks.whenAll(family, messages)
    }.continueWithTask {
        if (!it.isSuccessful) throw it.exception!!
        Tasks.whenAll(profile.delete(), db.collection("users").document(user.uid).delete())
    }.addOnCompleteListener { removed ->
        if (!removed.isSuccessful) return@addOnCompleteListener done("Couldn't delete everything. Check your connection and try again.")
        user.delete().addOnCompleteListener {
            done(
                if (it.isSuccessful) "Your account and data are deleted." else
                    "Your saved data is deleted. To remove the sign-in too, sign in again and press Delete once more.",
            )
        }
    }
}
