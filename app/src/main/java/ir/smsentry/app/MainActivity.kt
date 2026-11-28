package ir.smsentry.app

import android.app.Activity
import android.app.role.RoleManager
import android.content.Context
import android.os.Build
import android.os.Bundle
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
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SMSentryHome() }
    }
}

@Composable
private fun SMSentryHome() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("smsentry", Context.MODE_PRIVATE) }
    var autoCopy by remember { mutableStateOf(prefs.getBoolean("auto_copy_otp", false)) }
    var blockedWords by remember { mutableStateOf(prefs.getStringSet("block_keywords", emptySet())?.toSet() ?: emptySet()) }
    var allowedWords by remember { mutableStateOf(prefs.getStringSet("allow_keywords", emptySet())?.toSet() ?: emptySet()) }
    var blockedSenders by remember { mutableStateOf(prefs.getStringSet("blocked_senders", emptySet())?.toSet() ?: emptySet()) }
    var allowedSenders by remember { mutableStateOf(prefs.getStringSet("allowed_senders", emptySet())?.toSet() ?: emptySet()) }

    fun saveRule(key: String, current: Set<String>, newValue: Set<String>, update: (Set<String>) -> Unit) {
        update(newValue)
        SmsRuleStore.update(context, key, newValue)
    }

    MaterialTheme {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("SMSentry", style = MaterialTheme.typography.headlineLarge)
                Text("مدیریت هوشمند پیامک • فارسی و آفلاین", style = MaterialTheme.typography.bodyLarge)
                val isDefault = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_SMS)
                Button(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val role = context.getSystemService(RoleManager::class.java)
                            if (role.isRoleAvailable(RoleManager.ROLE_SMS) && !role.isRoleHeld(RoleManager.ROLE_SMS)) {
                                (context as? Activity)?.startActivityForResult(
                                    role.createRequestRoleIntent(RoleManager.ROLE_SMS), 77
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !isDefault
                ) { Text(if (isDefault) "SMSentry برنامه پیامک پیش‌فرض است" else "انتخاب به‌عنوان برنامه پیامک پیش‌فرض") }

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
                        Text("کپی فقط با فعال‌کردن این گزینه انجام می‌شود. پیامک‌ها برای تشخیص رمز به سرور ارسال نمی‌شوند.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }

                RuleSection(
                    title = "واژه‌ها و عبارت‌های مسدود",
                    placeholder = "مثلاً تبلیغ، فروش ویژه",
                    items = blockedWords,
                    onAdd = { value -> saveRule("block_keywords", blockedWords, blockedWords + value, { blockedWords = it }) },
                    onRemove = { value -> saveRule("block_keywords", blockedWords, blockedWords - value, { blockedWords = it }) }
                )
                RuleSection(
                    title = "واژه‌های مجاز (اولویت بالاتر)",
                    placeholder = "مثلاً رمز پویا، قبض",
                    items = allowedWords,
                    onAdd = { value -> saveRule("allow_keywords", allowedWords, allowedWords + value, { allowedWords = it }) },
                    onRemove = { value -> saveRule("allow_keywords", allowedWords, allowedWords - value, { allowedWords = it }) }
                )
                RuleSection(
                    title = "شماره‌ها و سرشماره‌های مسدود",
                    placeholder = "شماره یا سرشماره فرستنده",
                    items = blockedSenders,
                    onAdd = { value -> saveRule("blocked_senders", blockedSenders, blockedSenders + value, { blockedSenders = it }) },
                    onRemove = { value -> saveRule("blocked_senders", blockedSenders, blockedSenders - value, { blockedSenders = it }) }
                )
                RuleSection(
                    title = "فرستنده‌های مجاز",
                    placeholder = "شماره یا سرشماره معتبر",
                    items = allowedSenders,
                    onAdd = { value -> saveRule("allowed_senders", allowedSenders, allowedSenders + value, { allowedSenders = it }) },
                    onRemove = { value -> saveRule("allowed_senders", allowedSenders, allowedSenders - value, { allowedSenders = it }) }
                )
                Text(
                    "هشدار نسخه توسعه: موتور قوانین آماده ارزیابی است، اما این نسخه هنوز پیامک را از صندوق حذف یا مسدود نمی‌کند. برای فیلترینگ عملی، تکمیل نقش برنامه پیامک پیش‌فرض و اتصال به صندوق پیامک لازم است.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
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
