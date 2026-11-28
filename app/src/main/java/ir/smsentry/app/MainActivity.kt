package ir.smsentry.app

import android.app.Activity
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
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
    var keyword by remember { mutableStateOf("") }
    var keywords by remember { mutableStateOf(prefs.getStringSet("block_keywords", emptySet())?.toList() ?: emptyList()) }
    MaterialTheme {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("SMSentry", style = MaterialTheme.typography.headlineLarge)
                Text("مدیریت پیامک و محافظت از پیام‌های ناخواسته", style = MaterialTheme.typography.bodyLarge)
                Button(onClick = {
                    val role = context.getSystemService(RoleManager::class.java)
                    if (role.isRoleAvailable(RoleManager.ROLE_SMS) && !role.isRoleHeld(RoleManager.ROLE_SMS)) {
                        (context as? Activity)?.startActivityForResult(role.createRequestRoleIntent(RoleManager.ROLE_SMS), 77)
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("انتخاب به‌عنوان برنامه پیامک پیش‌فرض") }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("کپی خودکار رمز یکبارمصرف", Modifier.weight(1f))
                    Switch(checked = autoCopy, onCheckedChange = {
                        autoCopy = it; prefs.edit().putBoolean("auto_copy_otp", it).apply()
                    })
                }
                Text("واژه‌های مسدودسازی", style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicTextField(value = keyword, onValueChange = { keyword = it }, modifier = Modifier.weight(1f), decorationBox = { inner ->
                        if (keyword.isEmpty()) Text("واژه یا عبارت…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        inner()
                    })
                    Button(onClick = {
                        val item = keyword.trim()
                        if (item.isNotEmpty()) {
                            keywords = (keywords + item).distinct()
                            prefs.edit().putStringSet("block_keywords", keywords.toSet()).apply()
                            keyword = ""
                        }
                    }) { Text("افزودن") }
                }
                keywords.forEach { word ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(word, Modifier.weight(1f))
                        TextButton(onClick = {
                            keywords = keywords - word
                            prefs.edit().putStringSet("block_keywords", keywords.toSet()).apply()
                        }) { Text("حذف") }
                    }
                }
                Text("نسخه آزمایشی: قوانین واژه‌ای فعلاً فقط ذخیره می‌شوند و هنوز پیامک را فیلتر نمی‌کنند.", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
