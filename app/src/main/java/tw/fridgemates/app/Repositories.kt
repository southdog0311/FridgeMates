package tw.fridgemates.app

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

data class Account(val uid: String, val email: String?)
data class FridgeGroup(val id: String, val name: String, val adminId: String,
    val members: List<String> = emptyList(), val token: String? = null, val until: Long = 0) {
    val code get() = id + token.orEmpty()
}

interface AuthRepository {
    val accounts: kotlinx.coroutines.flow.Flow<Account?>
    val currentAccount: Account?
    suspend fun signIn(email: String, password: String, register: Boolean)
    suspend fun google(token: String)
    fun signOut()
}

class FirebaseAuthRepository(private val auth: FirebaseAuth) : AuthRepository {
    override val accounts = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { source ->
            trySend(source.currentUser?.let { Account(it.uid, it.email) })
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }
    override val currentAccount get() = auth.currentUser?.let { Account(it.uid, it.email) }
    override suspend fun signIn(email: String, password: String, register: Boolean) {
        if (register) auth.createUserWithEmailAndPassword(email, password).await()
        else auth.signInWithEmailAndPassword(email, password).await()
    }
    override suspend fun google(token: String) {
        auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
    }
    override fun signOut() = auth.signOut()
}

interface GroupRepository {
    fun observe(uid: String): kotlinx.coroutines.flow.Flow<List<FridgeGroup>>
    suspend fun create(name: String, uid: String): String
    suspend fun join(code: String, uid: String)
}

class FirestoreGroupRepository(private val firestore: FirebaseFirestore) : GroupRepository {
    override fun observe(uid: String) = callbackFlow {
        val listener = firestore.collection("groups").whereArrayContains("members", uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) close(error)
                else if (snapshot != null) trySend(snapshot.documents.map {
                    FridgeGroup(it.id, it.getString("name").orEmpty(), it.getString("adminId").orEmpty(),
                        (it.get("members") as? List<*>)?.filterIsInstance<String>().orEmpty(),
                        it.getString("invite"), it.getLong("until") ?: 0)
                })
            }
        awaitClose { listener.remove() }
    }
    override suspend fun create(name: String, uid: String): String {
        val id = UUID.randomUUID().toString().replace("-", "")
        firestore.collection("groups").document(id).set(mapOf(
            "name" to name, "adminId" to uid, "members" to listOf(uid),
            "invite" to randomCode(), "until" to System.currentTimeMillis() + 7 * 86400000L)).await()
        return id
    }
    override suspend fun join(code: String, uid: String) {
        require(code.length == 32 || code.length == 64)
        val ref = firestore.collection("groups").document(code.take(32))
        firestore.runBatch {
            if (code.length == 64) it.set(ref.collection("proofs").document(uid), mapOf("token" to code.drop(32)))
            it.update(ref, "members", FieldValue.arrayUnion(uid))
        }.await()
    }
}

interface FoodRepository {
    val ownerId: String
    val groupId: String
    val isAdmin: Boolean
    val foods: kotlinx.coroutines.flow.Flow<List<Food>>
    fun syncEvents(): kotlinx.coroutines.flow.Flow<SyncEvent>
    suspend fun replaceCache(foods: List<Food>)
    suspend fun save(food: Food, editing: Boolean)
    suspend fun act(food: Food, action: FoodAction, actorName: String, operationId: String)
    suspend fun delete(food: Food)
}
