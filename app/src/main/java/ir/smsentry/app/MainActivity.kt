package ir.smsentry.app

import android.app.Activity
import android.app.role.RoleManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    private var defaultSmsRole by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SMSentryHome(defaultSmsRole) }
    }

    override fun onResume() {
        super.onResume()
        defaultSmsRole = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_SMS) == true
    }
}

@Composable
private fun SMSentryHome(isDefaultSmsApp: Boolean) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("smsentry", Context.MODE_PRIVATE) }
    var autoCopy by remember { mutableStateOf(prefs.getBoolean("auto_copy_otp", false)) }
    var blockedWords by remember { mutableStateOf(prefs.getStringSet("block_keywords", emptySet())?.toSet() ?: emptySet()) }
    var allowedWords by remember { mutableStateOf(prefs.getStringSet("allow_keywords", emptySet())?.toSet() ?: emptySet()) }
    var blockedSenders by remember { mutableStateOf(prefs.getStringSet("blocked_senders", emptySet())?.toSet() ?: emptySet()) }
    var allowedSenders by remember { mutableStateOf(prefs.getStringSet("allowed_senders", emptySet())?.toSet() ?: emptySet()) }
    var inbox by remember { mutableStateOf(SmsInboxRepository.latest(context)) }
    var quarantine by remember { mutableStateOf(QuarantineStore.list(context)) }
    var showRoleWarning by remember { mutableStateOf(false) }

    fun saveRule(key: String, newValue: Set<String>, update: (Set<String>) -> Unit) {
        update(newValue)
        SmsRuleStore.update(context, key, newValue)
    }
    fun refreshMessages() {
        inbox = SmsInboxRepository.latest(context)
        quarantine = QuarantineStore.list(context)
    }
    fun requestSmsRole() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val role = context.getSystemService(RoleManager::class.java)
            if (role != null && role.isRoleAvailable(RoleManager.ROLE_SMS) && !role.isRoleHeld(RoleManager.ROLE_SMS)) {
                (context as? Activity)?.startActivityForResult(
                    role.createRequestRoleIntent(RoleManager.ROLE_SMS), 77
                )
            }
        }
    }

    MaterialTheme {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("SMSentry", style = MaterialTheme.typography.headlineLarge)
                Text("مدیریت پیامک • فارسی و پردازش محلی", style = MaterialTheme.typography.bodyLarge)

                if (showRoleWarning) {
                    AlertDialog(
                        onDismissRequest = { showRoleWarning = false },
                        title = { Text("پیش از تغییر برنامه پیامک") },
                        text = {
                            Text("فیلتر SMS در این نسخه فعال می‌شود، اما دریافت و نمایش کامل MMS هنوز پیاده‌سازی نشده است. ممکن است پیام چندرسانه‌ای در SMSentry نمایش داده نشود. اگر MMS برایتان مهم است، فعلاً برنامه قبلی را پیش‌فرض نگه دارید.")
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                showRoleWarning = false
                                requestSmsRole()
                            }) { Text("متوجه‌ام؛ ادامه") }
                        },
                        dismissButton = {
                            TextButton(onClick = { showRoleWarning = false }) { Text("انصراف") }
                        }
                    )
                }

                Button(
                    onClick = { showRoleWarning = true },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !isDefaultSmsApp
                ) { Text(if (isDefaultSmsApp) "SMSentry برنامه پیامک پیش‌فرض است" else "انتخاب به‌عنوان برنامه پیامک پیش‌فرض") }

                Text(
                    "توجه: فیلتر پیامک معمولی با SMS_DELIVER انجام می‌شود. پشتیبانی کامل MMS هنوز آماده نیست؛ اگر پیام چندرسانه‌ای مهم دریافت می‌کنید، فعلاً برنامه قبلی پیامک را پیش‌فرض نگه دارید.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )

                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("رمز یکبارمصرف", style = MaterialTheme.typography.titleMedium)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("کپی خودکار OTP", Modifier.weight(1f))
                            Switch(checked = autoCopy, onCheckedChange = {
                                autoCopy = it
                                prefs.edit().putBoolean("auto_copy_otp", it).apply()
                            })
                        }
                        Text("کپی فقط با فعال‌کردن این گزینه انجام می‌شود. پیامک برای تشخیص رمز به سرور ارسال نمی‌شود.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }

                RuleSection(
                    title = "واژه‌ها و عبارت‌های مسدود",
                    placeholder = "مثلاً تبلیغ، فروش ویژه",
                    items = blockedWords,
                    onAdd = { value -> saveRule("block_keywords", blockedWords + value, { blockedWords = it }) },
                    onRemove = { value -> saveRule("block_keywords", blockedWords - value, { blockedWords = it }) }
                )
                RuleSection(
                    title = "واژه‌های مجاز (اولویت بالاتر)",
                    placeholder = "مثلاً قبض، مدرسه",
                    items = allowedWords,
                    onAdd = { value -> saveRule("allow_keywords", allowedWords + value, { allowedWords = it }) },
                    onRemove = { value -> saveRule("allow_keywords", allowedWords - value, { allowedWords = it }) }
                )
                RuleSection(
                    title = "شماره‌ها و سرشماره‌های مسدود",
                    placeholder = "شماره یا سرشماره فرستنده",
                    items = blockedSenders,
                    onAdd = { value -> saveRule("blocked_senders", blockedSenders + value, { blockedSenders = it }) },
                    onRemove = { value -> saveRule("blocked_senders", blockedSenders - value, { blockedSenders = it }) }
                )
                RuleSection(
                    title = "فرستنده‌های مجاز",
                    placeholder = "شماره یا سرشماره معتبر",
                    items = allowedSenders,
                    onAdd = { value -> saveRule("allowed_senders", allowedSenders + value, { allowedSenders = it }) },
                    onRemove = { value -> saveRule("allowed_senders", allowedSenders - value, { allowedSenders = it }) }
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("صندوق پیامک", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = { refreshMessages() }) { Text("به‌روزرسانی") }
                }
                if (inbox.isEmpty()) {
                    Text("پیامی در صندوق قابل نمایش نیست. برنامه پیامک پیش‌فرض و مجوزها را بررسی کنید.",
                        style = MaterialTheme.typography.bodySmall)
                } else {
                    inbox.forEach { sms ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(sms.sender, style = MaterialTheme.typography.titleSmall)
                                Text(sms.body, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    java.text.DateFormat.getDateTimeInstance().format(java.util.Date(sms.receivedAt)),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }

                Text("قرنطینه و بازیابی", style = MaterialTheme.typography.titleLarge)
                Text("پیام‌های مسدودشده به‌جای حذف، تا سقف ۱۰۰ مورد به‌صورت محلی نگهداری می‌شوند.",
                    style = MaterialTheme.typography.bodySmall)
                if (quarantine.isEmpty()) Text("قرنطینه خالی است", style = MaterialTheme.typography.bodySmall)
                quarantine.forEach { sms ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(sms.sender, style = MaterialTheme.typography.titleSmall)
                            Text(sms.body, style = MaterialTheme.typography.bodyMedium)
                            Text(sms.reason, style = MaterialTheme.typography.bodySmall)
                            Row {
                                TextButton(onClick = {
                                    if (SmsInboxRepository.insert(context, sms.sender, sms.body, sms.receivedAt)) {
                                        QuarantineStore.remove(context, sms.id)
                                        refreshMessages()
                                    } else {
                                        Toast.makeText(context, "برای بازیابی باید SMSentry برنامه پیامک پیش‌فرض باشد.", Toast.LENGTH_LONG).show()
                                    }
                                }) { Text("بازیابی به صندوق") }
                                TextButton(onClick = {
                                    QuarantineStore.remove(context, sms.id)
                                    refreshMessages()
                                }) { Text("حذف") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RuleSection(
    title: String,
    placeholder: String,
    items: Set<String>,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit
) {
    var input by remember { mutableStateOf("") }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        if (input.isEmpty()) Text(placeholder, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        inner()
                    }
                )
                Button(onClick = {
                    val value = input.trim()
                    if (value.isNotEmpty()) {
                        onAdd(value)
                        input = ""
                    }
                }, enabled = input.trim().isNotEmpty()) { Text("افزودن") }
            }
            items.sorted().forEach { item ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(item, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { onRemove(item) }) { Text("حذف") }
                }
            }
            if (items.isEmpty()) Text("هنوز موردی ثبت نشده", style = MaterialTheme.typography.bodySmall)
        }
    }
}
