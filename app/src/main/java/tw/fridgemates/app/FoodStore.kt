package tw.fridgemates.app

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.gson.Gson
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.ZoneId

@Entity(tableName = "foods", primaryKeys = ["scope", "id"])
data class Food(
    val scope: String,
    val id: String,
    val ownerId: String,
    val name: String,
    val ownerName: String,
    val location: String,
    val expiryDay: Long,
    val shared: Boolean,
    @ColumnInfo(defaultValue = "1") val quantity: Int = 1,
    @ColumnInfo(defaultValue = "''") val photo: String = "",
    @ColumnInfo(defaultValue = "'active'") val state: String = "active",
    @ColumnInfo(defaultValue = "'[]'") val historyJson: String = "[]",
    @ColumnInfo(defaultValue = "''") val tag: String = "",
    @ColumnInfo(defaultValue = "0") val trashed: Boolean = false,
    @ColumnInfo(defaultValue = "0") val createdAt: Long = 0,
    @ColumnInfo(defaultValue = "0") val editedAt: Long = 0,
)

data class FoodEvent(
    val operationId: String,
    val actorId: String,
    val actorName: String,
    val kind: String,
    val quantity: Int,
    val atMillis: Long,
) {
    fun asMap(): Map<String, Any> = mapOf(
        "operationId" to operationId, "actorId" to actorId, "actorName" to actorName,
        "kind" to kind, "quantity" to quantity, "atMillis" to atMillis,
    )
}

internal val historyGson = Gson()
fun Food.events(): List<FoodEvent> =
    historyGson.fromJson(historyJson, Array<FoodEvent>::class.java).toList()

enum class FoodAction(val label: String) {
    TAKE("取用一份"), EAT("全部吃完"), DISCARD("丟棄剩餘"),
}

const val NO_DATE = 2932896L
enum class Freshness(val label: String) {
    EXPIRED("已過期"), SOON("即將過期"), NORMAL("正常"),
}

fun freshness(expiryDay: Long, today: LocalDate): Freshness = when {
    expiryDay < today.toEpochDay() -> Freshness.EXPIRED
    expiryDay <= today.toEpochDay() + 3 -> Freshness.SOON
    else -> Freshness.NORMAL
}

fun taipeiToday(): LocalDate = LocalDate.now(ZoneId.of("Asia/Taipei"))

/** Uses the current persisted record, including on transaction retries. */
fun applyFoodAction(
    food: Food,
    action: FoodAction,
    actorId: String,
    actorName: String,
    isAdmin: Boolean,
    operationId: String,
    atMillis: Long,
    today: LocalDate,
): Food {
    val history = food.events()
    if (history.any { it.operationId == operationId && it.actorId == actorId }) return food
    check(food.state == "active" && food.quantity > 0) { "食物已處理完畢，請重新查看清單。" }
    check(!food.trashed)
    val owns = food.ownerId == actorId
    val allowed = when (action) {
        FoodAction.TAKE -> owns || food.shared
        FoodAction.EAT -> owns
        FoodAction.DISCARD -> owns || (isAdmin && food.expiryDay < today.toEpochDay())
    }
    check(allowed) { "你沒有這項操作的權限。" }
    val removed = if (action == FoodAction.TAKE) 1 else food.quantity
    val remaining = food.quantity - removed
    val state = when {
        remaining > 0 -> "active"
        action == FoodAction.DISCARD -> "discarded"
        else -> "eaten"
    }
    val event = FoodEvent(operationId, actorId, actorName.take(80), action.name, removed, atMillis)
    return food.copy(quantity = remaining, state = state, historyJson = historyGson.toJson(history + event))
}

@Dao
interface FoodDao {
    @Query("SELECT * FROM foods WHERE scope = :scope ORDER BY expiryDay, name, id")
    fun observe(scope: String): Flow<List<Food>>

    @Query("SELECT * FROM foods WHERE scope = :scope AND id = :id")
    suspend fun get(scope: String, id: String): Food?

    @Upsert
    suspend fun upsert(foods: List<Food>)

    @Query("DELETE FROM foods WHERE scope = :scope AND id = :id")
    suspend fun delete(scope: String, id: String)

    @Query("DELETE FROM foods WHERE scope = :scope")
    suspend fun clear(scope: String)
}

val FOOD_MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE foods ADD COLUMN quantity INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE foods ADD COLUMN photo TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE foods ADD COLUMN state TEXT NOT NULL DEFAULT 'active'")
        db.execSQL("ALTER TABLE foods ADD COLUMN historyJson TEXT NOT NULL DEFAULT '[]'")
    }
}

val FOOD_MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE foods ADD COLUMN tag TEXT NOT NULL DEFAULT ''")
        for (column in listOf("trashed", "createdAt", "editedAt"))
            db.execSQL("ALTER TABLE foods ADD COLUMN $column INTEGER NOT NULL DEFAULT 0")
    }
}

@Database(entities = [Food::class], version = 3)
abstract class FoodDatabase : RoomDatabase() {
    abstract fun foods(): FoodDao

    companion object {
        @Volatile private var instance: FoodDatabase? = null

        fun get(context: Context): FoodDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, FoodDatabase::class.java, "fridgemates.db"
            ).addMigrations(FOOD_MIGRATION_1_2, FOOD_MIGRATION_2_3).build().also { instance = it }
        }
    }
}

class FoodStore(
    internal val database: FoodDatabase,
    internal val firestore: FirebaseFirestore?,
    override val ownerId: String,
    override val groupId: String = "shared",
    override val isAdmin: Boolean = false,
    localScope: String = "local",
) : FoodRepository {
    internal val scope = if (firestore == null) localScope else "cloud:$ownerId:$groupId"
    internal val collection = firestore?.collection("groups/$groupId/foods")
    internal val dao = database.foods()
    override val foods = dao.observe(scope)

    override fun syncEvents(): Flow<SyncEvent> = callbackFlow {
        val registration = requireNotNull(collection).addSnapshotListener(
            MetadataChanges.INCLUDE
        ) { snapshot, error ->
            when {
                error != null -> close(error)
                snapshot == null -> Unit
                snapshot.metadata.isFromCache -> trySend(SyncEvent.Cached)
                else -> trySend(SyncEvent.Server(snapshot.documents.mapNotNull(::readFood)))
            }
        }
        awaitClose { registration.remove() }
    }

    override suspend fun replaceCache(foods: List<Food>) {
        database.withTransaction {
            dao.clear(scope)
            dao.upsert(foods)
        }
    }

    internal fun mergedFood(input: Food, current: Food?, editing: Boolean): Food {
        require(input.ownerId == ownerId)
        require(input.name.trim().length in 1..80 && input.ownerName.trim().length in 1..60)
        require(input.location.trim().length in 1..80 && input.photo.length <= 80000)
        if (!editing) {
            require(input.quantity in 1..999 && input.state == "active" && input.events().isEmpty())
            check(current == null || current.copy(scope = "", createdAt = 0) == input.copy(scope = "", createdAt = 0)) {
                "這筆紀錄已存在，請重新查看清單。"
            }
            return current ?: input.copy(scope = scope, createdAt = System.currentTimeMillis())
        }
        check(current != null && current.ownerId == ownerId && current.state == "active" && !current.trashed) {
            "食物已刪除或處理完畢。"
        }
        // Preserve stock and history if another member took food while the editor was open.
        return current.copy(
            name = input.name, ownerName = input.ownerName, location = input.location,
            expiryDay = input.expiryDay, shared = input.shared, photo = input.photo, tag = input.tag, editedAt = System.currentTimeMillis(),
        )
    }

    override suspend fun save(food: Food, editing: Boolean) {
        val document = collection?.document(food.id)
        if (document == null) {
            database.withTransaction {
                dao.upsert(listOf(mergedFood(food, dao.get(scope, food.id), editing)))
            }
            return
        }
        requireNotNull(firestore).runTransaction { transaction ->
            val current = readFood(transaction.get(document))
            transaction.set(document, mergedFood(food, current, editing).cloudFields())
            Unit
        }.await()
    }

    override suspend fun act(food: Food, action: FoodAction, actorName: String, operationId: String) {
        val document = collection?.document(food.id)
        fun change(current: Food): Food = applyFoodAction(
            current, action, ownerId, actorName, isAdmin, operationId,
            System.currentTimeMillis(), taipeiToday(),
        )
        if (document == null) {
            database.withTransaction {
                val current = checkNotNull(dao.get(scope, food.id)) { "食物已刪除。" }
                dao.upsert(listOf(change(current)))
            }
            return
        }
        requireNotNull(firestore).runTransaction { transaction ->
            val current = checkNotNull(readFood(transaction.get(document))) { "食物已刪除。" }
            val changed = change(current)
            if (changed != current) {
                transaction.update(document, mapOf(
                    "quantity" to changed.quantity,
                    "state" to changed.state,
                    "history" to changed.events().map(FoodEvent::asMap),
                ))
            }
            Unit
        }.await()
    }

    override suspend fun delete(food: Food) {
        fun allowed(current: Food) = current.ownerId == ownerId ||
            (isAdmin && current.expiryDay < taipeiToday().toEpochDay())
        val document = collection?.document(food.id)
        if (document == null) {
            database.withTransaction {
                dao.get(scope, food.id)?.let { check(allowed(it)) }
                dao.delete(scope, food.id)
            }
            return
        }
        requireNotNull(firestore).runTransaction { transaction ->
            val current = readFood(transaction.get(document))
            if (current != null) {
                check(allowed(current))
                transaction.delete(document)
            }
            Unit
        }.await()
    }

    internal fun readFood(document: DocumentSnapshot): Food? {
        val fields = document.data ?: return null
        val expiry = (fields["expiryDay"] as? Long)?.takeIf { it in -719162L..2932896L } ?: return null
        return Food(
            scope = scope,
            id = document.id,
            ownerId = fields["ownerId"] as? String ?: return null,
            name = fields["name"] as? String ?: return null,
            ownerName = fields["ownerName"] as? String ?: return null,
            location = fields["location"] as? String ?: return null,
            expiryDay = expiry,
            shared = fields["shared"] as? Boolean ?: return null,
            quantity = (fields["quantity"] as? Long ?: 1L).toInt(),
            photo = fields["photo"] as? String ?: "",
            state = fields["state"] as? String ?: "active",
            tag = fields["tag"] as? String ?: "",
            trashed = fields["trashed"] == true,
            createdAt = fields["createdAt"] as? Long ?: 0,
            editedAt = fields["editedAt"] as? Long ?: 0,
            historyJson = historyGson.toJson(fields["history"] ?: emptyList<Any>()),
        )
    }
}

internal fun Food.cloudFields(): Map<String, Any> = mapOf(
    "ownerId" to ownerId, "name" to name, "ownerName" to ownerName, "location" to location,
    "expiryDay" to expiryDay, "shared" to shared, "quantity" to quantity,
    "tag" to tag, "trashed" to trashed, "createdAt" to createdAt, "editedAt" to editedAt,
    "photo" to photo, "state" to state, "history" to events().map(FoodEvent::asMap),
)

sealed interface SyncEvent {
    data object Cached : SyncEvent
    data class Server(val foods: List<Food>) : SyncEvent
}
