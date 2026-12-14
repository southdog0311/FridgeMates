package tw.fridgemates.app

import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class GroupsViewModel(private val repository: GroupRepository, val account: Account) : ViewModel() {
    var selected by mutableStateOf<String?>(null)
    var groups by mutableStateOf<List<FridgeGroup>>(emptyList())
        private set
    var name by mutableStateOf("")
    var code by mutableStateOf("")
    var error by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    init {
        viewModelScope.launch {
            try { repository.observe(account.uid).collect { groups = it } }
            catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                error = "無法載入共用空間，請確認網路與權限。"
            }
        }
    }
    fun scan(contents: String) {
        val parsed = parseGroupInvite(contents)
        if (parsed == null) error = "這不是有效的 FridgeMates 邀請碼。"
        else { code = parsed; error = null }
    }
    private fun execute(action: suspend () -> Unit) {
        if (busy) return
        busy = true; error = null
        viewModelScope.launch {
            try { action() } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                error = "操作失敗，請確認邀請碼與網路連線。"
            } finally { busy = false }
        }
    }
    fun create() {
        val input = name.trim()
        if (input.length !in 1..60) return
        execute { selected = repository.create(input, account.uid) }
    }
    fun join() {
        val input = code.trim()
        if (!input.matches(Regex("[a-f0-9]{32}([a-f0-9]{32})?"))) return
        execute { repository.join(input, account.uid); selected = input.take(32); code = "" }
    }
}
