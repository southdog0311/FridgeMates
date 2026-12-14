package tw.fridgemates.app

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel

/** Owns screen stores across rotation; removing a screen clears its jobs and listeners. */
class ScreenModelRegistry : ViewModel() {
    private val stores = mutableMapOf<String, ViewModelStore>()
    fun store(key: String) = stores.getOrPut(key) { ViewModelStore() }
    fun remove(key: String) { stores.remove(key)?.clear() }
    override fun onCleared() { stores.values.forEach { it.clear() }; stores.clear() }
}
private fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}
@Composable
inline fun <reified T : ViewModel> screenModel(key: String, noinline create: () -> T): T {
    val registry: ScreenModelRegistry = viewModel()
    val activity = LocalContext.current.let { context -> findActivity(context) }
    val owner = remember(registry, key) { object : ViewModelStoreOwner {
        override val viewModelStore = registry.store(key)
    } }
    DisposableEffect(registry, key) {
        onDispose { if (activity?.isChangingConfigurations != true) registry.remove(key) }
    }
    return viewModel(viewModelStoreOwner = owner, factory = object : ViewModelProvider.Factory {
        override fun <V : ViewModel> create(modelClass: Class<V>): V {
            @Suppress("UNCHECKED_CAST") return create() as V
        }
    })
}
@PublishedApi internal fun findActivity(context: Context): Activity? = context.activity()
