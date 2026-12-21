package com.obliprabu.lunchbuddy

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import java.util.Date

/**
 * The only things kept online: who has an account and the feedback they send.
 * firestore.rules decides who may read it. iOS uses the same collections.
 */
object Online {
    const val MAX = 200

    data class Person(val email: String, val joined: Date?, val lastSeen: Date?)
    data class Note(val id: String, val email: String, val text: String)
    data class Dashboard(val people: List<Person>, val notes: List<Note>)

    private fun user(context: Context) =
        if (FirebaseApp.getApps(context).isEmpty()) null else FirebaseAuth.getInstance().currentUser

    private val db get() = FirebaseFirestore.getInstance()

    /** Records that this account used the app. Failing quietly is fine. */
    fun checkIn(context: Context) {
        val user = user(context) ?: return
        db.collection("users").document(user.uid).set(
            mapOf(
                "email" to user.email,
                "joined" to user.metadata?.creationTimestamp?.let { Date(it) },
                "lastSeen" to FieldValue.serverTimestamp(),
            ),
        )
    }

    fun sendFeedback(context: Context, text: String, done: (Boolean) -> Unit) {
        val user = user(context) ?: return done(false)
        db.collection("feedback").add(
            mapOf(
                "uid" to user.uid,
                "email" to user.email,
                "text" to text.trim().take(500),
                "created" to FieldValue.serverTimestamp(),
            ),
        ).addOnCompleteListener { done(it.isSuccessful) }
    }

    /**
     * Fetches the admin's added foods and dishes; offline, Firestore answers from
     * its own cache. [done] is told whether anything changed.
     */
    fun loadCatalog(context: Context, done: (Boolean) -> Unit) {
        if (FirebaseApp.getApps(context).isEmpty()) return
        db.collection("foods").get().addOnSuccessListener { foods ->
            db.collection("dishes").get().addOnSuccessListener { dishes ->
                done(
                    Catalog.replace(
                        foods.map {
                            Food(
                                it.id,
                                it.getString("name").orEmpty(),
                                it.getString("group").orEmpty(),
                                strings(it.get("allergens")).toSet(),
                                it.getString("kind").orEmpty(),
                                it.getString("emoji").orEmpty(),
                            )
                        },
                        dishes.map {
                            Dish(
                                it.getString("name").orEmpty(),
                                strings(it.get("needs")),
                                strings(it.get("meals")).toSet(),
                                it.getString("how").orEmpty(),
                                it.getLong("effort")?.toInt() ?: 2,
                            )
                        },
                    ),
                )
            }
        }
    }

    private fun strings(value: Any?) = (value as? List<*>)?.filterIsInstance<String>().orEmpty()

    fun addFood(name: String, type: FoodType, emoji: String, allergens: Set<String>, done: (Boolean) -> Unit) {
        db.collection("foods").add(
            mapOf(
                "name" to name,
                "group" to type.group,
                "kind" to type.kind,
                "emoji" to emoji.ifBlank { type.emoji },
                "allergens" to allergens.toList(),
            ),
        ).addOnCompleteListener { done(it.isSuccessful) }
    }

    fun addDish(name: String, needs: List<String>, meals: List<String>, how: String, effort: Int, done: (Boolean) -> Unit) {
        db.collection("dishes").add(mapOf("name" to name, "needs" to needs, "meals" to meals, "how" to how, "effort" to effort))
            .addOnCompleteListener { done(it.isSuccessful) }
    }

    /** Removes an added food by its id, or an added dish by its name. */
    fun removeFood(id: String, done: () -> Unit) {
        db.collection("foods").document(id).delete().addOnCompleteListener { done() }
    }

    fun removeDish(name: String, done: () -> Unit) {
        db.collection("dishes").whereEqualTo("name", name).get().addOnSuccessListener { found ->
            found.forEach { it.reference.delete() }
            done()
        }
    }

    /** [done] gets null if the database refused or couldn't be reached. */
    fun dashboard(done: (Dashboard?) -> Unit) {
        db.collection("users").orderBy("lastSeen", Query.Direction.DESCENDING).limit(MAX.toLong()).get()
            .addOnFailureListener { done(null) }
            .addOnSuccessListener { users ->
                db.collection("feedback").orderBy("created", Query.Direction.DESCENDING).limit(MAX.toLong()).get()
                    .addOnFailureListener { done(null) }
                    .addOnSuccessListener { feedback ->
                        done(
                            Dashboard(
                                users.map { Person(it.getString("email").orEmpty(), it.getDate("joined"), it.getDate("lastSeen")) },
                                feedback.map { Note(it.id, it.getString("email").orEmpty(), it.getString("text").orEmpty()) },
                            ),
                        )
                    }
            }
    }

    fun deleteFeedback(id: String, done: () -> Unit) {
        db.collection("feedback").document(id).delete().addOnCompleteListener { done() }
    }
}
