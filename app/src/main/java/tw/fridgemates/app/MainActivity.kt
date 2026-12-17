package tw.fridgemates.app

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier

import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.launch

private const val LOCAL_OWNER = "device"

class FridgeMatesApplication : Application() {
    private val firebase by lazy { FirebaseApp.getApps(this).firstOrNull() }
    val auth by lazy { firebase?.let { FirebaseAuth.getInstance(it) } }
    val firestore by lazy {
        firebase?.let {
            FirebaseFirestore.getInstance(it).apply {
                firestoreSettings = FirebaseFirestoreSettings.Builder(firestoreSettings)
                    .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build())
                    .build()
            }
        }
    }
}

class MainActivity : ComponentActivity() {
    internal val shortcut = mutableStateOf<String?>(null)
    private val demoOpen = mutableStateOf(false)

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        shortcut.value = intent.getStringExtra("shortcut")
        demoOpen.value = intent.action == WIDGET_DEMO_ACTION
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        demoOpen.value = savedInstanceState?.getBoolean("demo") ?: (intent.action == WIDGET_DEMO_ACTION)
        shortcut.value = if (savedInstanceState == null) intent.getStringExtra("shortcut") else savedInstanceState.getString("shortcut")
        enableEdgeToEdge()
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        scheduleReminders(this)
        val database = FoodDatabase.get(this)
        val app = application as FridgeMatesApplication
        val auth = app.auth

        setContent {
            FridgeMatesTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (auth != null) {
                        CloudSession(database, requireNotNull(app.firestore), auth, demoOpen.value,
                            { demoOpen.value = false }) { demoOpen.value = true }
                    } else if (demoOpen.value) {
                        DemoPantry(database) { demoOpen.value = false }
                    } else {
                        val store = remember { FoodStore(database, null, LOCAL_OWNER) }
                        FridgeScreen(store, null, null, openDemo = { demoOpen.value = true })
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("shortcut", shortcut.value)
        outState.putBoolean("demo", demoOpen.value)
        super.onSaveInstanceState(outState)
    }
}

@Composable
private fun CloudSession(database: FoodDatabase, firestore: FirebaseFirestore, auth: FirebaseAuth, inDemo: Boolean, exitDemo: () -> Unit, openDemo: () -> Unit) {
    val repository = remember(auth) { FirebaseAuthRepository(auth) }
    val vm = screenModel<AuthViewModel>("session") { AuthViewModel(repository) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun signOut() {
        scope.launch {
            try { CredentialManager.create(context).clearCredentialState(androidx.credentials.ClearCredentialStateRequest()) }
            catch (_: androidx.credentials.exceptions.ClearCredentialException) { }
            finally { vm.signOut(); widgetPrefs(context).edit().remove("count").remove("expired").remove("lines").remove("updated").remove("owner").apply(); PantryWidget.refresh(context) }
        }
    }
    val account = vm.account
    androidx.compose.runtime.LaunchedEffect(account?.uid) {
        PantryWidget.refresh(context)
        if (PantryWidget.isInstalled(context)) requestWidgetUpdate(context)
    }
    when {
        inDemo -> DemoPantry(database, exitDemo)
        account != null -> key(account.uid) {
            val groups = remember(firestore) { FirestoreGroupRepository(firestore) }
            GroupsScreen(account, groups, { group ->
                FoodStore(database, firestore, account.uid, group.id, group.adminId == account.uid)
            }, ::signOut, openDemo)
        }
        vm.guest -> {
            val store = remember(database) { FoodStore(database, null, LOCAL_OWNER) }
            FridgeScreen(store, null, null, exitGuest = vm::exitGuest, openDemo = openDemo)
        }
        else -> SignInScreen(vm, vm::enterGuest, openDemo)
    }
}

@Composable
private fun SignInScreen(vm: AuthViewModel, onGuest: () -> Unit, openDemo: () -> Unit) {
    val context = LocalContext.current
    val webClientId = remember(context) {
        context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
            .takeIf { it != 0 }?.let(context::getString)?.takeIf(String::isNotBlank)
    }
    fun signInWithGoogle() {
        val clientId = webClientId ?: return
        vm.google {
            val option = GetSignInWithGoogleOption.Builder(clientId).build()
            val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
            val credential = CredentialManager.create(context)
                .getCredential(context = context, request = request).credential
            (credential as? CustomCredential)
                ?.takeIf { it.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL }
                ?.let { GoogleIdTokenCredential.createFrom(it.data).idToken }
                ?: throw IllegalStateException("Google 帳號憑證格式不正確。")
        }
    }

    val reveal = remember { mutableStateOf(false) }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            BrandHeader { ScenePicker(compact = true) }
            OrchardPanel("大家的食物櫃", "冰箱、零食架，一份清單就夠。")

            OutlinedCard(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("登入 FridgeMates", style = MaterialTheme.typography.titleLarge)
                    Text("登入後建立空間，或用邀請碼加入夥伴。", style = MaterialTheme.typography.bodyMedium, color = Muted)
                    OutlinedTextField(
                        vm.email, { vm.email = it }, Modifier.fillMaxWidth(),
                        leadingIcon = { Glyph(R.drawable.ic_mail) },
                        label = { Text("電子郵件") }, singleLine = true, enabled = !vm.busy,
                        shape = MaterialTheme.shapes.small,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                    )
                    OutlinedTextField(
                        vm.password, { vm.password = it }, Modifier.fillMaxWidth(),
                        leadingIcon = { Glyph(R.drawable.ic_lock) },
                        trailingIcon = {
                            IconButton(onClick = { reveal.value = !reveal.value }) {
                                Glyph(if (reveal.value) R.drawable.ic_hidden else R.drawable.ic_eye,
                                    if (reveal.value) "隱藏密碼" else "顯示密碼")
                            }
                        },
                        label = { Text("密碼") }, singleLine = true, enabled = !vm.busy,
                        shape = MaterialTheme.shapes.small,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { focus.clearFocus(); vm.submit(false) }),
                        visualTransformation = if (reveal.value) VisualTransformation.None else PasswordVisualTransformation(),
                    )
                    vm.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    Button(onClick = { vm.submit(false) }, enabled = !vm.busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = MaterialTheme.shapes.small) {
                        Text(if (vm.busy) "處理中…" else "登入")
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center) {
                        Text("還沒有帳號？", color = Muted, style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { vm.submit(true) }, enabled = !vm.busy) { Text("建立帳號") }
                    }
                    if (webClientId != null) OutlinedButton(onClick = ::signInWithGoogle, enabled = !vm.busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = MaterialTheme.shapes.small) {
                        Text("使用 Google 帳號登入")
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onGuest, enabled = !vm.busy) { Text("先用訪客模式") }
                    Text("·", color = Muted)
                    TextButton(onClick = openDemo, enabled = !vm.busy) { Text("先體驗看看", color = Muted) }
                }
                Text("訪客清單只存於本機，登入才能與夥伴共用。",
                    style = MaterialTheme.typography.bodySmall, color = Muted)
            }
        }
    }
}



