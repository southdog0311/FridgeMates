package tw.fridgemates.app

import com.google.firebase.firestore.FirebaseFirestoreException

internal fun failureMessage(failure: Exception, action: String): String =
    when ((failure as? FirebaseFirestoreException)?.code) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED -> "${action}失敗，請確認帳號權限及資料庫規則。"
        FirebaseFirestoreException.Code.UNAVAILABLE -> "${action}失敗，請確認網路連線後重試。"
        else -> if (failure is IllegalStateException) failure.message ?: "${action}失敗，請重試。"
        else "${action}失敗，請稍後重試。"
    }


