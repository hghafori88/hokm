package ir.hokm.app

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.View
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class Page { HOME, SETTINGS, HISTORY, ABOUT }

class MainActivity : ComponentActivity() {
    private val screenshotPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) saveScreenshot() else Toast.makeText(this, "مجوز ذخیره تصویر داده نشد", Toast.LENGTH_LONG).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(8, 43, 34)
        window.navigationBarColor = android.graphics.Color.rgb(8, 43, 34)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                HokmApp(
                    onScreenshot = {
                        if (Build.VERSION.SDK_INT < 29 && ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                            screenshotPermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        } else saveScreenshot()
                    }
                )
            }
        }
    }

    private fun saveScreenshot() {
        val view = findViewById<View>(android.R.id.content)
        if (view.width <= 0 || view.height <= 0) {
            Toast.makeText(this, "صفحه هنوز آماده ثبت تصویر نیست", Toast.LENGTH_SHORT).show()
            return
        }
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "Hokm_$stamp.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Hokm")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            } else {
                @Suppress("DEPRECATION")
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES + "/Hokm")
                if (!dir.exists()) dir.mkdirs()
                @Suppress("DEPRECATION")
                put(MediaStore.Images.Media.DATA, java.io.File(dir, "Hokm_$stamp.jpg").absolutePath)
            }
        }
        try {
            val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (uri == null) throw IllegalStateException("MediaStore insert failed")
            contentResolver.openOutputStream(uri)?.use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 94, out)) throw IllegalStateException("JPEG encode failed")
            } ?: throw IllegalStateException("Cannot open image output")
            if (Build.VERSION.SDK_INT >= 29) {
                val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                contentResolver.update(uri, done, null, null)
            }
            Toast.makeText(this, "تصویر در پوشه تصاویر / Hokm ذخیره شد", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "ذخیره تصویر ناموفق بود: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        } finally {
            bitmap.recycle()
        }
    }
}

@Composable
private fun HokmApp(onScreenshot: () -> Unit) {
    var page by remember { mutableStateOf(Page.HOME) }
    var dialog by remember { mutableStateOf<String?>(null) }
    val bg = Color(0xFF082B22)
    val panel = Color(0xFF123D31)
    val gold = Color(0xFFD8B46A)
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = gold, onPrimary = Color(0xFF1D1709), secondary = Color(0xFFB8D5C5),
            background = bg, surface = panel, onBackground = Color(0xFFF4F0E6), onSurface = Color(0xFFF4F0E6)
        )
    ) {
        Surface(Modifier.fillMaxSize(), color = bg) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("حُکم", fontSize = 25.sp, fontWeight = FontWeight.Bold, color = gold)
                    OutlinedButton(onClick = onScreenshot, shape = RoundedCornerShape(14.dp)) { Text("📷 ثبت تصویر") }
                }
                Spacer(Modifier.height(18.dp))
                when (page) {
                    Page.HOME -> HomePage(
                        onCreate = { dialog = "برای ایجاد میز بازی، اتصال Nearby در مرحله بعد فعال می‌شود." },
                        onJoin = { dialog = "برای پیوستن به میز، جست‌وجوی بازیکنان Nearby در مرحله بعد فعال می‌شود." },
                        onSettings = { page = Page.SETTINGS }, onHistory = { page = Page.HISTORY }, onAbout = { page = Page.ABOUT }
                    )
                    Page.SETTINGS -> SimplePage("تنظیمات", "تنظیمات صدا، نمایش و قوانین بازی در این بخش قرار می‌گیرند.", onBack = { page = Page.HOME })
                    Page.HISTORY -> SimplePage("تاریخچه بازی‌ها", "هنوز سابقه‌ای برای نمایش وجود ندارد.", onBack = { page = Page.HOME })
                    Page.ABOUT -> SimplePage("درباره بازی حکم", "نسخه آزمایشی ۰٫۲\nبازی چهار نفره حکم؛ با رابط فارسی و طراحی مدرن.", onBack = { page = Page.HOME })
                }
                Spacer(Modifier.height(22.dp))
                Text("نسخه آزمایشی ۰٫۲", color = Color(0xFF9DB9AA), fontSize = 12.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            }
        }
        if (dialog != null) {
            AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text("اطلاع") },
                text = { Text(dialog!!) },
                confirmButton = { TextButton(onClick = { dialog = null }) { Text("متوجه شدم") } },
                containerColor = panel,
                titleContentColor = Color.White,
                textContentColor = Color(0xFFE6E8E2)
            )
        }
    }
}

@Composable
private fun HomePage(onCreate: () -> Unit, onJoin: () -> Unit, onSettings: () -> Unit, onHistory: () -> Unit, onAbout: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Image(painterResource(R.drawable.hokm_logo), contentDescription = "لوگوی بازی حکم", modifier = Modifier.size(190.dp))
        Text("چهار بازیکن؛ یک میز؛ یک حکم", color = Color(0xFFCAD9D0), fontSize = 15.sp)
        Spacer(Modifier.height(28.dp))
        MenuButton("ایجاد میز بازی", onCreate, Modifier.fillMaxWidth())
        MenuButton("پیوستن به بازی", onJoin, Modifier.fillMaxWidth(), outlined = true)
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MenuButton("تنظیمات", onSettings, Modifier.weight(1f), outlined = true)
            MenuButton("تاریخچه", onHistory, Modifier.weight(1f), outlined = true)
        }
        MenuButton("درباره برنامه", onAbout, Modifier.fillMaxWidth(), outlined = true)
        Spacer(Modifier.height(14.dp))
        Text("بدون نیاز به اینترنت • چهار نفره • قوانین حکم ایرانی", color = Color(0xFF9DB9AA), fontSize = 12.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun MenuButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, outlined: Boolean = false) {
    if (outlined) OutlinedButton(onClick = onClick, modifier = modifier.padding(vertical = 5.dp).height(52.dp), shape = RoundedCornerShape(15.dp)) { Text(label, fontWeight = FontWeight.SemiBold) }
    else Button(onClick = onClick, modifier = modifier.padding(vertical = 5.dp).height(54.dp), shape = RoundedCornerShape(15.dp)) { Text(label, fontWeight = FontWeight.Bold) }
}

@Composable
private fun SimplePage(title: String, message: String, onBack: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 35.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD8B46A))
        Spacer(Modifier.height(18.dp))
        Text(message, textAlign = TextAlign.Center, lineHeight = 26.sp, color = Color(0xFFE3EAE5))
        Spacer(Modifier.height(30.dp))
        MenuButton("بازگشت به صفحه اصلی", onBack, Modifier.fillMaxWidth(), outlined = true)
    }
}
