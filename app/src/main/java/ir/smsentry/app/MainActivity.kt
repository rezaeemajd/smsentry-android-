package ir.smsentry.app

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.app.role.RoleManager
import android.content.ContentResolver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import android.graphics.BitmapFactory
import java.io.File
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.database.ContentObserver
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowCompat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import java.util.Locale

private enum class SmsPage { INBOX, SETTINGS, THREAD, COMPOSE }
private enum class InboxFilter { ALL, PERSONAL, PROMO, PROTECTED }
private enum class SmsThemeMode { LIGHT, BLACK, NAVY, GLASS }
private enum class SmsFontChoice { SYSTEM, CUSTOM }

private data class ContactEntry(val name: String, val number: String)
private data class SimOption(val subscriptionId: Int, val slotIndex: Int, val label: String)
private data class MmsAttachment(val uri: Uri, val mimeType: String, val name: String, val sizeBytes: Long)
private data class ThreadPreview(
    val threadId: Long,
    val sender: String,
    val preview: String,
    val date: Long,
    val count: Int,
    val unread: Boolean,
    val classification: SmsRuleResult
)

class MainActivity : ComponentActivity() {
    private var defaultSmsRole by mutableStateOf(false)
    private val smsChangeVersion = mutableIntStateOf(0)
    private var smsObserver: ContentObserver? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        setContent { SMSentryApp(defaultSmsRole, smsChangeVersion.intValue) }
    }

    override fun onStart() {
        super.onStart()
        if (smsObserver == null) {
            smsObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean, uri: Uri?) {
                    smsChangeVersion.intValue++
                }
            }
            contentResolver.registerContentObserver(Telephony.Sms.CONTENT_URI, true, smsObserver!!)
            contentResolver.registerContentObserver(Telephony.Mms.CONTENT_URI, true, smsObserver!!)
        }
    }

    override fun onStop() {
        smsObserver?.let { contentResolver.unregisterContentObserver(it) }
        smsObserver = null
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        defaultSmsRole = Telephony.Sms.getDefaultSmsPackage(this) == packageName
    }
}

@Composable
private fun SMSentryApp(isDefaultSmsApp: Boolean, smsChangeVersion: Int) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("smsentry", Context.MODE_PRIVATE) }
    var themeMode by remember { mutableStateOf(runCatching { SmsThemeMode.valueOf(prefs.getString("ui_theme", "NAVY")!!) }.getOrDefault(SmsThemeMode.NAVY)) }
    var language by remember { mutableStateOf(prefs.getString("ui_language", "fa") ?: "fa") }
    var fontChoice by remember { mutableStateOf(runCatching { SmsFontChoice.valueOf(prefs.getString("ui_font", "SYSTEM")!!) }.getOrDefault(SmsFontChoice.SYSTEM)) }
    var customFontPath by remember { mutableStateOf(prefs.getString("custom_font_path", "") ?: "") }
    var customFontName by remember { mutableStateOf(prefs.getString("custom_font_name", "") ?: "") }
    var autoCopy by remember { mutableStateOf(prefs.getBoolean("auto_copy_otp", false)) }
    var page by remember { mutableStateOf(SmsPage.INBOX) }
    var selectedThread by remember { mutableStateOf<Long?>(null) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchText by remember { mutableStateOf("") }
    var inboxFilter by remember { mutableStateOf(InboxFilter.ALL) }
    var inbox by remember { mutableStateOf(SmsInboxRepository.latest(context, 5000)) }
    var threadMessages by remember { mutableStateOf(emptyList<InboxSms>()) }
    var draftMessage by remember { mutableStateOf("") }
    var draftRecipients by remember { mutableStateOf(emptyList<String>()) }
    var quarantine by remember { mutableStateOf(QuarantineStore.list(context)) }
    var showMenu by remember { mutableStateOf(false) }
    var showDefaultRoleDialog by remember { mutableStateOf(false) }
    var reapplyBusy by remember { mutableStateOf(false) }
    var reapplySummary by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    val fa = language == "fa"
    val strings = remember(fa) { UiStrings(fa) }
    val colors = smsColorScheme(themeMode)
    val activityWindow = (context as? Activity)?.window
    SideEffect {
        activityWindow?.let { window ->
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
            if (Build.VERSION.SDK_INT >= 29) {
                window.isNavigationBarContrastEnforced = false
                window.isStatusBarContrastEnforced = false
            }
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = themeMode == SmsThemeMode.LIGHT
                isAppearanceLightNavigationBars = themeMode == SmsThemeMode.LIGHT
            }
        }
    }
    val customTypeface = remember(customFontPath) {
        runCatching { if (customFontPath.isNotBlank()) Typeface.createFromFile(customFontPath) else null }.getOrNull()
    }
    val fontFamily = remember(fontChoice, customTypeface) {
        if (fontChoice == SmsFontChoice.CUSTOM && customTypeface != null) androidx.compose.ui.text.font.FontFamily(customTypeface)
        else FontFamily.SansSerif
    }
    val refresh = {
        inbox = SmsInboxRepository.latest(context, 5000)
        quarantine = QuarantineStore.list(context)
    }
    LaunchedEffect(smsChangeVersion) {
        if (smsChangeVersion > 0) {
            refresh()
            selectedThread?.let { threadMessages = SmsInboxRepository.conversation(context, it) }
        }
    }

    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        // onResume refreshes the held SMS role.
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val contactsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) Toast.makeText(context, strings.contactsPermission, Toast.LENGTH_LONG).show()
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val messages = SmsInboxRepository.latest(context, 5000)
                        val quarantined = QuarantineStore.list(context)
                        fun csv(value: String): String = "\"" + value.replace("\"", "\"\"").replace("\r", " ").replace("\n", "\\n") + "\""
                        val output = buildString {
                            appendLine("kind,id,sender,body,timestamp,read,type,reason")
                            messages.forEach { sms ->
                                appendLine(listOf("sms", sms.id.toString(), sms.sender, sms.body, sms.receivedAt.toString(), sms.read.toString(), sms.type.toString(), "").joinToString(",") { csv(it) })
                            }
                            quarantined.forEach { item ->
                                appendLine(listOf("quarantine", item.id, item.sender, item.body, item.receivedAt.toString(), "", "", item.reason).joinToString(",") { csv(it) })
                            }
                        }
                        context.contentResolver.openOutputStream(uri, "wt")?.bufferedWriter(Charsets.UTF_8)?.use { it.write(output) }
                            ?: error("Could not open destination")
                        messages.size + quarantined.size
                    }
                }
                result.onSuccess { count ->
                    Toast.makeText(context, if (fa) "خروجی $count پیام ذخیره شد." else "Exported $count messages.", Toast.LENGTH_LONG).show()
                }.onFailure {
                    Toast.makeText(context, if (fa) "ذخیره خروجی ناموفق بود: ${it.message}" else "Export failed: ${it.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val name = queryDisplayName(context, uri)
                val safeName = name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80).ifBlank { "PersianFont.ttf" }
                require(safeName.endsWith(".ttf", true) || safeName.endsWith(".otf", true)) {
                    "Please choose a .ttf or .otf font file"
                }
                val fontDir = File(context.filesDir, "fonts").apply { mkdirs() }
                val target = File(fontDir, safeName)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                } ?: error("Unable to read font file")
                Typeface.createFromFile(target.absolutePath)
                customFontPath = target.absolutePath
                customFontName = safeName
                fontChoice = SmsFontChoice.CUSTOM
                prefs.edit().putString("custom_font_path", target.absolutePath)
                    .putString("custom_font_name", safeName)
                    .putString("ui_font", SmsFontChoice.CUSTOM.name).apply()
                Toast.makeText(context, strings.fontImported, Toast.LENGTH_LONG).show()
            }.onFailure {
                Toast.makeText(context, "${strings.fontImportFailed}: ${it.message ?: ""}", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun requestDefaultRole() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_SMS) && !roleManager.isRoleHeld(RoleManager.ROLE_SMS)) {
                roleLauncher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_SMS))
            }
        } else {
            val changeDefault = Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT)
                .putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, context.packageName)
            roleLauncher.launch(changeDefault)
        }
    }

    fun openThread(threadId: Long) {
        selectedThread = threadId
        threadMessages = SmsInboxRepository.conversation(context, threadId)
        SmsInboxRepository.markThreadRead(context, threadId)
        refresh()
        page = SmsPage.THREAD
    }

    fun reapply() {
        if (!isDefaultSmsApp) {
            reapplySummary = strings.defaultNeeded
            return
        }
        reapplyBusy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) { SmsInboxRepository.reapplyRules(context) }
            refresh()
            reapplySummary = "${if (fa) result.message else strings.reapplyComplete} • ${if (fa) "قرنطینه: ${result.movedToQuarantine}، خطا: ${result.failed}، باقی‌مانده به‌علت پر بودن قرنطینه: ${result.skippedCapacity}" else "Quarantined: ${result.movedToQuarantine}, failed: ${result.failed}, skipped because quarantine is full: ${result.skippedCapacity}"}"
            reapplyBusy = false
        }
    }

    BackHandler(enabled = page != SmsPage.INBOX || searchOpen) {
        when {
            searchOpen -> { searchOpen = false; searchText = "" }
            page == SmsPage.THREAD -> page = SmsPage.INBOX
            page == SmsPage.COMPOSE -> page = if (selectedThread != null) SmsPage.THREAD else SmsPage.INBOX
            else -> page = SmsPage.INBOX
        }
    }

    CompositionLocalProvider(
        LocalLayoutDirection provides if (fa) LayoutDirection.Rtl else LayoutDirection.Ltr
    ) {
        MaterialTheme(
            colorScheme = colors,
            typography = MaterialTheme.typography.copy(
                headlineLarge = MaterialTheme.typography.headlineLarge.copy(fontFamily = fontFamily, fontWeight = FontWeight.Bold),
                headlineMedium = MaterialTheme.typography.headlineMedium.copy(fontFamily = fontFamily, fontWeight = FontWeight.Bold),
                titleLarge = MaterialTheme.typography.titleLarge.copy(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold),
                titleMedium = MaterialTheme.typography.titleMedium.copy(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold),
                bodyLarge = MaterialTheme.typography.bodyLarge.copy(fontFamily = fontFamily),
                bodyMedium = MaterialTheme.typography.bodyMedium.copy(fontFamily = fontFamily),
                bodySmall = MaterialTheme.typography.bodySmall.copy(fontFamily = fontFamily),
                labelLarge = MaterialTheme.typography.labelLarge.copy(fontFamily = fontFamily),
                labelMedium = MaterialTheme.typography.labelMedium.copy(fontFamily = fontFamily),
                labelSmall = MaterialTheme.typography.labelSmall.copy(fontFamily = fontFamily)
            )
        ) {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(colors.background, if (themeMode == SmsThemeMode.GLASS) Color(0xFF142E50) else colors.background)
                    )
                )
            ) {
                Scaffold(
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    containerColor = if (themeMode == SmsThemeMode.GLASS) Color(0xCC0B1D33) else colors.background,
                    topBar = {
                        SmsTopBar(
                            title = when (page) {
                                SmsPage.INBOX -> strings.appTitle
                                SmsPage.SETTINGS -> strings.settings
                                SmsPage.THREAD -> threadMessages.firstOrNull()?.sender ?: strings.conversation
                                SmsPage.COMPOSE -> strings.newMessage
                            },
                            page = page,
                            searchOpen = searchOpen,
                            searchText = searchText,
                            strings = strings,
                            onBack = {
                                page = when (page) {
                                    SmsPage.THREAD -> SmsPage.INBOX
                                    SmsPage.COMPOSE -> if (selectedThread != null) SmsPage.THREAD else SmsPage.INBOX
                                    else -> SmsPage.INBOX
                                }
                            },
                            onSearch = { searchOpen = !searchOpen; if (!searchOpen) searchText = "" },
                            onSearchText = { searchText = it },
                            onMenu = { showMenu = true },
                            showMenu = showMenu,
                            onMenuDismiss = { showMenu = false },
                            onMenuSettings = { showMenu = false; page = SmsPage.SETTINGS },
                            onMenuSearch = { showMenu = false; searchOpen = true },
                            onMenuRefresh = { showMenu = false; refresh() }
                        )
                    },
                ) { padding ->
                    when (page) {
                        SmsPage.INBOX -> InboxScreen(
                            inbox = inbox,
                            query = searchText,
                            filter = inboxFilter,
                            strings = strings,
                            onFilter = { inboxFilter = it },
                            onOpen = ::openThread,
                            onDeleteThreads = { ids ->
                                if (!isDefaultSmsApp) {
                                    Toast.makeText(context, strings.defaultNeeded, Toast.LENGTH_LONG).show()
                                } else {
                                    val deleted = SmsInboxRepository.deleteThreads(context, ids)
                                    refresh()
                                    Toast.makeText(context, if (fa) "$deleted پیام حذف شد." else "$deleted messages deleted.", Toast.LENGTH_LONG).show()
                                }
                            },
                            onRefresh = refresh,
                            onSetDefault = { showDefaultRoleDialog = true },
                            isDefaultSmsApp = isDefaultSmsApp,
                            modifier = Modifier.padding(padding).windowInsetsPadding(WindowInsets.navigationBars).imePadding()
                        )
                        SmsPage.SETTINGS -> SettingsScreen(
                            strings = strings,
                            themeMode = themeMode,
                            onTheme = {
                                themeMode = it
                                prefs.edit().putString("ui_theme", it.name).apply()
                            },
                            language = language,
                            onLanguage = {
                                language = it
                                prefs.edit().putString("ui_language", it).apply()
                            },
                            fontChoice = fontChoice,
                            customFontName = customFontName,
                            onFont = {
                                fontChoice = it
                                prefs.edit().putString("ui_font", it.name).apply()
                                if (it == SmsFontChoice.CUSTOM && customFontPath.isBlank()) fontPicker.launch(arrayOf("*/*"))
                            },
                            onImportFont = { fontPicker.launch(arrayOf("font/*", "application/octet-stream")) },
                            autoCopy = autoCopy,
                            onAutoCopy = {
                                autoCopy = it
                                prefs.edit().putBoolean("auto_copy_otp", it).apply()
                            },
                            onReapply = ::reapply,
                            reapplyBusy = reapplyBusy,
                            reapplySummary = reapplySummary,
                            quarantine = quarantine,
                            onRestore = { item ->
                                if (SmsInboxRepository.insert(context, item.sender, item.body, item.receivedAt)) {
                                    QuarantineStore.remove(context, item.id)
                                    refresh()
                                } else Toast.makeText(context, strings.restoreNeedsDefault, Toast.LENGTH_LONG).show()
                            },
                            onRemoveQuarantine = { QuarantineStore.remove(context, it.id); refresh() },
                            onRemoveQuarantineMany = { items -> items.forEach { QuarantineStore.remove(context, it.id) }; refresh() },
                            onRestoreQuarantineMany = { items ->
                                var restored = 0
                                items.forEach { item ->
                                    if (SmsInboxRepository.insert(context, item.sender, item.body, item.receivedAt)) {
                                        QuarantineStore.remove(context, item.id)
                                        restored++
                                    }
                                }
                                refresh()
                                Toast.makeText(context, if (fa) "$restored مورد بازیابی شد." else "$restored items restored.", Toast.LENGTH_LONG).show()
                            },
                            onExport = { exportLauncher.launch("SMSentry-messages.csv") },
                            modifier = Modifier.padding(padding).windowInsetsPadding(WindowInsets.navigationBars).imePadding()
                        )
                        SmsPage.THREAD -> ThreadScreen(
                            messages = threadMessages,
                            strings = strings,
                            onReply = { sender -> draftRecipients = listOf(sender); draftMessage = ""; page = SmsPage.COMPOSE },
                            onRetry = { failedMessage ->
                                draftRecipients = listOf(failedMessage.sender)
                                draftMessage = failedMessage.body
                                page = SmsPage.COMPOSE
                            },
                            onForward = { text -> draftMessage = text; page = SmsPage.COMPOSE },
                            onDeleteMessages = { ids ->
                                if (Telephony.Sms.getDefaultSmsPackage(context) != context.packageName) {
                                    Toast.makeText(context, if (fa) "برای حذف پیام‌ها، SMSentry را پیامک پیش‌فرض کنید." else "Set SMSentry as the default SMS app to delete messages.", Toast.LENGTH_LONG).show()
                                } else {
                                    val deleted = SmsInboxRepository.deleteMessages(context, ids)
                                    selectedThread?.let { threadMessages = SmsInboxRepository.conversation(context, it) }
                                    Toast.makeText(context, if (fa) "$deleted پیام حذف شد." else "$deleted messages deleted.", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onRefresh = {
                                selectedThread?.let { threadMessages = SmsInboxRepository.conversation(context, it) }
                            },
                            modifier = Modifier.padding(padding).windowInsetsPadding(WindowInsets.navigationBars).imePadding()
                        )
                        SmsPage.COMPOSE -> ComposeScreen(
                            strings = strings,
                            initialRecipients = draftRecipients.ifEmpty {
                                if (selectedThread != null) threadMessages.firstOrNull { it.type == Telephony.Sms.MESSAGE_TYPE_INBOX }?.sender?.let { listOf(it) } ?: emptyList() else emptyList()
                            },
                            initialBody = draftMessage,
                            onCancel = { page = if (selectedThread != null) SmsPage.THREAD else SmsPage.INBOX },
                            onSent = { recipients, body, isMms ->
                                if (!isMms) SmsInboxRepository.insertSent(context, recipients, body, System.currentTimeMillis())
                                draftRecipients = emptyList()
                                draftMessage = ""
                                refresh()
                                selectedThread = recipients.firstOrNull()?.let { address ->
                                    inbox.firstOrNull { it.sender == address }?.threadId
                                }
                                page = SmsPage.INBOX
                            },
                            modifier = Modifier.padding(padding).windowInsetsPadding(WindowInsets.navigationBars).imePadding()
                        )
                    }
                }

                if (page == SmsPage.INBOX) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars), contentAlignment = Alignment.BottomEnd) {
                        FloatingActionButton(
                            onClick = { selectedThread = null; page = SmsPage.COMPOSE },
                            modifier = Modifier.padding(20.dp),
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary,
                            shape = CircleShape
                        ) {
                            Icon(Icons.Default.Add, contentDescription = strings.newMessage)
                        }
                        }
                    }
                }

                if (showDefaultRoleDialog) {
                    AlertDialog(
                        onDismissRequest = { showDefaultRoleDialog = false },
                        title = { Text(strings.defaultSmsTitle) },
                        text = { Text(strings.defaultSmsWarning) },
                        confirmButton = {
                            TextButton(onClick = { showDefaultRoleDialog = false; requestDefaultRole() }) { Text(strings.continueText) }
                        },
                        dismissButton = {
                            TextButton(onClick = { showDefaultRoleDialog = false }) { Text(strings.cancel) }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SmsTopBar(
    title: String,
    page: SmsPage,
    searchOpen: Boolean,
    searchText: String,
    strings: UiStrings,
    onBack: () -> Unit,
    onSearch: () -> Unit,
    onSearchText: (String) -> Unit,
    onMenu: () -> Unit,
    showMenu: Boolean,
    onMenuDismiss: () -> Unit,
    onMenuSettings: () -> Unit,
    onMenuSearch: () -> Unit,
    onMenuRefresh: () -> Unit
) {
    Surface(
        modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        tonalElevation = 2.dp
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (page != SmsPage.INBOX) {
                    IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = strings.back) }
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                } else if (strings.isPersian) {
                    // In RTL keep the overflow menu and search physically at the top-right.
                    SmsOverflowMenuButton(
                        expanded = showMenu,
                        onOpen = onMenu,
                        onDismiss = onMenuDismiss,
                        onSettings = onMenuSettings,
                        onSearch = onMenuSearch,
                        onRefresh = onMenuRefresh,
                        strings = strings
                    )
                    IconButton(onClick = onSearch) { Icon(Icons.Default.Search, contentDescription = strings.search) }
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Box(
                        Modifier.padding(horizontal = 8.dp).size(40.dp).clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Sms, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                    }
                } else {
                    Box(
                        Modifier.padding(horizontal = 8.dp).size(40.dp).clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Sms, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                    }
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    IconButton(onClick = onSearch) { Icon(Icons.Default.Search, contentDescription = strings.search) }
                    IconButton(onClick = onMenu) { Icon(Icons.Default.MoreVert, contentDescription = strings.more) }
                }
            }
            if (searchOpen && page == SmsPage.INBOX) {
                OutlinedTextField(
                    value = searchText,
                    onValueChange = onSearchText,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    singleLine = true,
                    placeholder = { Text(strings.searchSenderOrMessage) },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    trailingIcon = {
                        if (searchText.isNotEmpty()) IconButton(onClick = { onSearchText("") }) {
                            Icon(Icons.Default.Close, contentDescription = strings.clear)
                        }
                    },
                    shape = RoundedCornerShape(18.dp)
                )
            }
        }
    }
}

@Composable
private fun SmsOverflowMenuButton(
    expanded: Boolean,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    onSettings: () -> Unit,
    onSearch: () -> Unit,
    onRefresh: () -> Unit,
    strings: UiStrings
) {
    Box {
        IconButton(onClick = onOpen) {
            Icon(Icons.Default.MoreVert, contentDescription = strings.more)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
            DropdownMenuItem(
                text = { Text(strings.settings) },
                leadingIcon = { Icon(Icons.Default.Settings, null) },
                onClick = onSettings
            )
            DropdownMenuItem(
                text = { Text(strings.search) },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                onClick = onSearch
            )
            DropdownMenuItem(
                text = { Text(strings.refresh) },
                leadingIcon = { Icon(Icons.Default.Sms, null) },
                onClick = onRefresh
            )
        }
    }
}

@Composable
private fun InboxScreen(
    inbox: List<InboxSms>,
    query: String,
    filter: InboxFilter,
    strings: UiStrings,
    onFilter: (InboxFilter) -> Unit,
    onOpen: (Long) -> Unit,
    onDeleteThreads: (Set<Long>) -> Unit,
    onRefresh: () -> Unit,
    onSetDefault: () -> Unit,
    isDefaultSmsApp: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentRules = SmsRuleStore.rules(context)
    val previews = remember(inbox, currentRules) {
        inbox.groupBy { if (it.threadId > 0) it.threadId else it.id }
            .map { (threadId, messages) ->
                val latest = messages.maxByOrNull { it.receivedAt }!!
                ThreadPreview(
                    threadId = threadId,
                    sender = latest.sender,
                    preview = latest.body,
                    date = latest.receivedAt,
                    count = messages.size,
                    unread = messages.any { !it.read },
                    classification = if (latest.type == Telephony.Sms.MESSAGE_TYPE_SENT) {
                        SmsRuleResult(MessageDecision.ALLOW, "sent message")
                    } else {
                        SmsRuleEngine.classify(latest.sender, latest.body, currentRules)
                    }
                )
            }.sortedByDescending { it.date }
    }
    var selectedThreads by remember { mutableStateOf(setOf<Long>()) }
    var confirmBulkDelete by remember { mutableStateOf(false) }
    val filtered = previews.filter { item ->
        val searchMatch = query.isBlank() ||
            item.sender.contains(query, true) || item.preview.contains(query, true)
        val typeMatch = when (filter) {
            InboxFilter.ALL -> true
            InboxFilter.PERSONAL -> item.classification.decision == MessageDecision.ALLOW
            InboxFilter.PROMO -> item.classification.decision == MessageDecision.BLOCK
            InboxFilter.PROTECTED -> item.classification.decision == MessageDecision.PROTECT
        }
        searchMatch && typeMatch
    }

    Column(modifier.fillMaxSize()) {
        if (!isDefaultSmsApp) {
            Card(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).clickable(onClick = onSetDefault),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(strings.setDefaultSms, fontWeight = FontWeight.SemiBold)
                        Text(strings.defaultSmsNeededForFiltering, style = MaterialTheme.typography.bodySmall)
                    }
                    Text("›", style = MaterialTheme.typography.headlineMedium)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterPill(strings.all, filter == InboxFilter.ALL) { onFilter(InboxFilter.ALL); selectedThreads = emptySet() }
            FilterPill(strings.personal, filter == InboxFilter.PERSONAL) { onFilter(InboxFilter.PERSONAL); selectedThreads = emptySet() }
            FilterPill(strings.promotions, filter == InboxFilter.PROMO) { onFilter(InboxFilter.PROMO); selectedThreads = emptySet() }
            FilterPill(strings.protected, filter == InboxFilter.PROTECTED) { onFilter(InboxFilter.PROTECTED); selectedThreads = emptySet() }
        }
        if (filtered.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextButton(onClick = {
                    selectedThreads = if (selectedThreads.size == filtered.size) emptySet()
                    else filtered.map { it.threadId }.toSet()
                }) { Text(if (selectedThreads.size == filtered.size) strings.clearSelection else strings.selectAll) }
                if (selectedThreads.isNotEmpty()) {
                    Text("${selectedThreads.size}", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { confirmBulkDelete = true }) { Text(strings.deleteSelected) }
                }
            }
        }
        if (confirmBulkDelete) {
            AlertDialog(
                onDismissRequest = { confirmBulkDelete = false },
                title = { Text(strings.deleteSelected) },
                text = { Text(strings.confirmBulkDelete) },
                confirmButton = {
                    TextButton(onClick = {
                        val targets = selectedThreads
                        confirmBulkDelete = false
                        onDeleteThreads(targets)
                        selectedThreads = emptySet()
                    }) { Text(strings.delete) }
                },
                dismissButton = { TextButton(onClick = { confirmBulkDelete = false }) { Text(strings.cancel) } }
            )
        }
        if (filtered.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Default.Sms, null, modifier = Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                    Text(strings.emptyInbox, style = MaterialTheme.typography.titleMedium)
                    Text(strings.emptyInboxHint, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = onRefresh) { Text(strings.refresh) }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filtered, key = { it.threadId }) { item ->
                    val isSelected = item.threadId in selectedThreads
                    ConversationCard(
                        item = item,
                        strings = strings,
                        selected = isSelected,
                        selectionMode = selectedThreads.isNotEmpty(),
                        onToggleSelection = {
                            selectedThreads = if (isSelected) selectedThreads - item.threadId else selectedThreads + item.threadId
                        },
                        onClick = {
                            if (selectedThreads.isNotEmpty()) {
                                selectedThreads = if (isSelected) selectedThreads - item.threadId else selectedThreads + item.threadId
                            } else onOpen(item.threadId)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterPill(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    ) {
        Text(
            text,
            Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelLarge
        )
    }
}

@Composable
private fun ConversationCard(
    item: ThreadPreview,
    strings: UiStrings,
    selected: Boolean,
    selectionMode: Boolean,
    onToggleSelection: () -> Unit,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val avatarColor = colors.primary.copy(alpha = 0.18f)
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surface.copy(alpha = 0.93f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(avatarColor), contentAlignment = Alignment.Center) {
                Text(
                    item.sender.firstOrNull()?.toString() ?: "•",
                    color = colors.primary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 21.sp
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(item.sender, Modifier.weight(1f), fontWeight = if (item.unread) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(formatSmsDate(item.date), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                }
                Text(item.preview.ifBlank { strings.noMessageText }, maxLines = 2, overflow = TextOverflow.Ellipsis, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val label = when (item.classification.decision) {
                        MessageDecision.BLOCK -> strings.promotion
                        MessageDecision.PROTECT -> strings.protectedLabel
                        MessageDecision.ALLOW -> ""
                    }
                    if (label.isNotEmpty()) {
                        Surface(shape = RoundedCornerShape(8.dp), color = colors.secondaryContainer) {
                            Text(label, Modifier.padding(horizontal = 7.dp, vertical = 3.dp), style = MaterialTheme.typography.labelSmall, color = colors.onSecondaryContainer)
                        }
                    }
                    if (item.count > 1) Text("${item.count} ${strings.messages}", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                }
            }
            if (item.unread) {
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(9.dp).clip(CircleShape).background(colors.primary))
            }
            Checkbox(checked = selected, onCheckedChange = { onToggleSelection() })
        }
    }
}


@Composable
private fun MmsPartPreview(part: MmsMediaPart) {
    val context = LocalContext.current
    val isImage = part.mimeType.startsWith("image/")
    var bitmap by remember(part.uri) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var loadFailed by remember(part.uri) { mutableStateOf(false) }

    if (isImage) {
        LaunchedEffect(part.uri) {
            val decoded = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = context.contentResolver
                    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    resolver.openInputStream(part.uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
                    val sample = android.graphics.BitmapFactory.Options().apply {
                        inSampleSize = calculateInSampleSize(bounds, 1200, 1200)
                    }
                    resolver.openInputStream(part.uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, sample) }
                }.getOrNull()
            }
            bitmap = decoded
            loadFailed = decoded == null
        }
        if (bitmap != null) {
            Image(
                bitmap = bitmap!!.asImageBitmap(),
                contentDescription = part.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(part.uri, part.mimeType)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            })
                        }.onFailure {
                            Toast.makeText(context, if (part.name.isNotBlank()) part.name else "MMS", Toast.LENGTH_SHORT).show()
                        }
                    }
            )
        } else {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.AttachFile, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (loadFailed) (if (part.name.isNotBlank()) part.name else "Image attachment") else (if (part.name.isNotBlank()) part.name else "Loading image…"),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    } else {
        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
                .clickable {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(part.uri, part.mimeType)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        })
                    }.onFailure {
                        Toast.makeText(context, if (part.name.isNotBlank()) part.name else part.mimeType, Toast.LENGTH_SHORT).show()
                    }
                }
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.AttachFile, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(part.name.ifBlank { part.mimeType }, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(part.mimeType, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(if (part.mimeType.startsWith("audio/")) "▶" else "↗", style = MaterialTheme.typography.labelMedium)
        }
    }
}

private fun calculateInSampleSize(
    options: android.graphics.BitmapFactory.Options,
    maxWidth: Int,
    maxHeight: Int
): Int {
    var sample = 1
    val width = options.outWidth
    val height = options.outHeight
    if (width <= 0 || height <= 0) return sample
    while (width / sample > maxWidth || height / sample > maxHeight) {
        sample *= 2
    }
    return sample.coerceAtLeast(1)
}

@Composable
private fun ThreadScreen(
    messages: List<InboxSms>,
    strings: UiStrings,
    onReply: (String) -> Unit,
    onRetry: (InboxSms) -> Unit,
    onForward: (String) -> Unit,
    onDeleteMessages: (Set<Long>) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showDeleteConfirmation by remember { mutableStateOf(false) }
    val selectedMessages = messages.filter { it.id in selectedIds }
    val selectedText = selectedMessages.sortedBy { it.receivedAt }.joinToString("\n") { it.body }
    val selectedIncoming = selectedMessages.filter { it.type == Telephony.Sms.MESSAGE_TYPE_INBOX }
    Column(modifier.fillMaxSize()) {
        if (messages.isNotEmpty()) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (selectedIds.isEmpty()) strings.selectMessages else "${selectedIds.size} ${strings.selected}",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.labelLarge
                    )
                    TextButton(
                        onClick = {
                            selectedIds = if (selectedIds.size == messages.size) emptySet()
                            else messages.map { it.id }.toSet()
                        }
                    ) { Text(if (selectedIds.size == messages.size) strings.clearSelection else strings.selectAll) }
                }
                if (selectedIds.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (selectedIncoming.size == 1) {
                            TextButton(onClick = { onReply(selectedIncoming.single().sender); selectedIds = emptySet() }) { Text(strings.reply) }
                        }
                        TextButton(onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("SMSentry", selectedText))
                            Toast.makeText(context, strings.copied, Toast.LENGTH_SHORT).show()
                        }) { Text(strings.copy) }
                        TextButton(onClick = {
                            val intent = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, selectedText) }
                            context.startActivity(Intent.createChooser(intent, strings.share))
                        }) { Text(strings.share) }
                        TextButton(onClick = { onForward(selectedText); selectedIds = emptySet() }) { Text(strings.forward) }
                        TextButton(onClick = { showDeleteConfirmation = true }) { Text(strings.deleteSelected) }
                    }
                }
            }
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages, key = { it.id }) { sms ->
                val sent = sms.type != Telephony.Sms.MESSAGE_TYPE_INBOX
                val failed = sms.type == Telephony.Sms.MESSAGE_TYPE_FAILED
                val selected = sms.id in selectedIds
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = if (sent) Arrangement.End else Arrangement.Start) {
                    Checkbox(checked = selected, onCheckedChange = { checked -> selectedIds = if (checked) selectedIds + sms.id else selectedIds - sms.id })
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (sent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.widthIn(max = 320.dp)
                    ) {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            if (sms.isMms) {
                                Text("MMS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            Text(sms.body, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.clickable { selectedIds = if (selected) selectedIds - sms.id else selectedIds + sms.id })
                            if (sms.hasAttachments && sms.mediaParts.isEmpty()) {
                                Text(if (strings.fa) "پیوست چندرسانه‌ای" else "Multimedia attachment", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            sms.mediaParts.forEach { part ->
                                MmsPartPreview(part)
                            }
                            Text(formatSmsDate(sms.receivedAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            val deliveryLabel = when (sms.type) {
                                Telephony.Sms.MESSAGE_TYPE_SENT -> if (strings.fa) "✓ ارسال‌شده" else "✓ Sent"
                                Telephony.Sms.MESSAGE_TYPE_OUTBOX,
                                Telephony.Sms.MESSAGE_TYPE_QUEUED -> if (strings.fa) "◷ در صف ارسال" else "◷ Queued"
                                Telephony.Sms.MESSAGE_TYPE_FAILED -> if (strings.fa) "⚠ ارسال ناموفق" else "⚠ Failed"
                                else -> ""
                            }
                            if (deliveryLabel.isNotEmpty()) {
                                Text(
                                    deliveryLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (failed) {
                                TextButton(
                                    onClick = { onRetry(sms) },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                                ) {
                                    Text(if (strings.fa) "تلاش مجدد" else "Try again")
                                }
                                if (sms.isMms) {
                                    Text(
                                        if (strings.fa) "برای ارسال دوباره، فایل پیوست را مجدداً انتخاب کنید." else "Select the attachment again before resending.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        if (showDeleteConfirmation) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirmation = false },
                title = { Text(strings.deleteSelected) },
                text = { Text(strings.confirmMessageDelete) },
                confirmButton = {
                    TextButton(onClick = {
                        onDeleteMessages(selectedIds)
                        selectedIds = emptySet()
                        showDeleteConfirmation = false
                    }) { Text(strings.delete) }
                },
                dismissButton = { TextButton(onClick = { showDeleteConfirmation = false }) { Text(strings.cancel) } }
            )
        }
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(strings.replyHint, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                FilledTonalButton(onClick = {
                    messages.firstOrNull { it.type == Telephony.Sms.MESSAGE_TYPE_INBOX }?.sender?.let(onReply)
                }, enabled = messages.any { it.type == Telephony.Sms.MESSAGE_TYPE_INBOX }) { Text(strings.reply) }
            }
        }
    }
}

@Composable
private fun ComposeScreen(
    strings: UiStrings,
    initialRecipients: List<String>,
    initialBody: String,
    onCancel: () -> Unit,
    onSent: (List<String>, String, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var recipientInput by remember { mutableStateOf("") }
    var selectedRecipients by remember { mutableStateOf(initialRecipients.toSet()) }
    var body by remember(initialBody) { mutableStateOf(initialBody) }
    var contactQuery by remember { mutableStateOf("") }
    var contacts by remember { mutableStateOf(emptyList<ContactEntry>()) }
    var showContacts by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var attachments by remember { mutableStateOf(emptyList<MmsAttachment>()) }
    var simOptions by remember { mutableStateOf(emptyList<SimOption>()) }
    var selectedSubscriptionId by remember { mutableIntStateOf(defaultSmsSubscriptionId()) }
    var simMenuExpanded by remember { mutableStateOf(false) }
    val selectedSim = simOptions.firstOrNull { it.subscriptionId == selectedSubscriptionId }
    val simArrowRotation by androidx.compose.animation.core.animateFloatAsState(if (simMenuExpanded) 180f else 0f, label = "simArrow")
    val simButtonScale by androidx.compose.animation.core.animateFloatAsState(if (simMenuExpanded) 1.035f else 1f, label = "simButtonScale")

    fun refreshSimOptions() {
        simOptions = readAvailableSims(context, strings)
        if (simOptions.none { it.subscriptionId == selectedSubscriptionId }) simOptions.firstOrNull()?.let { selectedSubscriptionId = it.subscriptionId }
    }

    fun loadContacts() {
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return
        contacts = readPhoneContacts(context.contentResolver)
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) loadContacts() else Toast.makeText(context, strings.contactsPermission, Toast.LENGTH_LONG).show()
    }
    val phoneStatePermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) { refreshSimOptions(); simMenuExpanded = true }
        else Toast.makeText(context, strings.simPermissionHint, Toast.LENGTH_LONG).show()
    }
    val smsPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            val attached = attachments
            if (attached.isNotEmpty()) sendMmsNow(context, selectedRecipients.toList(), body, attached, selectedSubscriptionId, strings) { recipients, text -> onSent(recipients, text, true) }
            else sendSmsNow(context, selectedRecipients.toList(), body, strings, selectedSubscriptionId) { recipients, text -> onSent(recipients, text, false) }
            sending = false
        } else {
            sending = false
            Toast.makeText(context, strings.smsPermission, Toast.LENGTH_LONG).show()
        }
    }

    val attachmentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            runCatching {
                val additions = uris.map { uri ->
                    val mime = context.contentResolver.getType(uri)?.lowercase(Locale.ROOT).orEmpty()
                    require(mime.startsWith("image/") || mime.startsWith("audio/") || mime.startsWith("video/")) { strings.mmsUnsupportedType }
                    val name = queryDisplayName(context.contentResolver, uri) ?: "attachment"
                    val size = queryDisplaySize(context.contentResolver, uri)
                    require(size <= 5L * 1024L * 1024L) { strings.mmsAttachmentTooLarge }
                    MmsAttachment(uri, mime, name, size)
                }
                val combined = (attachments + additions).distinctBy { it.uri }
                require(combined.size <= 10 && combined.sumOf { it.sizeBytes } <= 5L * 1024L * 1024L) { strings.mmsAttachmentTooLarge }
                attachments = combined
            }.onFailure { Toast.makeText(context, it.message ?: strings.mmsAttachmentFailed, Toast.LENGTH_LONG).show() }
        }
    }

    val matchingContacts = remember(contacts, contactQuery) {
        contacts.filter { it.name.contains(contactQuery, true) || it.number.contains(contactQuery, true) }.take(250)
    }

    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(strings.to, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = {
                        showContacts = true
                        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) loadContacts()
                        else contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                    }) {
                        Icon(Icons.Default.Contacts, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(strings.chooseContacts)
                    }
                }
                OutlinedTextField(
                    value = recipientInput,
                    onValueChange = { recipientInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(strings.numberOrRecipient) },
                    placeholder = { Text(strings.recipientHint) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    trailingIcon = {
                        TextButton(onClick = {
                            val values = recipientInput.split(',', ';', '،').map { it.trim() }.filter { it.isNotBlank() }
                            selectedRecipients = selectedRecipients + values
                            recipientInput = ""
                        }, enabled = recipientInput.isNotBlank()) { Text(strings.add) }
                    }
                )
                if (selectedRecipients.isNotEmpty()) {
                    Text(strings.selectedRecipients + " (${selectedRecipients.size})", style = MaterialTheme.typography.labelLarge)
                    selectedRecipients.toList().forEach { number ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(number, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            IconButton(onClick = { selectedRecipients = selectedRecipients - number }) {
                                Icon(Icons.Default.Close, contentDescription = strings.remove)
                            }
                        }
                    }
                    if (selectedRecipients.size > 1) {
                        Text(strings.groupSmsHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(strings.message, style = MaterialTheme.typography.labelLarge)
            TextButton(onClick = { attachmentPicker.launch(arrayOf("image/*", "audio/*", "video/*")) }) {
                Icon(Icons.Default.AttachFile, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(5.dp))
                Text(strings.addAttachment)
            }
        }
        attachments.forEachIndexed { index, file ->
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.tertiaryContainer) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AttachFile, null)
                    Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                        Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                        Text("${file.mimeType} · ${file.sizeBytes / 1024} KB", style = MaterialTheme.typography.labelSmall)
                    }
                    IconButton(onClick = { attachments = attachments.filterIndexed { i, _ -> i != index } }) { Icon(Icons.Default.Close, contentDescription = strings.remove) }
                }
            }
        }
        OutlinedTextField(
            value = body,
            onValueChange = { body = it },
            modifier = Modifier.fillMaxWidth().weight(1f),
            label = { Text(strings.message) },
            placeholder = { Text(strings.messageHint) },
            shape = RoundedCornerShape(22.dp),
            minLines = 5
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                val simLabel = selectedSim?.label ?: strings.defaultSim
                Surface(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                            context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED
                        ) phoneStatePermissionLauncher.launch(Manifest.permission.READ_PHONE_STATE)
                        else { refreshSimOptions(); simMenuExpanded = true }
                    },
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.height(54.dp).animateContentSize().scale(simButtonScale)
                ) {
                    Row(Modifier.padding(horizontal = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Icon(Icons.Default.SimCard, contentDescription = strings.chooseSim, modifier = Modifier.size(20.dp))
                        Column(Modifier.widthIn(max = 92.dp), verticalArrangement = Arrangement.Center) {
                            Text(strings.simForSend, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            Text(simLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Icon(Icons.Default.ExpandMore, null, modifier = Modifier.size(18.dp).rotate(simArrowRotation))
                    }
                }
                DropdownMenu(expanded = simMenuExpanded, onDismissRequest = { simMenuExpanded = false }) {
                    simOptions.forEach { sim ->
                        DropdownMenuItem(
                            text = { Column { Text(sim.label, fontWeight = FontWeight.SemiBold); Text(strings.simSlot(sim.slotIndex + 1), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } },
                            leadingIcon = { Icon(Icons.Default.SimCard, null) },
                            trailingIcon = { if (sim.subscriptionId == selectedSubscriptionId) Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary) },
                            onClick = { selectedSubscriptionId = sim.subscriptionId; simMenuExpanded = false }
                        )
                    }
                    if (simOptions.isEmpty()) DropdownMenuItem(text = { Text(strings.defaultSim) }, onClick = { selectedSubscriptionId = defaultSmsSubscriptionId(); simMenuExpanded = false })
                }
            }
            Button(
                onClick = {
                    if (selectedRecipients.isEmpty() || (body.isBlank() && attachments.isEmpty())) {
                        Toast.makeText(context, strings.completeMessage, Toast.LENGTH_SHORT).show()
                    } else if (context.checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED) {
                        sending = true
                        val attached = attachments
                        if (attached.isNotEmpty()) {
                            sendMmsNow(context, selectedRecipients.toList(), body, attached, selectedSubscriptionId, strings) { recipients, text -> onSent(recipients, text, true) }
                        } else {
                            sendSmsNow(context, selectedRecipients.toList(), body, strings, selectedSubscriptionId) { recipients, text -> onSent(recipients, text, false) }
                        }
                        sending = false
                    } else {
                        sending = true
                        smsPermissionLauncher.launch(Manifest.permission.SEND_SMS)
                    }
                },
                modifier = Modifier.weight(1f).height(54.dp),
                enabled = !sending
            ) {
                Icon(if (attachments.isNotEmpty()) Icons.Default.AttachFile else Icons.Default.Send, null)
                Spacer(Modifier.width(8.dp))
                Text(if (sending) strings.sending else if (attachments.isNotEmpty()) strings.sendMms else strings.send)
            }
        }
    }

    if (showContacts) {
        Dialog(onDismissRequest = { showContacts = false }) {
            Surface(shape = RoundedCornerShape(26.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth().heightIn(max = 620.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(strings.chooseContacts, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        TextButton(onClick = { showContacts = false }) { Text(strings.done) }
                    }
                    OutlinedTextField(
                        value = contactQuery,
                        onValueChange = { contactQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text(strings.searchContacts) },
                        leadingIcon = { Icon(Icons.Default.Search, null) }
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = { selectedRecipients = selectedRecipients + matchingContacts.map { it.number } }) { Text(strings.selectAll) }
                        TextButton(onClick = { selectedRecipients = emptySet() }) { Text(strings.clearSelection) }
                    }
                    LazyColumn {
                        items(matchingContacts, key = { it.number }) { contact ->
                            val checked = contact.number in selectedRecipients
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    selectedRecipients = if (checked) selectedRecipients - contact.number else selectedRecipients + contact.number
                                }.padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked, onCheckedChange = {
                                    selectedRecipients = if (it) selectedRecipients + contact.number else selectedRecipients - contact.number
                                })
                                Column(Modifier.weight(1f)) {
                                    Text(contact.name, fontWeight = FontWeight.SemiBold)
                                    Text(contact.number, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun queryDisplayName(resolver: ContentResolver, uri: Uri): String? =
    runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull()

private fun queryDisplaySize(resolver: ContentResolver, uri: Uri): Long =
    runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use {
            if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else 0L
        } ?: 0L
    }.getOrDefault(0L)

private fun sendMmsNow(
    context: Context,
    recipients: List<String>,
    body: String,
    attachments: List<MmsAttachment>,
    subscriptionId: Int,
    strings: UiStrings,
    onSent: (List<String>, String) -> Unit
) {
    var savedMessageUri: Uri? = null
    var pduFile: File? = null
    try {
        require(attachments.isNotEmpty()) { strings.mmsAttachmentFailed }
        val parts = mutableListOf<com.google.android.mms.MMSPart>()
        var aggregateBytes = 0L
        attachments.forEach { attachment ->
            val mime = attachment.mimeType.lowercase(Locale.ROOT)
            require(mime.startsWith("image/") || mime.startsWith("audio/") || mime.startsWith("video/")) { strings.mmsUnsupportedType }
            val bytes = context.contentResolver.openInputStream(attachment.uri)?.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var currentBytes = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    currentBytes += count
                    aggregateBytes += count
                    require(currentBytes <= 5 * 1024 * 1024 && aggregateBytes <= 5L * 1024L * 1024L) { strings.mmsAttachmentTooLarge }
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            } ?: throw IllegalStateException(strings.mmsAttachmentFailed)
            require(bytes.isNotEmpty()) { strings.mmsAttachmentFailed }
            parts += com.google.android.mms.MMSPart().apply { Name = attachment.name; MimeType = mime; Data = bytes }
        }

        val settings = com.klinker.android.send_message.Settings().apply {
            if (subscriptionId >= 0) setSubscriptionId(subscriptionId)
            setGroup(recipients.size > 1)
        }
        // Construct the PDU with the library's mature encoder, but send it through
        // SmsManager directly. The archived library creates a PendingIntent without
        // FLAG_IMMUTABLE/MUTABLE, which Android 12+ rejects for targetSdk 31+.
        com.klinker.android.send_message.Transaction(context, settings)
        
        if (body.isNotBlank()) {
            parts += com.google.android.mms.MMSPart().apply {
                Name = "text.txt"
                MimeType = "text/plain"
                Data = body.toByteArray(Charsets.UTF_8)
            }
        }
        val messageInfo = com.klinker.android.send_message.Transaction.getBytes(
            context, true, null, recipients.toTypedArray(), parts.toTypedArray(), null
        )
        savedMessageUri = requireNotNull(messageInfo.location) { strings.mmsSendFailed }

        val fileName = "send.${java.util.UUID.randomUUID()}.dat"
        pduFile = File(context.cacheDir, fileName)
        pduFile!!.outputStream().use { it.write(messageInfo.bytes) }
        val contentUri = Uri.Builder()
            .scheme(ContentResolver.SCHEME_CONTENT)
            .authority(context.packageName + ".MmsFileProvider")
            .path(fileName)
            .build()

        val sentIntent = Intent(context, MmsSentReceiverImpl::class.java).apply {
            action = "ir.smsentry.app.MMS_SENT.${java.util.UUID.randomUUID()}"
            putExtra(com.klinker.android.send_message.MmsSentReceiver.EXTRA_CONTENT_URI, savedMessageUri.toString())
            putExtra(com.klinker.android.send_message.MmsSentReceiver.EXTRA_FILE_PATH, pduFile!!.absolutePath)
        }
        val sentPendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            sentIntent,
            PendingIntent.FLAG_CANCEL_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val manager = if (subscriptionId >= 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java)?.createForSubscriptionId(subscriptionId)
                ?: SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
        } else if (subscriptionId >= 0) {
            @Suppress("DEPRECATION")
            SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java) ?: SmsManager.getDefault()
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getDefault()
        }
        manager.sendMultimediaMessage(context, contentUri, null, null, sentPendingIntent)
        Toast.makeText(context, strings.mmsQueued, Toast.LENGTH_LONG).show()
        onSent(recipients, body.ifBlank { attachments.firstOrNull()?.name.orEmpty() })
    } catch (error: Exception) {
        savedMessageUri?.let { uri ->
            runCatching {
                context.contentResolver.update(
                    uri,
                    android.content.ContentValues().apply { put(Telephony.Mms.MESSAGE_BOX, 5) },
                    null,
                    null
                )
            }
        }
        runCatching { pduFile?.delete() }
        context.contentResolver.notifyChange(Telephony.Mms.CONTENT_URI, null)
        Toast.makeText(context, error.message ?: strings.mmsSendFailed, Toast.LENGTH_LONG).show()
    }
}

private fun defaultSmsSubscriptionId(): Int = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1) SmsManager.getDefaultSmsSubscriptionId() else -1
}.getOrDefault(-1)

private fun readAvailableSims(context: Context, strings: UiStrings): List<SimOption> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP_MR1) return emptyList()
    return runCatching {
        context.getSystemService(SubscriptionManager::class.java)?.activeSubscriptionInfoList.orEmpty().map { info ->
            val carrier = info.carrierName?.toString()?.takeIf { it.isNotBlank() }
            val display = info.displayName?.toString()?.takeIf { it.isNotBlank() }
            SimOption(info.subscriptionId, info.simSlotIndex.coerceAtLeast(0), carrier ?: display ?: strings.simSlot(info.simSlotIndex + 1))
        }.sortedBy { it.slotIndex }
    }.getOrDefault(emptyList())
}

private fun sendSmsNow(
    context: Context,
    recipients: List<String>,
    body: String,
    strings: UiStrings,
    subscriptionId: Int,
    onSent: (List<String>, String) -> Unit
) {
    val normalizedRecipients = recipients.map { recipient ->
        SmsRuleEngine.normalize(recipient).filter { it.isDigit() || it == '+' }
    }.filter { it.isNotBlank() }.distinct()
    if (normalizedRecipients.isEmpty() || body.isBlank()) {
        Toast.makeText(context, strings.completeMessage, Toast.LENGTH_SHORT).show()
        return
    }
    try {
        val manager = if (subscriptionId >= 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java)?.createForSubscriptionId(subscriptionId)
                ?: SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
        } else if (subscriptionId >= 0) {
            @Suppress("DEPRECATION")
            SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java) ?: SmsManager.getDefault()
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getDefault()
        }
        val parts = manager.divideMessage(body)
        normalizedRecipients.forEach { number ->
            if (parts.size > 1) manager.sendMultipartTextMessage(number, null, parts, null, null)
            else manager.sendTextMessage(number, null, body, null, null)
        }
        onSent(normalizedRecipients, body)
        Toast.makeText(context, strings.smsSubmitted, Toast.LENGTH_LONG).show()
    } catch (error: Exception) {
        Toast.makeText(context, "${strings.sendFailed}: ${error.message ?: ""}", Toast.LENGTH_LONG).show()
    }
}

private fun readPhoneContacts(resolver: ContentResolver): List<ContactEntry> {
    val result = linkedMapOf<String, ContactEntry>()
    val projection = arrayOf(
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
        ContactsContract.CommonDataKinds.Phone.NUMBER
    )
    return try {
        resolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection, null, null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
        )?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numberIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (cursor.moveToNext()) {
                val name = cursor.getString(nameIndex).orEmpty()
                val number = cursor.getString(numberIndex).orEmpty().trim()
                if (number.isNotBlank()) result.putIfAbsent(number, ContactEntry(name.ifBlank { number }, number))
            }
            result.values.toList()
        } ?: emptyList()
    } catch (_: Exception) {
        emptyList()
    }
}

@Composable
private fun SettingsScreen(
    strings: UiStrings,
    themeMode: SmsThemeMode,
    onTheme: (SmsThemeMode) -> Unit,
    language: String,
    onLanguage: (String) -> Unit,
    fontChoice: SmsFontChoice,
    customFontName: String,
    onFont: (SmsFontChoice) -> Unit,
    onImportFont: () -> Unit,
    autoCopy: Boolean,
    onAutoCopy: (Boolean) -> Unit,
    onReapply: () -> Unit,
    reapplyBusy: Boolean,
    reapplySummary: String,
    quarantine: List<QuarantinedSms>,
    onRestore: (QuarantinedSms) -> Unit,
    onRemoveQuarantine: (QuarantinedSms) -> Unit,
    onRemoveQuarantineMany: (List<QuarantinedSms>) -> Unit,
    onRestoreQuarantineMany: (List<QuarantinedSms>) -> Unit,
    onExport: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var blockedWords by remember { mutableStateOf(SmsRuleStore.rules(context).blockedKeywords) }
    var allowedWords by remember { mutableStateOf(SmsRuleStore.rules(context).allowedKeywords) }
    var blockedSenders by remember { mutableStateOf(SmsRuleStore.rules(context).blockedSenders) }
    var allowedSenders by remember { mutableStateOf(SmsRuleStore.rules(context).allowedSenders) }
    var selectedQuarantineIds by remember { mutableStateOf(setOf<String>()) }
    var confirmQuarantineDelete by remember { mutableStateOf(false) }
    val selectedQuarantine = quarantine.filter { it.id in selectedQuarantineIds }

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SettingsGroup(strings.appearance) {
                ChoiceRow(strings.theme, themeMode.name, SmsThemeMode.values().map { it.name to themeLabel(it, strings) }, { value ->
                    onTheme(SmsThemeMode.valueOf(value))
                })
                ChoiceRow(strings.language, language, listOf("fa" to "فارسی", "en" to "English"), onLanguage)
                ChoiceRow(strings.font, fontChoice.name, SmsFontChoice.values().map { it.name to fontLabel(it, strings) }, { onFont(SmsFontChoice.valueOf(it)) })
                Text(if (customFontName.isBlank()) strings.fontSupportHint else "${strings.activeFont}: $customFontName", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(onClick = onImportFont, modifier = Modifier.fillMaxWidth()) { Text(strings.importFont) }
            }
        }
        item {
            SettingsGroup(strings.otpSettings) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(strings.autoCopyOtp, fontWeight = FontWeight.SemiBold)
                        Text(strings.otpPrivacy, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(autoCopy, onAutoCopy)
                }
            }
        }
        item {
            SettingsGroup(strings.filters) {
                RuleEditor(strings.blockedWords, strings.wordHint, blockedWords,
                    onAdd = { blockedWords = blockedWords + it; SmsRuleStore.update(context, "block_keywords", blockedWords) },
                    onRemove = { blockedWords = blockedWords - it; SmsRuleStore.update(context, "block_keywords", blockedWords) })
                HorizontalDivider()
                RuleEditor(strings.allowedWords, strings.wordHint, allowedWords,
                    onAdd = { allowedWords = allowedWords + it; SmsRuleStore.update(context, "allow_keywords", allowedWords) },
                    onRemove = { allowedWords = allowedWords - it; SmsRuleStore.update(context, "allow_keywords", allowedWords) })
                HorizontalDivider()
                RuleEditor(strings.blockedSenders, strings.senderHint, blockedSenders,
                    onAdd = { blockedSenders = blockedSenders + it; SmsRuleStore.update(context, "blocked_senders", blockedSenders) },
                    onRemove = { blockedSenders = blockedSenders - it; SmsRuleStore.update(context, "blocked_senders", blockedSenders) })
                HorizontalDivider()
                RuleEditor(strings.allowedSenders, strings.senderHint, allowedSenders,
                    onAdd = { allowedSenders = allowedSenders + it; SmsRuleStore.update(context, "allowed_senders", allowedSenders) },
                    onRemove = { allowedSenders = allowedSenders - it; SmsRuleStore.update(context, "allowed_senders", allowedSenders) })
            }
        }
        item {
            SettingsGroup(strings.applyToExisting) {
                Text(strings.applyExistingHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = onReapply, modifier = Modifier.fillMaxWidth(), enabled = !reapplyBusy) {
                    if (reapplyBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Default.Check, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (reapplyBusy) strings.working else strings.applyNow)
                }
                if (reapplySummary.isNotBlank()) Text(reapplySummary, style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            SettingsGroup("${strings.quarantine} (${quarantine.size})") {
                if (quarantine.isEmpty()) Text(strings.quarantineEmpty, style = MaterialTheme.typography.bodySmall)
                else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = {
                            selectedQuarantineIds = if (selectedQuarantineIds.size == quarantine.size) emptySet()
                            else quarantine.map { it.id }.toSet()
                        }) { Text(if (selectedQuarantineIds.size == quarantine.size) strings.clearSelection else strings.selectAll) }
                        Spacer(Modifier.weight(1f))
                        if (selectedQuarantine.isNotEmpty()) {
                            Text("${selectedQuarantine.size}")
                            TextButton(onClick = { onRestoreQuarantineMany(selectedQuarantine); selectedQuarantineIds = emptySet() }) { Text(strings.restoreSelected) }
                            TextButton(onClick = { confirmQuarantineDelete = true }) { Text(strings.deleteSelected) }
                        }
                    }
                    quarantine.forEach { item ->
                        val checked = item.id in selectedQuarantineIds
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = checked, onCheckedChange = {
                                selectedQuarantineIds = if (checked) selectedQuarantineIds - item.id else selectedQuarantineIds + item.id
                            })
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(item.sender, fontWeight = FontWeight.SemiBold)
                                Text(item.body, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                                Row {
                                    TextButton(onClick = { onRestore(item) }) { Text(strings.restore) }
                                    TextButton(onClick = { onRemoveQuarantine(item); selectedQuarantineIds = selectedQuarantineIds - item.id }) { Text(strings.delete) }
                                }
                            }
                        }
                        HorizontalDivider()
                    }
                }
                if (confirmQuarantineDelete) {
                    AlertDialog(
                        onDismissRequest = { confirmQuarantineDelete = false },
                        title = { Text(strings.deleteSelected) },
                        text = { Text(strings.confirmQuarantineDelete) },
                        confirmButton = {
                            TextButton(onClick = {
                                confirmQuarantineDelete = false
                                onRemoveQuarantineMany(selectedQuarantine)
                                selectedQuarantineIds = emptySet()
                            }) { Text(strings.delete) }
                        },
                        dismissButton = { TextButton(onClick = { confirmQuarantineDelete = false }) { Text(strings.cancel) } }
                    )
                }
            }
        }
        item {
            SettingsGroup(if (strings.isPersian) "پشتیبان‌گیری و انتقال" else "Backup & transfer") {
                Text(
                    if (strings.isPersian) "پیامک‌های دریافتی و ارسالی و موارد قرنطینه‌شده را در یک فایل CSV ذخیره کن. انتخاب محل و نام فایل با خودت است." else "Export incoming and outgoing SMS plus quarantined items to a CSV file. You choose the destination and filename.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(onClick = onExport, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Check, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (strings.isPersian) "خروجی گرفتن از همه پیام‌ها" else "Export all messages")
                }
            }
        }
        item {
            SettingsGroup(strings.aboutApp) {
                Text(strings.developerName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(strings.developerRole, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/rezaeemajd/smsentry-android-")))
                        }.onFailure {
                            Toast.makeText(context, strings.linkOpenFailed, Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Sms, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(strings.projectGithub)
                }
                Text(strings.aboutVersion, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Text(
                strings.localPrivacy,
                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun ChoiceRow(
    title: String,
    current: String,
    options: List<Pair<String, String>>,
    onChoose: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        Box {
            TextButton(onClick = { expanded = true }) {
                Text(options.firstOrNull { it.first == current }?.second ?: current)
                Icon(Icons.Default.Menu, null, modifier = Modifier.size(18.dp))
            }
            DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                options.forEach { (value, label) ->
                    DropdownMenuItem(
                        text = { Text(label) },
                        leadingIcon = if (value == current) ({ Icon(Icons.Default.Check, null) }) else null,
                        onClick = { onChoose(value); expanded = false }
                    )
                }
            }
        }
    }
}

@Composable
private fun RuleEditor(
    title: String,
    placeholder: String,
    items: Set<String>,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit
) {
    var input by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, fontWeight = FontWeight.SemiBold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = { Text(placeholder) },
                shape = RoundedCornerShape(14.dp)
            )
            IconButton(onClick = {
                val value = input.trim()
                if (value.isNotEmpty()) { onAdd(value); input = "" }
            }, enabled = input.trim().isNotEmpty()) { Icon(Icons.Default.Add, contentDescription = null) }
        }
        items.sorted().forEach { item ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(item, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                IconButton(onClick = { onRemove(item) }) { Icon(Icons.Default.Close, contentDescription = null) }
            }
        }
    }
}

private fun smsColorScheme(mode: SmsThemeMode): ColorScheme = when (mode) {
    SmsThemeMode.LIGHT -> lightColorScheme(
        primary = Color(0xFF176B58), onPrimary = Color.White,
        secondary = Color(0xFF526B63), background = Color(0xFFF5F7F6),
        surface = Color(0xFFFFFFFF), surfaceVariant = Color(0xFFE7EEEA),
        primaryContainer = Color(0xFFD4F2E6), onPrimaryContainer = Color(0xFF073D30)
    )
    SmsThemeMode.BLACK -> darkColorScheme(
        primary = Color(0xFF73D9BA), onPrimary = Color(0xFF00382B),
        secondary = Color(0xFFB5CCC3), background = Color(0xFF000000),
        surface = Color(0xFF101010), surfaceVariant = Color(0xFF242424),
        primaryContainer = Color(0xFF164C3E), onPrimaryContainer = Color(0xFFC9F7E7)
    )
    SmsThemeMode.NAVY -> darkColorScheme(
        primary = Color(0xFF82B7FF), onPrimary = Color(0xFF002E60),
        secondary = Color(0xFFB7C8E4), background = Color(0xFF0A1424),
        surface = Color(0xFF111F33), surfaceVariant = Color(0xFF23334A),
        primaryContainer = Color(0xFF173B65), onPrimaryContainer = Color(0xFFD6E7FF)
    )
    SmsThemeMode.GLASS -> darkColorScheme(
        primary = Color(0xFF8DC5FF), onPrimary = Color(0xFF002E60),
        secondary = Color(0xFFB8CDE8), background = Color(0xFF07152A),
        surface = Color(0xB8203553), surfaceVariant = Color(0xAA253B5B),
        primaryContainer = Color(0xFF20466F), onPrimaryContainer = Color(0xFFE0EEFF)
    )
}

private fun selectedFont(choice: SmsFontChoice): FontFamily = FontFamily.SansSerif

private fun themeLabel(mode: SmsThemeMode, s: UiStrings) = when (mode) {
    SmsThemeMode.LIGHT -> s.themeLight
    SmsThemeMode.BLACK -> s.themeBlack
    SmsThemeMode.NAVY -> s.themeNavy
    SmsThemeMode.GLASS -> s.themeGlass
}

private fun fontLabel(font: SmsFontChoice, s: UiStrings) = when (font) {
    SmsFontChoice.SYSTEM -> s.fontSystem
    SmsFontChoice.CUSTOM -> s.fontCustom
}

private fun queryDisplayName(context: Context, uri: Uri): String {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0).orEmpty() else ""
        }.orEmpty()
    }.getOrDefault("")
}

private fun localizeSmsReason(reason: String, strings: UiStrings): String {
    if (strings.fa) return reason
    return when (reason) {
        "شماره در فهرست مجاز است" -> "Sender is on the allow list"
        "پیام شامل واژه مجاز است" -> "Message matched an allowed keyword"
        "احتمالاً پیام رمز یا تأیید هویت است" -> "Likely an OTP or verification message"
        "احتمالاً پیام بانکی یا تراکنشی است" -> "Likely a banking or transaction message"
        "شماره با قانون مسدودسازی تطبیق دارد" -> "Sender matched a block rule"
        "متن با واژه مسدودشده تطبیق دارد" -> "Message matched a blocked keyword"
        "الگوی تبلیغاتی پر اطمینان شناسایی شد" -> "High-confidence promotional pattern detected"
        "ذخیره پیام در صندوق پیامک ناموفق بود؛ برای بازیابی بررسی کنید" -> "Could not save to inbox; check quarantine for recovery"
        else -> reason
    }
}

private fun formatSmsDate(time: Long): String {
    val date = Date(time)
    val now = Date()
    val sameDay = android.text.format.DateUtils.isToday(time)
    return if (sameDay) DateFormat.getTimeInstance(DateFormat.SHORT).format(date)
    else DateFormat.getDateInstance(DateFormat.SHORT).format(date)
}

private class UiStrings(val fa: Boolean) {
    val isPersian get() = fa
    val notifications get() = if (fa) "اعلان‌ها" else "Notifications"
    val appTitle get() = if (fa) "SMSentry" else "SMSentry"
    val aboutApp get() = if (fa) "دربارهٔ برنامه" else "About"
    val developerName get() = if (fa) "امیر مجد" else "Amir Majd"
    val developerRole get() = if (fa) "توسعه‌دهندهٔ SMSentry" else "SMSentry developer"
    val projectGithub get() = if (fa) "مخزن پروژه در GitHub" else "Project repository on GitHub"
    val aboutVersion get() = if (fa) "SMSentry Android • نسخهٔ 0.3.2" else "SMSentry Android • version 0.3.2"
    val linkOpenFailed get() = if (fa) "باز کردن لینک ممکن نشد." else "Could not open link."
    val settings get() = if (fa) "تنظیمات" else "Settings"
    val conversation get() = if (fa) "گفتگو" else "Conversation"
    val newMessage get() = if (fa) "پیام جدید" else "New message"
    val search get() = if (fa) "جست‌وجو" else "Search"
    val more get() = if (fa) "بیشتر" else "More"
    val refresh get() = if (fa) "بروزرسانی" else "Refresh"
    val back get() = if (fa) "بازگشت" else "Back"
    val clear get() = if (fa) "پاک کردن" else "Clear"
    val searchSenderOrMessage get() = if (fa) "جست‌وجوی نام، شماره یا متن پیام" else "Search name, number or message"
    val all get() = if (fa) "همه" else "All"
    val personal get() = if (fa) "شخصی" else "Personal"
    val promotions get() = if (fa) "تبلیغاتی" else "Promos"
    val protected get() = if (fa) "محافظت‌شده" else "Protected"
    val emptyInbox get() = if (fa) "صندوق پیامک خالی است" else "Your inbox is empty"
    val emptyInboxHint get() = if (fa) "پیام‌های دریافتی اینجا نمایش داده می‌شوند" else "Incoming messages will appear here"
    val noMessageText get() = if (fa) "پیام متنی ندارد" else "No text message"
    val messages get() = if (fa) "پیام" else "messages"
    val promotion get() = if (fa) "تبلیغاتی" else "Promotion"
    val protectedLabel get() = if (fa) "محافظت‌شده" else "Protected"
    val setDefaultSms get() = if (fa) "SMSentry را برنامه پیامک پیش‌فرض کن" else "Set SMSentry as default SMS app"
    val defaultSmsNeededForFiltering get() = if (fa) "برای فیلتر واقعی پیامک و صندوق کامل لازم است" else "Required for SMS filtering and full inbox"
    val defaultSmsTitle get() = if (fa) "تغییر برنامه پیامک" else "Change default SMS app"
    val defaultSmsWarning get() = if (fa) "SMSentry برای فیلتر پیامک باید برنامه پیش‌فرض شود. پشتیبانی کامل MMS هنوز در حال توسعه است؛ اگر MMS مهم است فعلاً برنامه قبلی را نگه دار." else "SMSentry must be the default app to filter SMS. Full MMS support is still in development; keep your previous app if MMS matters."
    val continueText get() = if (fa) "ادامه" else "Continue"
    val cancel get() = if (fa) "انصراف" else "Cancel"
    val defaultNeeded get() = if (fa) "ابتدا SMSentry را برنامه پیامک پیش‌فرض کن." else "Set SMSentry as the default SMS app first."
    val contactsPermission get() = if (fa) "برای انتخاب مخاطبان، مجوز مخاطبان لازم است." else "Contacts permission is required to pick recipients."
    val smsPermission get() = if (fa) "مجوز ارسال پیامک داده نشد." else "SMS permission was denied."
    val appearance get() = if (fa) "ظاهر و شخصی‌سازی" else "Appearance"
    val theme get() = if (fa) "پوسته" else "Theme"
    val language get() = if (fa) "زبان برنامه" else "App language"
    val font get() = if (fa) "فونت" else "Font"
    val themeLight get() = if (fa) "سفید" else "Light"
    val themeBlack get() = if (fa) "مشکی" else "Black"
    val themeNavy get() = if (fa) "سرمه‌ای" else "Navy"
    val themeGlass get() = if (fa) "شیشه‌ای سرمه‌ای" else "Glass navy"
    val fontSystem get() = if (fa) "فونت سیستم" else "System font"
    val fontCustom get() = if (fa) "فونت سفارشی" else "Custom font"
    val fontSupportHint get() = if (fa) "از فایل فونت TTF/OTF مانند وزیرمتن، شبنم، ساحل یا استعداد استفاده کن." else "Import a TTF/OTF font such as Vazirmatn, Shabnam, Sahel or Estedad."
    val activeFont get() = if (fa) "فونت فعال" else "Active font"
    val importFont get() = if (fa) "وارد کردن فایل فونت (TTF/OTF)" else "Import font file (TTF/OTF)"
    val fontImported get() = if (fa) "فونت وارد و فعال شد." else "Font imported and activated."
    val fontImportFailed get() = if (fa) "واردکردن فونت ناموفق بود" else "Font import failed"
    val reapplyComplete get() = if (fa) "بررسی پیام‌های صندوق انجام شد." else "Inbox recheck completed."
    val otpSettings get() = if (fa) "رمز یکبارمصرف" else "One-time passwords"
    val autoCopyOtp get() = if (fa) "کپی خودکار رمز" else "Auto-copy OTP"
    val otpPrivacy get() = if (fa) "کپی رمز فقط با فعال‌سازی شما؛ پردازش محلی" else "Copies only when enabled; processed locally"
    val filters get() = if (fa) "فیلتر و قوانین" else "Filters and rules"
    val blockedWords get() = if (fa) "واژه‌ها و عبارت‌های مسدود" else "Blocked words and phrases"
    val allowedWords get() = if (fa) "واژه‌های مجاز" else "Allowed words"
    val blockedSenders get() = if (fa) "شماره‌ها و سرشماره‌های مسدود" else "Blocked numbers and short codes"
    val allowedSenders get() = if (fa) "فرستنده‌های مجاز" else "Allowed senders"
    val wordHint get() = if (fa) "واژه یا عبارت" else "Word or phrase"
    val senderHint get() = if (fa) "شماره یا سرشماره" else "Number or short code"
    val applyToExisting get() = if (fa) "اعمال قوانین روی پیام‌های قبلی" else "Apply rules to existing messages"
    val applyExistingHint get() = if (fa) "پیام‌های صندوق دوباره بررسی می‌شوند؛ موارد مسدود ابتدا در قرنطینه ذخیره و سپس از صندوق خارج می‌شوند." else "Inbox messages are rechecked; blocked messages are quarantined before removal from inbox."
    val applyNow get() = if (fa) "اجرای دوباره فیلترها" else "Reapply filters"
    val working get() = if (fa) "در حال بررسی…" else "Checking…"
    val quarantine get() = if (fa) "قرنطینه" else "Quarantine"
    val quarantineEmpty get() = if (fa) "قرنطینه خالی است" else "Quarantine is empty"
    val restore get() = if (fa) "بازیابی" else "Restore"
    val delete get() = if (fa) "حذف" else "Delete"
    val deleteSelected get() = if (fa) "حذف موارد انتخاب‌شده" else "Delete selected"
    val restoreSelected get() = if (fa) "بازیابی انتخاب‌شده‌ها" else "Restore selected"
    val confirmQuarantineDelete get() = if (fa) "موارد انتخاب‌شده از قرنطینه پاک می‌شوند و قابل بازگشت نیستند." else "Selected quarantine items will be permanently removed and cannot be recovered."
    val confirmBulkDelete get() = if (fa) "تمام پیامک‌های گفتگوهای انتخاب‌شده از صندوق پیامک دستگاه حذف می‌شوند. این عملیات قابل بازگشت نیست." else "All SMS in the selected conversations will be deleted from the device inbox. This cannot be undone."

    val localPrivacy get() = if (fa) "پیام‌ها و قوانین روی دستگاه پردازش می‌شوند؛ SMSentry محتوای پیامک را به سرور ارسال نمی‌کند." else "Messages and rules are processed on-device. SMSentry does not upload SMS content."
    val restoreNeedsDefault get() = if (fa) "برای بازیابی، SMSentry باید برنامه پیامک پیش‌فرض باشد." else "SMSentry must be the default SMS app to restore."
    val replyHint get() = if (fa) "برای پاسخ، پیام جدید بنویس" else "Write a new reply"
    val reply get() = if (fa) "پاسخ" else "Reply"
    val selectMessages get() = if (fa) "برای انتخاب پیام‌ها، مربع‌ها را بزنید" else "Select messages using the checkboxes"
    val selected get() = if (fa) "انتخاب‌شده" else "selected"
    val copy get() = if (fa) "کپی" else "Copy"
    val copied get() = if (fa) "پیام‌ها کپی شدند." else "Messages copied."
    val share get() = if (fa) "اشتراک‌گذاری" else "Share"
    val forward get() = if (fa) "ارسال مجدد" else "Forward"
    val confirmMessageDelete get() = if (fa) "فقط پیام‌های انتخاب‌شده از پیامک‌های دستگاه حذف می‌شوند؛ بقیه پیام‌های گفتگو باقی می‌مانند. این کار قابل بازگشت نیست." else "Only selected SMS messages will be deleted from the device. Other messages in this conversation will remain. This cannot be undone."
    val to get() = if (fa) "گیرنده" else "To"
    val chooseContacts get() = if (fa) "انتخاب مخاطب" else "Choose contacts"
    val numberOrRecipient get() = if (fa) "شماره یا مخاطب" else "Number or recipient"
    val recipientHint get() = if (fa) "شماره را وارد کن یا چند شماره با ویرگول جدا کن" else "Enter a number or comma-separated recipients"
    val add get() = if (fa) "افزودن" else "Add"
    val selectedRecipients get() = if (fa) "گیرندگان انتخاب‌شده" else "Selected recipients"
    val groupSmsHint get() = if (fa) "این پیام برای چند گیرنده ارسال می‌شود (پیام گروهی)" else "This SMS will be sent to multiple recipients"
    val message get() = if (fa) "متن پیام" else "Message"
    val messageHint get() = if (fa) "پیامت را بنویس…" else "Write your message…"
    val remove get() = if (fa) "حذف" else "Remove"
    val sending get() = if (fa) "در حال ارسال…" else "Sending…"
    val send get() = if (fa) "ارسال" else "Send"
    val sendMms get() = if (fa) "ارسال MMS" else "Send MMS"
    val addAttachment get() = if (fa) "افزودن فایل" else "Add attachment"
    val mmsQueued get() = if (fa) "درخواست ارسال MMS ثبت شد؛ نتیجه نهایی به وضعیت شبکه و اپراتور بستگی دارد." else "MMS send request queued; final delivery depends on carrier and network."
    val mmsSendFailed get() = if (fa) "ارسال MMS انجام نشد." else "Could not start MMS sending."
    val mmsAttachmentFailed get() = if (fa) "خواندن فایل ضمیمه ممکن نشد." else "Could not read the attachment."
    val mmsUnsupportedType get() = if (fa) "فقط تصویر، صوت یا ویدئو برای MMS پشتیبانی می‌شود." else "Only image, audio, or video attachments are supported."
    val mmsAttachmentTooLarge get() = if (fa) "حجم فایل بیشتر از سقف ۵ مگابایت است." else "Attachment exceeds the 5 MB limit."
    val chooseSim get() = if (fa) "انتخاب سیم‌کارت" else "Choose SIM"
    val simForSend get() = if (fa) "ارسال با" else "Send via"
    val defaultSim get() = if (fa) "سیم‌کارت پیش‌فرض" else "Default SIM"
    val simPermissionHint get() = if (fa) "برای نمایش و انتخاب سیم‌کارت‌ها، مجوز تلفن لازم است." else "Phone permission is needed to list and select SIM cards."
    fun simSlot(slot: Int) = if (fa) "سیم‌کارت $slot" else "SIM $slot"
    val done get() = if (fa) "انجام شد" else "Done"
    val searchContacts get() = if (fa) "جست‌وجوی مخاطب" else "Search contacts"
    val selectAll get() = if (fa) "انتخاب همه" else "Select all"
    val clearSelection get() = if (fa) "پاک‌کردن انتخاب" else "Clear selection"
    val completeMessage get() = if (fa) "گیرنده و متن پیام را وارد کن." else "Enter recipient and message."
    val smsSubmitted get() = if (fa) "درخواست ارسال به سیستم واگذار شد؛ وضعیت نهایی به اپراتور بستگی دارد." else "SMS send request submitted; final delivery depends on carrier."
    val sendFailed get() = if (fa) "ارسال ناموفق" else "Send failed"
}
