package tw.fridgemates.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class CloudSyncTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun twoAccountsSyncAndRespectTakePermissions() = runBlocking {
        val host = InstrumentationRegistry.getArguments().getString("firebaseEmulatorHost")
        assumeTrue("Provide firebaseEmulatorHost to use local emulators", !host.isNullOrBlank())
        val emulatorHost = checkNotNull(host)
        val options = FirebaseOptions.Builder()
            .setApplicationId("1:12345:android:12345")
            .setProjectId("demo-fridgemates")
            .setApiKey("test-emulator-key")
            .build()
        val ownerApp = FirebaseApp.initializeApp(context, options, "owner-" + UUID.randomUUID())
        val memberApp = FirebaseApp.initializeApp(context, options, "member-" + UUID.randomUUID())
        val ownerCloud = FirebaseFirestore.getInstance(ownerApp).apply { useEmulator(emulatorHost, 8089) }
        val memberCloud = FirebaseFirestore.getInstance(memberApp).apply { useEmulator(emulatorHost, 8089) }
        val ownerDb = Room.inMemoryDatabaseBuilder(context, FoodDatabase::class.java).build()
        val memberDb = Room.inMemoryDatabaseBuilder(context, FoodDatabase::class.java).build()
        try {
            withTimeout(45000) {
                suspend fun login(app: FirebaseApp): String {
                    val auth = FirebaseAuth.getInstance(app).apply { useEmulator(emulatorHost, 9099) }
                    return checkNotNull(auth.createUserWithEmailAndPassword(
                        UUID.randomUUID().toString() + "@example.test", "LocalPantryTest56").await().user).uid
                }
                val owner = login(ownerApp)
                val member = login(memberApp)
                val groups = FirestoreGroupRepository(ownerCloud)
                val groupId = groups.create("Shared Pantry QA", owner)
                val group = groups.observe(owner).first { rows -> rows.any { it.id == groupId } }.single { it.id == groupId }
                val memberGroups = FirestoreGroupRepository(memberCloud)
                memberGroups.join(group.code, member)
                assertTrue(memberGroups.observe(member).first { rows -> rows.any { it.id == groupId } }
                    .single { it.id == groupId }.members.containsAll(listOf(owner, member)))
                val ownerStore = FoodStore(ownerDb, ownerCloud, owner, groupId, true)
                val memberStore = FoodStore(memberDb, memberCloud, member, groupId)
                val shared = Food("", "shared", owner, "Milk", "Owner", "Shelf", taipeiToday().toEpochDay(), true, quantity = 2)
                ownerStore.save(shared.copy(id = "private", shared = false), false)
                ownerStore.save(shared, false)
                val snapshot = memberStore.syncEvents().filterIsInstance<SyncEvent.Server>()
                    .first { it.foods.size == 2 }
                memberStore.replaceCache(snapshot.foods)
                assertEquals(2, memberStore.foods.first().size)
                val personal = snapshot.foods.single { it.id == "private" }
                assertFalse(runCatching {
                    memberStore.act(personal, FoodAction.TAKE, "Member", UUID.randomUUID().toString())
                }.isSuccess)
                memberStore.act(shared, FoodAction.TAKE, "Member", UUID.randomUUID().toString())
                val observed = ownerStore.syncEvents().filterIsInstance<SyncEvent.Server>()
                    .first { it.foods.any { food -> food.id == shared.id && food.quantity == 1 } }
                val updated = observed.foods.single { it.id == shared.id }
                assertEquals(member, updated.events().single().actorId)
                memberStore.undo(updated, updated.events().single().operationId)
                val restored = ownerStore.syncEvents().filterIsInstance<SyncEvent.Server>()
                    .first { it.foods.any { food -> food.id == shared.id && food.quantity == 2 } }
                val current = restored.foods.single { it.id == shared.id }
                assertEquals(listOf("TAKE", "UNDO"), current.events().map { it.kind })
                val board = SpaceBoard(context, ownerStore)
                board.decide(current)
                assertTrue(runCatching {
                    memberStore.act(current, FoodAction.TAKE, "Member", UUID.randomUUID().toString())
                }.isFailure)
                val item = shared.copy(id = "askme", shared = false, tag = "ASK")
                ownerStore.save(item, false)
                val ask = Entry("ask_test", "ask", item.id, "please", member, System.currentTimeMillis())
                SpaceBoard(context, memberStore).put("ask", item.id, ask.value, ask.id, ask.at)
                board.decide(item, ask, true)
                assertTrue(runCatching { board.decide(item, ask, true) }.isFailure)
                val after = ownerStore.syncEvents().filterIsInstance<SyncEvent.Server>()
                    .first { it.foods.any { f -> f.id == item.id && f.quantity == 1 } }
                assertFalse(after.foods.single { it.id == item.id }.shared)
            }
        } finally {
            ownerDb.close()
            memberDb.close()
            ownerCloud.terminate().await()
            memberCloud.terminate().await()
            ownerApp.delete()
            memberApp.delete()
        }
    }
}
