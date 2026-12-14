package tw.fridgemates.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class FoodDatabaseTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun upgradesVersionOneWithoutLosingExistingFood() = runBlocking {
        val name = "migration-${UUID.randomUUID()}.db"
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { old ->
            old.execSQL("CREATE TABLE foods (scope TEXT NOT NULL, id TEXT NOT NULL, ownerId TEXT NOT NULL, name TEXT NOT NULL, ownerName TEXT NOT NULL, location TEXT NOT NULL, expiryDay INTEGER NOT NULL, shared INTEGER NOT NULL, PRIMARY KEY(scope,id))")
            old.execSQL("INSERT INTO foods VALUES ('local','legacy','device','Milk','Owner','Shelf',21000,0)")
            old.version = 1
        }
        val database = Room.databaseBuilder(context, FoodDatabase::class.java, name)
            .addMigrations(FOOD_MIGRATION_1_2, FOOD_MIGRATION_2_3).build()
        try {
            val food = requireNotNull(database.foods().get("local", "legacy"))
            assertEquals("Milk", food.name)
            assertEquals(1, food.quantity)
            assertEquals("", food.photo)
            assertEquals("active", food.state)
            assertTrue(food.events().isEmpty())
        } finally {
            database.close()
            context.deleteDatabase(name)
        }
    }

    @Test fun concurrentTakeCannotOverdrawLastPortion() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(context, FoodDatabase::class.java).build()
        try {
            val store = FoodStore(database, null, "device")
            val food = Food("", "race", "device", "Milk", "Owner", "Shelf", 21000, true)
            store.save(food, false)
            val results = (1..2).map { index ->
                async(Dispatchers.IO) {
                    runCatching { store.act(food, FoodAction.TAKE, "Owner", "take-$index") }.isSuccess
                }
            }.awaitAll()
            assertEquals(1, results.count { it })
            val saved = requireNotNull(database.foods().get("local", "race"))
            assertEquals(0, saved.quantity)
            assertEquals("eaten", saved.state)
            assertEquals(1, saved.events().size)
        } finally { database.close() }
    }

    @Test fun staleEditorPreservesNewerStockAndHistory() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(context, FoodDatabase::class.java).build()
        try {
            val store = FoodStore(database, null, "device")
            val food = Food("", "edit", "device", "Milk", "Owner", "Shelf", 21000, true, quantity = 3)
            store.save(food, false)
            store.act(food, FoodAction.TAKE, "Owner", "take")
            store.save(food.copy(name = "Updated"), true)
            val saved = requireNotNull(database.foods().get("local", "edit"))
            assertEquals("Updated", saved.name)
            assertEquals(2, saved.quantity)
            assertEquals(1, saved.events().size)
        } finally { database.close() }
    }
}

