package com.obliprabu.lunchbuddy

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

/**
 * Keeps a signed-in family's kids and choices the same on every device, in
 * profiles/{uid} (only that account can read it), or in families/{code} when two
 * parents share. The newest save wins. iOS does the same in Sync.swift.
 */
object Sync {
    private var listener: ListenerRegistration? = null
    private var watcher: SharedPreferences.OnSharedPreferenceChangeListener? = null
    private val later = Handler(Looper.getMainLooper())
    private var save: Runnable? = null
    /** Goes up on every start and stop, so late answers from an old one are ignored. */
    private var generation = 0

    fun start(context: Context, store: Store, changed: () -> Unit) {
        stop(store)
        if (FirebaseApp.getApps(context).isEmpty()) return
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        // Another account's family code means nothing to this one.
        if (store.prefs.getString("syncedUid", null) != uid) store.family = null
        val mine = FirebaseFirestore.getInstance().collection("profiles").document(uid)
        val mineNow = generation
        mine.get().addOnCompleteListener { task ->
            if (mineNow != generation) return@addOnCompleteListener
            if (task.isSuccessful) store.family = task.result.getString("family")
            listen(context, store, uid, mine, changed)
        }
    }

    private fun listen(context: Context, store: Store, uid: String, mine: DocumentReference, changed: () -> Unit) {
        val device = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "android"
        val code = store.family
        val doc = if (code == null) mine else mine.firestore.collection("families").document(code)
        // What the account already holds, as far as this device knows. Null until it has answered.
        var known: Map<String, Any>? = null
        fun remember() {
            store.prefs.edit().putString("syncedUid", uid).putString("syncedPath", doc.path).apply()
        }

        listener = doc.addSnapshotListener { found, _ ->
            if (found == null || found.metadata.hasPendingWrites()) return@addSnapshotListener
            val previous = store.prefs.getString("syncedUid", null)
            @Suppress("UNCHECKED_CAST")
            val data = found.get("data") as? Map<String, Any?>
            if (data != null) {
                if (found.getString("device") != device || store.prefs.getString("syncedPath", null) != doc.path) {
                    val before = store.export()
                    store.restore(data)
                    known = store.export()
                    remember()
                    if (known != before) changed()
                } else if (known == null) {
                    known = store.export()
                }
            } else if (!found.metadata.isFromCache) {
                if (code != null) {
                    // The other parent stopped sharing: go back to this account's own copy.
                    store.family = null
                    mine.update("family", FieldValue.delete())
                    start(context, store, changed)
                } else {
                    // A new account: give it this device's family, unless that family is someone else's.
                    if (previous != null && previous != uid) {
                        store.forget()
                        changed()
                    }
                    known = store.export()
                    mine.set(mapOf("device" to device, "data" to known))
                    remember()
                }
            }
        }

        watcher = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            save?.let(later::removeCallbacks)
            save = Runnable {
                val now = store.export()
                if (known != null && now != known) {
                    known = now
                    val values = mapOf("device" to device, "data" to now)
                    // A family document also names its owner, which a plain set would wipe.
                    if (code == null) doc.set(values) else doc.update(values)
                }
            }.also { later.postDelayed(it, 800) }
        }
        store.prefs.registerOnSharedPreferenceChangeListener(watcher)
    }

    fun stop(store: Store) {
        generation++
        listener?.remove()
        listener = null
        watcher?.let(store.prefs::unregisterOnSharedPreferenceChangeListener)
        watcher = null
        save?.let(later::removeCallbacks)
    }
}
