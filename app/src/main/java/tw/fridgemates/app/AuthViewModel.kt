package tw.fridgemates.app

import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuthException
import androidx.credentials.exceptions.GetCredentialCancellationException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class AuthViewModel(private val repository: AuthRepository) : ViewModel() {
    var account by mutableStateOf(repository.currentAccount)
        private set
    var guest by mutableStateOf(false)
        private set
    var email by mutableStateOf("")
    var password by mutableStateOf("")
    var error by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    init { viewModelScope.launch { repository.accounts.collect {
        account = it
        if (it != null) { guest = false; password = "" }
    } } }
    fun enterGuest() { if (!busy) guest = true }
    fun exitGuest() { guest = false }
    fun signOut() { repository.signOut(); password = ""; error = null; guest = false }
    fun submit(register: Boolean) {
        if (busy) return
        val address = email.trim()
        if (address.isEmpty() || password.isEmpty()) {
            error = "請輸入電子郵件與密碼。"
            return
        }
        if (register && password.length < 6) {
            error = "註冊密碼至少需要 6 個字元。"
            return
        }
        busy = true
        error = null
        viewModelScope.launch {
            try {
                repository.signIn(address, password, register)
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                error = when ((failure as? FirebaseAuthException)?.errorCode) {
                    "ERROR_INVALID_EMAIL" -> "電子郵件格式不正確。"
                    "ERROR_EMAIL_ALREADY_IN_USE" -> "這個電子郵件已註冊。"
                    "ERROR_WEAK_PASSWORD" -> "密碼不符合註冊要求。"
                    else -> if (register) "註冊失敗，請確認資料與網路連線。"
                    else "登入失敗，請確認帳密與網路連線。"
                }
            } finally {
                busy = false
            }
        }
    }


    fun google(fetchToken: suspend () -> String) {
        if (busy) return
        busy = true; error = null
        viewModelScope.launch {
            try { repository.google(fetchToken()) }
            catch (_: GetCredentialCancellationException) { }
            catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                error = when ((failure as? FirebaseAuthException)?.errorCode) {
                    "ERROR_OPERATION_NOT_ALLOWED" -> "請先在 Firebase 啟用 Google 登入。"
                    "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" -> "此電子郵件已有其他登入方式，請先使用原方式登入。"
                    else -> "Google 登入失敗，請確認網路、Firebase 設定及裝置上的 Google 帳號。"
                }
            } finally { busy = false }
        }
    }
}
