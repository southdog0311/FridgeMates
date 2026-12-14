package tw.fridgemates.app

import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import java.time.LocalDate
import java.util.UUID

class FridgeViewModel(private val repository: FoodRepository, val cloud: Boolean) : ViewModel() {
    val ownerId get() = repository.ownerId
    val isAdmin get() = repository.isAdmin
    var foods by mutableStateOf<List<Food>?>(null)
        private set
    var syncStatus by mutableStateOf("連線中…")
        private set
    var retryAvailable by mutableStateOf(false)
        private set
    var sharedOnly by mutableStateOf(false)
    var mineOnly by mutableStateOf(false)
    var historyTab by mutableStateOf(false)
    var query by mutableStateOf("")
    var filter by mutableStateOf(FoodFilter.ALL)
    var location by mutableStateOf("")
    var today by mutableStateOf(LocalDate.now())
        private set
    var formId by mutableStateOf<String?>(null)
    var editing by mutableStateOf(false)
        private set
    var targetId by mutableStateOf<String?>(null)
    var actionName by mutableStateOf("")
        private set
    var operationId by mutableStateOf("")
        private set
    var eventFoodId by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private var syncJob: Job? = null
    init {
        viewModelScope.launch { repository.foods.collect { foods = it } }
        viewModelScope.launch {
            while (isActive) { today = LocalDate.now(); delay(15_000) }
        }
        retrySync()
    }
    fun retrySync() {
        if (!cloud) return
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            retryAvailable = false
            syncStatus = "連線中…"
            try {
                repository.syncEvents().collect { event ->
                    syncStatus = when (event) {
                        SyncEvent.Cached -> "等待同步，顯示上次儲存的資料"
                        is SyncEvent.Server -> { repository.replaceCache(event.foods); "已同步" }
                    }
                }
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                syncStatus = failureMessage(failure, "同步")
                retryAvailable = true
            }
        }
    }
    private fun changeFood(action: String, operation: suspend () -> Unit, onSuccess: () -> Unit) {
        if (busy) return
        busy = true
        error = null
        viewModelScope.launch {
            try { operation(); onSuccess() }
            catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                error = failureMessage(failure, action)
            } finally { busy = false }
        }
    }
    fun requestAction(food: Food, action: String) {
        error = null
        targetId = food.id
        actionName = action
        operationId = UUID.randomUUID().toString()
    }
    fun newFood() { template = null; error = null; editing = false; formId = UUID.randomUUID().toString() }
    fun edit(food: Food) { template = null; error = null; editing = true; formId = food.id }
    fun save(food: Food, onSaved: () -> Unit = {}) {
        val edit = editing
        changeFood("儲存", { repository.save(food, edit) }, { formId = null; notice = "已儲存"; onSaved(); if (!edit) resetFilters() })
    }
    fun confirmAction(email: String?) {
        val food = all.firstOrNull { it.id == targetId } ?: return
        val action = FoodAction.entries.firstOrNull { it.name == actionName }
        val id = operationId
        changeFood(action?.label ?: "移至回收桶", {
            if (action == null && repository is FoodStore) repository.trash(food, true)
            else if (action == null) repository.delete(food)
            else repository.act(food, action, email ?: food.ownerName, id)
        }, { targetId = null; notice = if (action == null) "已移至回收桶" else "已記錄，可在動態復原" })
    }
    val all get() = foods.orEmpty().filterNot { it.trashed }
    val trash get() = foods.orEmpty().filter { it.trashed }
    var template by mutableStateOf<Food?>(null)
    var notice by mutableStateOf("")
    fun duplicate(food: Food) { newFood(); template = food }
    fun manage(action: String, block: suspend () -> Unit) {
        error = null
        changeFood(action, block) { notice = action + "完成" }
    }
    fun dismissError() { error = null }
    val active get() = all.filter { it.state == "active" }
    val events get() = all.flatMap { food -> food.events().map { food to it } }.sortedByDescending { it.second.atMillis }
    val hasFilters get() = query.isNotBlank() || mineOnly ||
        (!historyTab && (sharedOnly || filter != FoodFilter.ALL || location.isNotEmpty()))

    fun resetFilters() {
        query = ""
        mineOnly = false
        if (!historyTab) {
            sharedOnly = false
            filter = FoodFilter.ALL
            location = ""
        }
    }

    fun selectInventory(target: FoodFilter) {
        resetFilters()
        filter = target
    }

    val shown get() = filterFoods(all, query, filter, location, mineOnly, ownerId, today)
        .filter { !sharedOnly || it.shared }
        .sortedBy { it.expiryDay }
    val historyFoods get() = all.filter { food ->
        food.events().isNotEmpty() && (!mineOnly || food.ownerId == ownerId) &&
            listOf(food.name, food.ownerName, food.location).any { it.contains(query.trim(), true) }
    }.sortedByDescending { it.events().last().atMillis }
    fun canManage(food: Food) = food.ownerId == ownerId || (isAdmin && food.expiryDay < taipeiToday().toEpochDay())
}
