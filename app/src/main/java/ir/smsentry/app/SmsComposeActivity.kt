package ir.smsentry.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.telephony.SmsManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

class SmsComposeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ComposeSmsScreen() }
    }
}

@Composable
private fun ComposeSmsScreen() {
    val context = LocalContext.current
    val activity = context as Activity
    var address by remember {
        mutableStateOf(activity.intent.data?.schemeSpecificPart?.substringBefore('?').orEmpty())
    }
    var message by remember {
        mutableStateOf(activity.intent.getStringExtra("sms_body")
            ?: activity.intent.getStringExtra(android.content.Intent.EXTRA_TEXT).orEmpty())
    }

    fun send() {
        val destination = address.trim()
        val text = message.trim()
        if (destination.isEmpty() || text.isEmpty()) {
            Toast.makeText(context, "شماره و متن پیام را وارد کنید", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val manager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }
            val parts = manager.divideMessage(text)
            if (parts.size > 1) manager.sendMultipartTextMessage(destination, null, parts, null, null)
            else manager.sendTextMessage(destination, null, text, null, null)
            Toast.makeText(context, "ارسال پیامک به سیستم واگذار شد", Toast.LENGTH_SHORT).show()
            activity.finish()
        } catch (error: Exception) {
            Toast.makeText(context, "ارسال ناموفق: ${error.message ?: "خطای سیستم"}", Toast.LENGTH_LONG).show()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) send()
        else Toast.makeText(context, "مجوز ارسال پیامک داده نشد", Toast.LENGTH_SHORT).show()
    }

    MaterialTheme {
        Column(
            Modifier.fillMaxSize().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("پیام جدید", style = MaterialTheme.typography.headlineMedium)
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text("شماره گیرنده") },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = message,
                onValueChange = { message = it },
                label = { Text("متن پیام") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 4
            )
            Button(
                onClick = {
                    if (context.checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED) {
                        send()
                    } else {
                        permissionLauncher.launch(Manifest.permission.SEND_SMS)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("ارسال پیامک") }
            Text("ارسال پیامک ممکن است هزینه اپراتور داشته باشد.", style = MaterialTheme.typography.bodySmall)
        }
    }
}
