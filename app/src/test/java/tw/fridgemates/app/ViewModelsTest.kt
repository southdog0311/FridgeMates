package tw.fridgemates.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelsTest {
    private val dispatcher = StandardTestDispatcher()
    private val stores = mutableListOf<ViewModelStore>()
    @Before fun setup() { Dispatchers.setMain(dispatcher) }
    @After fun cleanup() { stores.forEach { it.clear() }; Dispatchers.resetMain() }
    private inline fun <reified T : ViewModel> model(crossinline build: () -> T): T {
        val store = ViewModelStore().also { stores.add(it) }
        return ViewModelProvider(store, object : ViewModelProvider.Factory {
            override fun <V : ViewModel> create(modelClass: Class<V>): V {
                @Suppress("UNCHECKED_CAST") return build() as V
            }
        })[T::class.java]
    }
    private fun modelTest(block: suspend TestScope.() -> Unit) = runTest(dispatcher) {
        try { block() } finally { stores.forEach { it.clear() }; runCurrent() }
    }
    private fun food(id: String = "food") = Food("local", id, "owner", "Milk", "Sam", "Shelf",
        LocalDate.now().plusDays(2).toEpochDay(), false, 3)

    @Test fun formRejectsImpossibleDateAndKeepsValidDraft() {
        val vm = FoodFormViewModel("id", null, "owner")
        vm.name = " Milk "; vm.ownerName = "Sam"; vm.location = "Shelf"
        vm.expiry = "2026-02-30"
        assertNull(vm.validatedFood())
        assertNotNull(vm.validation)
        vm.expiry = "2028-02-29"
        assertEquals("Milk", vm.validatedFood()?.name)
        assertNull(vm.validation)
    }
    @Test fun saveFailureKeepsDialogAndRetryClosesIt() = modelTest {
        val repo = FakeFoods()
        val vm = model { FridgeViewModel(repo, false) }
        runCurrent()
        vm.newFood()
        val id = vm.formId
        repo.failSave = true
        vm.save(food()); vm.save(food())
        assertTrue(vm.busy)
        runCurrent()
        assertEquals(1, repo.saves)
        assertEquals(id, vm.formId)
        assertFalse(vm.busy)
        assertNotNull(vm.error)
        repo.failSave = false
        vm.save(food()); runCurrent()
        assertNull(vm.formId)
        assertNull(vm.error)
    }
    @Test fun confirmationUsesLatestFoodAndStableOperationId() = modelTest {
        val repo = FakeFoods()
        val vm = model { FridgeViewModel(repo, false) }
        repo.rows.value = listOf(food())
        runCurrent()
        vm.requestAction(food(), "TAKE")
        val operation = vm.operationId
        repo.rows.value = listOf(food().copy(quantity = 2))
        runCurrent()
        vm.confirmAction(null); vm.confirmAction(null); runCurrent()
        assertEquals(1, repo.actions)
        assertEquals(2, repo.actionFood?.quantity)
        assertEquals(operation, repo.operation)
        assertNull(vm.targetId)
    }
    @Test fun retryReplacesSyncListenerAndClearingStopsIt() = modelTest {
        val repo = FakeFoods()
        val vm = model { FridgeViewModel(repo, true) }
        runCurrent(); assertEquals(1, repo.listeners)
        vm.retrySync(); runCurrent(); assertEquals(1, repo.listeners)
        stores.last().clear(); runCurrent(); assertEquals(0, repo.listeners)
    }
    @Test fun groupsValidateInputAndReleaseSubscription() = modelTest {
        val repo = FakeGroups()
        val vm = model { GroupsViewModel(repo, Account("owner", null)) }
        runCurrent()
        vm.code = "bad"; vm.join(); runCurrent(); assertEquals(0, repo.joins)
        vm.code = "a".repeat(32); vm.join(); vm.join(); runCurrent()
        assertEquals(1, repo.joins)
        assertEquals("a".repeat(32), vm.selected)
        vm.scan("invalid")
        assertNotNull(vm.error)
        stores.last().clear(); runCurrent(); assertEquals(0, repo.listeners)
    }
    @Test fun authFailureCanRetryAndSuccessfulLoginExitsGuest() = modelTest {
        val repo = FakeAuth()
        val vm = model { AuthViewModel(repo) }
        runCurrent()
        vm.enterGuest(); assertTrue(vm.guest)
        vm.email = "sam@example.com"; vm.password = "secret"
        repo.fail = true; vm.submit(false); runCurrent()
        assertFalse(vm.busy); assertNotNull(vm.error)
        repo.fail = false; vm.submit(false); runCurrent()
        assertEquals("owner", vm.account?.uid)
        assertFalse(vm.guest); assertEquals("", vm.password)
        vm.signOut(); runCurrent(); assertNull(vm.account)
    }

    private class FakeAuth : AuthRepository {
        val state = MutableStateFlow<Account?>(null)
        override val accounts = state
        override val currentAccount get() = state.value
        var fail = false
        override suspend fun signIn(email: String, password: String, register: Boolean) {
            if (fail) error("offline")
            state.value = Account("owner", email)
        }
        override suspend fun google(token: String) { state.value = Account("owner", null) }
        override fun signOut() { state.value = null }
    }
    private class FakeGroups : GroupRepository {
        var joins = 0
        var listeners = 0
        override fun observe(uid: String) = flow<List<FridgeGroup>> {
            listeners++
            try { emit(emptyList()); awaitCancellation() } finally { listeners-- }
        }
        override suspend fun create(name: String, uid: String) = "new"
        override suspend fun join(code: String, uid: String) { joins++ }
    }
    @Test fun summaryOpensWholeInventoryAndOrdersByExpiry() = modelTest {
        val repo = FakeFoods()
        val vm = model { FridgeViewModel(repo, false) }
        val today = vm.today.toEpochDay()
        repo.rows.value = listOf(4, 3, 0, -1).map { offset ->
            food(offset.toString()).copy(expiryDay = today + offset)
        } + food("eaten").copy(state = "eaten")
        runCurrent()
        vm.location = "other"
        vm.query = "no match"
        vm.mineOnly = true
        vm.selectInventory(FoodFilter.SOON)
        assertEquals(listOf("0", "3"), vm.shown.map { it.id })
        assertFalse(vm.mineOnly)
        vm.selectInventory(FoodFilter.EXPIRED)
        assertEquals(listOf("-1"), vm.shown.map { it.id })
        vm.resetFilters()
        assertFalse(vm.hasFilters)
        assertEquals(listOf("-1", "0", "3", "4"), vm.shown.map { it.id })
    }

    @Test fun expiryLabelsUseCalendarDays() {
        val date = LocalDate.of(2028, 2, 29)
        val day = date.toEpochDay()
        assertEquals("已過期 1 天", expirySummary(day - 1, date))
        assertEquals("今天到期", expirySummary(day, date))
        assertEquals("明天到期", expirySummary(day + 1, date))
        assertEquals("剩 3 天", expirySummary(day + 3, date))
    }

    @Test fun sharedInventoryCombinesPlaceExpiryAndOwner() = modelTest {
        val repo = FakeFoods()
        val vm = model { FridgeViewModel(repo, true) }
        repo.rows.value = listOf(
            food("mine").copy(shared = true, location = "食物櫃"),
            food("other").copy(ownerId = "member", shared = true, location = "食物櫃"),
            food("personal").copy(ownerId = "member", shared = false, location = "食物櫃"),
            food("chilled").copy(shared = true, location = "冷藏")
        )
        runCurrent()
        vm.sharedOnly = true
        vm.filter = FoodFilter.SOON
        vm.location = "食物櫃"
        assertEquals(setOf("mine", "other"), vm.shown.map { it.id }.toSet())
        vm.mineOnly = true
        assertEquals("mine", vm.shown.single().id)
        vm.resetFilters()
        assertFalse(vm.sharedOnly)
        assertEquals(4, vm.shown.size)
    }

    private class FakeFoods : FoodRepository {
        override val ownerId = "owner"
        override val groupId = "local"
        override val isAdmin = false
        val rows = MutableStateFlow<List<Food>>(emptyList())
        override val foods = rows
        var failSave = false
        var saves = 0
        var actions = 0
        var listeners = 0
        var actionFood: Food? = null
        var operation = ""
        override fun syncEvents() = flow<SyncEvent> {
            listeners++
            try { emit(SyncEvent.Server(rows.value)); awaitCancellation() } finally { listeners-- }
        }
        override suspend fun replaceCache(foods: List<Food>) { rows.value = foods }
        override suspend fun save(food: Food, editing: Boolean) { saves++; if (failSave) error("offline") }
        override suspend fun act(food: Food, action: FoodAction, actorName: String, operationId: String) {
            actions++; actionFood = food; operation = operationId
        }
        override suspend fun delete(food: Food) { rows.value = emptyList() }
    }
}
