package com.rakan.sottracker

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale

private val AmoledBg = Color(0xFF000000)
private val CardBg = Color(0xFF101215)
private val CardElevated = Color(0xFF191C21)
private val CardBorder = Color(0xFF262A32)
private val GreenAccent = Color(0xFF22C55E)
private val GreenMutedBg = Color(0xFF122B1D)
private val LavenderAccent = Color(0xFFC4B5FD)
private val AmberAccent = Color(0xFFF59E0B)
private val AmberMutedBg = Color(0xFF2B2110)
private val RedAccent = Color(0xFFEF4444)
private val RedMutedBg = Color(0xFF2B1215)
private val CyanAccent = Color(0xFF38BDF8)
private val CyanMutedBg = Color(0xFF0E2433)
private val TextPrimary = Color(0xFFF4F4F5)
private val TextSecondary = Color(0xFFA1A1AA)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }

        TrackingForegroundService.start(this)

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = AmoledBg,
                    surface = CardBg,
                    primary = GreenAccent,
                    secondary = LavenderAccent
                )
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = AmoledBg
                ) {
                    AppRootScreen()
                }
            }
        }
    }


}

@Composable
fun AppRootScreen() {
    val context = LocalContext.current
    var snap by remember { mutableStateOf(TrackerStore.getSnapshot(context)) }
    var showWelcome by remember { mutableStateOf(!snap.hideWelcome) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START || event == Lifecycle.Event.ON_RESUME) {
                TrackingForegroundService.start(context)
                TrackerStore.syncScreenStateWithHardware(context)
                snap = TrackerStore.getSnapshot(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            TrackerStore.syncScreenStateWithHardware(context)
            snap = TrackerStore.getSnapshot(context)
            delay(1000L)
        }
    }

    val isAr = snap.language == TrackerStore.LANG_AR
    val layoutDir = if (isAr) LayoutDirection.Rtl else LayoutDirection.Ltr

    val toggleLanguage: () -> Unit = {
        val nextLang = if (isAr) TrackerStore.LANG_EN else TrackerStore.LANG_AR
        TrackerStore.setLanguage(context, nextLang)
        snap = TrackerStore.getSnapshot(context)
        val refreshIntent = Intent(context, TrackingForegroundService::class.java).apply {
            action = TrackingForegroundService.ACTION_REFRESH
        }
        context.startService(refreshIntent)
    }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
        if (showWelcome) {
            WelcomeScreen(
                isAr = isAr,
                onToggleLanguage = toggleLanguage,
                onContinue = { dontShowAgain ->
                    if (dontShowAgain) {
                        TrackerStore.setHideWelcome(context, true)
                    }
                    showWelcome = false
                }
            )
        } else {
            MainDashboardScreen(
                snap = snap,
                onToggleLanguage = toggleLanguage,
                onRefresh = {
                    TrackerStore.syncScreenStateWithHardware(context)
                    snap = TrackerStore.getSnapshot(context)
                    val refreshIntent = Intent(context, TrackingForegroundService::class.java).apply {
                        action = TrackingForegroundService.ACTION_REFRESH
                    }
                    context.startService(refreshIntent)
                }
            )
        }
    }
}

fun isBatteryOptimizationIgnored(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    return pm.isIgnoringBatteryOptimizations(context.packageName)
}

@Composable
fun LanguageSwitchPill(isAr: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = CardElevated,
        border = BorderStroke(1.dp, LavenderAccent.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Language,
                contentDescription = null,
                tint = LavenderAccent,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = if (isAr) "EN" else "عربي",
                color = LavenderAccent,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
fun WelcomeScreen(
    isAr: Boolean,
    onToggleLanguage: () -> Unit,
    onContinue: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var dontShowAgain by remember { mutableStateOf(false) }
    var bgAllowed by remember { mutableStateOf(isBatteryOptimizationIgnored(context)) }
    val textDir = if (isAr) TextDirection.Rtl else TextDirection.Ltr

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                bgAllowed = isBatteryOptimizationIgnored(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            LanguageSwitchPill(isAr = isAr, onClick = onToggleLanguage)
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = if (isAr) "مرحباً بك في تطبيق SOT Tracker" else "Welcome to SOT Tracker",
            color = GreenAccent,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            style = LocalTextStyle.current.copy(textDirection = textDir)
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = if (isAr)
                "شكراً لاستخدامك SOT Tracker. هذه الأداة مصممة لمساعدتك على متابعة استهلاك الشاشة وصحة البطارية بدقة ووضوح في كل دورة شحن."
            else
                "Thank you for using SOT Tracker. This tool is designed to help you monitor screen-on time and battery health accurately across every charge cycle.",
            color = TextSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            lineHeight = 21.sp,
            style = LocalTextStyle.current.copy(textDirection = textDir)
        )

        Spacer(modifier = Modifier.height(14.dp))

        WelcomeFeatureCard(
            icon = Icons.Rounded.Smartphone,
            title = if (isAr) "دقة تتبع وقت الشاشة (SOT)" else "Accurate Screen On Time (SOT)",
            desc = if (isAr)
                "قياس زمن استخدام الشاشة الفعلي منذ فصل الشاحن وفصله عن مدة إطفاء الشاشة بالثواني."
            else
                "Measure exact active screen time since unplugging, separated from screen-off duration down to the second.",
            textDir = textDir
        )

        Spacer(modifier = Modifier.height(10.dp))

        WelcomeFeatureCard(
            icon = Icons.Rounded.BatteryChargingFull,
            title = if (isAr) "مراقبة البطارية والدورات" else "Battery & Charge Cycle Monitoring",
            desc = if (isAr)
                "رصد دورات الشحن والحرارة والمستهلك من الدورة والنسبة الحية لحظة بلحظة."
            else
                "Track charge cycles, battery temperature, cycle consumption, and live percentage in real time.",
            textDir = textDir
        )

        Spacer(modifier = Modifier.height(10.dp))

        WelcomeFeatureCard(
            icon = Icons.Rounded.NotificationsActive,
            title = if (isAr) "تنبيهات الشحن والحرارة الذكية" else "Smart Charge & Heat Alerts",
            desc = if (isAr)
                "تنبيهات مستمرة بأربعة أنماط (نغمة، هزاز، نغمة مع هزاز، إشعار صامت) عند الوصول للنسبة أو الحرارة المحددة."
            else
                "Continuous alerts in four modes (tone, vibrate, tone + vibrate, silent) on target charge or heat limit.",
            textDir = textDir
        )

        Spacer(modifier = Modifier.height(10.dp))

        WelcomeFeatureCard(
            icon = Icons.Rounded.HealthAndSafety,
            title = if (isAr) "مستشار البطارية" else "Battery Care Advisor",
            desc = if (isAr)
                "يقيّم عادات شحنك الفعلية من 100 بناءً على التوقف الصحي (80%–86%)، وتكرار الشحن حتى 100%، ومتوسط حرارة الشحن، مع نصائح عملية لحماية الخلايا."
            else
                "Scores your real charging habits out of 100 from healthy stops (80%–86%), 100% charges, and average charge heat with practical tips.",
            textDir = textDir
        )

        Spacer(modifier = Modifier.height(10.dp))

        WelcomeFeatureCard(
            icon = Icons.Rounded.Power,
            title = if (isAr) "الربط الذكي والأتمتة" else "Smart Automation & Plug",
            desc = if (isAr)
                "يرسل بثاً نظامياً (Broadcast Intent) لتطبيقات الأتمتة مثل MacroDroid وTasker ويدعم الربط المباشر مع المقبس الذكي لفصل التيار تلقائياً عند النسبة المستهدفة."
            else
                "Broadcasts system intents for MacroDroid or Tasker and supports direct smart plug webhooks to cut charger power automatically at target charge.",
            textDir = textDir
        )

        Spacer(modifier = Modifier.height(14.dp))

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = AmberMutedBg,
            border = BorderStroke(1.dp, AmberAccent.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = AmberAccent,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (isAr)
                        "تنبيه مهم: في بعض الأنظمة مثل ColorOS يُنصح بالسماح بالعمل في الخلفية وإدارة البطارية لضمان استمرار التتبع والإشعار الحي بكفاءة."
                    else
                        "Important Note: On systems such as ColorOS, allow unrestricted background battery usage so tracking and live notifications run reliably.",
                    color = TextPrimary,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    style = LocalTextStyle.current.copy(textDirection = textDir)
                )
            }
        }

        if (!bgAllowed) {
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = {
                    try {
                        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                            data = Uri.parse("package:${context.packageName}")
                        }
                        context.startActivity(intent)
                    } catch (_: Exception) {
                        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = AmberAccent,
                    contentColor = Color.Black
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Icon(Icons.Rounded.BatterySaver, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isAr) "سماح بالعمل في الخلفية" else "Allow Background Activity",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { dontShowAgain = !dontShowAgain }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = dontShowAgain,
                onCheckedChange = { dontShowAgain = it },
                colors = CheckboxDefaults.colors(checkedColor = GreenAccent)
            )
            Text(
                text = if (isAr) "عدم إظهار هذه الصفحة مرة أخرى" else "Don't show this page again",
                color = TextPrimary,
                fontSize = 14.sp
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = { onContinue(dontShowAgain) },
            colors = ButtonDefaults.buttonColors(
                containerColor = GreenAccent,
                contentColor = Color.Black
            ),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Text(
                text = if (isAr) "بدء الاستخدام" else "Get Started",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun WelcomeFeatureCard(
    icon: ImageVector,
    title: String,
    desc: String,
    textDir: TextDirection
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = CardBg,
        border = BorderStroke(1.dp, CardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(CardElevated),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = GreenAccent, modifier = Modifier.size(24.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    style = LocalTextStyle.current.copy(textDirection = textDir)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = desc,
                    color = TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    style = LocalTextStyle.current.copy(textDirection = textDir)
                )
            }
        }
    }
}

@Composable
fun MainDashboardScreen(
    snap: TrackerSnapshot,
    onToggleLanguage: () -> Unit,
    onRefresh: () -> Unit
) {
    val context = LocalContext.current
    val isAr = snap.language == TrackerStore.LANG_AR
    val textDir = if (isAr) TextDirection.Rtl else TextDirection.Ltr

    var showResetDialog by remember { mutableStateOf(false) }
    var resetNoteInput by remember { mutableStateOf("") }

    var showManualCyclesDialog by remember { mutableStateOf(false) }
    var manualCyclesInput by remember { mutableStateOf("") }
    var pendingDeleteEntry by remember { mutableStateOf<SessionLogEntry?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    var bgAllowed by remember { mutableStateOf(isBatteryOptimizationIgnored(context)) }

    var smartPlugUrlInput by remember { mutableStateOf(snap.smartPlugUrl) }
    var smartPlugPayloadInput by remember { mutableStateOf(snap.smartPlugPayload) }
    var smartPlugTesting by remember { mutableStateOf(false) }

    var historySearchQuery by remember { mutableStateOf("") }
    var historyFilterMode by remember { mutableStateOf(0) }

    var showCustomTempDialog by remember { mutableStateOf(false) }
    var pendingDeleteChargeSession by remember { mutableStateOf<ChargeSessionEntry?>(null) }
    var showClearAllChargeSessionsDialog by remember { mutableStateOf(false) }
    var customTempInput by remember { mutableStateOf("") }
    var selectedTab by remember { mutableIntStateOf(0) }

    val tempRingtoneLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            if (uri != null) {
                val fallbackCustom = if (isAr) "نغمة مخصصة" else "Custom tone"
                val title = RingtoneManager.getRingtone(context, uri)?.getTitle(context) ?: fallbackCustom
                TrackerStore.updateTempAlertSettings(context, toneUri = uri.toString(), toneName = title)
                onRefresh()
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                bgAllowed = isBatteryOptimizationIgnored(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val ringtoneLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            if (uri != null) {
                val fallbackCustom = if (isAr) "نغمة مخصصة" else "Custom tone"
                val title = RingtoneManager.getRingtone(context, uri)?.getTitle(context) ?: fallbackCustom
                TrackerStore.updateAlertSettings(context, toneUri = uri.toString(), toneName = title)
                onRefresh()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "SOT Tracker",
                    color = TextPrimary,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.ExtraBold,
                    style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (isAr) "قياس وقت الشاشة ودورات البطارية" else "Screen time & battery cycles",
                    color = TextSecondary,
                    fontSize = 11.5.sp,
                    style = LocalTextStyle.current.copy(textDirection = textDir)
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            LanguageSwitchPill(isAr = isAr, onClick = onToggleLanguage)

            Spacer(modifier = Modifier.width(6.dp))

            Surface(
                onClick = {
                    resetNoteInput = ""
                    showResetDialog = true
                },
                shape = RoundedCornerShape(12.dp),
                color = CardElevated,
                border = BorderStroke(1.dp, GreenAccent.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = null,
                        tint = GreenAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isAr) "تصفير" else "Reset",
                        color = GreenAccent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp
                    )
                }
            }
        }


        // === Active Continuous Alert Banner (Stop manually) ===
        if (snap.isChargeAlertRinging || snap.isTempAlertRinging) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = RedMutedBg,
                border = BorderStroke(1.dp, RedAccent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = RedAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when {
                                snap.isChargeAlertRinging && snap.isTempAlertRinging ->
                                    if (isAr) "تنبيه الشحن والحرارة نشط الآن" else "Charge & Heat alerts active"
                                snap.isTempAlertRinging ->
                                    if (isAr) "تنبيه ارتفاع حرارة الشحن نشط" else "Charging heat alert active"
                                else ->
                                    if (isAr) "تنبيه وصول الشحن نشط (${snap.alertTargetPct}%)" else "Charge target alert active (${snap.alertTargetPct}%)"
                            },
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            style = LocalTextStyle.current.copy(textDirection = textDir)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val stopIntent = Intent(context, TrackingForegroundService::class.java).apply {
                                action = TrackingForegroundService.ACTION_STOP_ALL_ALERTS
                            }
                            context.startService(stopIntent)
                            TrackerStore.setAlertRingingState(context, chargeRinging = false, tempRinging = false)
                            onRefresh()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = RedAccent, contentColor = Color.White),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (isAr) "إيقاف التنبيه" else "Stop Alert",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }


        Spacer(modifier = Modifier.height(10.dp))

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = CardBg,
            border = BorderStroke(1.dp, CardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
            val tab0Selected = selectedTab == 0
            Surface(
                onClick = { selectedTab = 0 },
                shape = RoundedCornerShape(10.dp),
                color = if (tab0Selected) GreenMutedBg else Color.Transparent,
                border = if (tab0Selected) BorderStroke(1.dp, GreenAccent.copy(alpha = 0.7f)) else null,
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 9.dp, horizontal = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BatteryChargingFull,
                        contentDescription = null,
                        tint = if (tab0Selected) GreenAccent else TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isAr) "البطارية" else "Battery",
                        color = if (tab0Selected) GreenAccent else TextSecondary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1
                    )
                }
            }

            val tab1Selected = selectedTab == 1
            Surface(
                onClick = { selectedTab = 1 },
                shape = RoundedCornerShape(10.dp),
                color = if (tab1Selected) CyanMutedBg else Color.Transparent,
                border = if (tab1Selected) BorderStroke(1.dp, CyanAccent.copy(alpha = 0.7f)) else null,
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 9.dp, horizontal = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = if (tab1Selected) CyanAccent else TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isAr) "الأتمتة والنظام" else "Automation & System",
                        color = if (tab1Selected) CyanAccent else TextSecondary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1
                    )
                }
            }
            }
        }

        if (selectedTab == 0) {
        Spacer(modifier = Modifier.height(14.dp))

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = CardBg,
            border = BorderStroke(1.dp, CardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.BatteryChargingFull,
                            contentDescription = null,
                            tint = GreenAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (snap.isCharging) {
                                if (isAr) "متصل بالشاحن الآن" else "Charging now"
                            } else {
                                if (isAr) "فصل الشاحن: ${snap.unplugTimeText}" else "Unplugged: ${snap.unplugTimeText}"
                            },
                            color = TextSecondary,
                            fontSize = 12.5.sp,
                            style = LocalTextStyle.current.copy(textDirection = textDir)
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Thermostat,
                            contentDescription = null,
                            tint = AmberAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = TrackerStore.formatTemp(snap.currentTempC),
                            color = AmberAccent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (isAr) "وقت تشغيل الشاشة (SOT)" else "Screen On Time (SOT)",
                        color = TextSecondary,
                        fontSize = 13.5.sp,
                        style = LocalTextStyle.current.copy(textDirection = textDir)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = TrackerStore.formatHms(snap.sotMs),
                        color = GreenAccent,
                        fontSize = 44.sp,
                        fontWeight = FontWeight.ExtraBold,
                        style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = CardBorder, thickness = 1.dp)
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(horizontalAlignment = Alignment.Start) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.NightsStay,
                                contentDescription = null,
                                tint = LavenderAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (isAr) "الشاشة مطفأة" else "Screen Off",
                                color = TextSecondary,
                                fontSize = 12.5.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = TrackerStore.formatHms(snap.offMs),
                            color = TextPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr)
                        )
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = if (isAr) "البطارية والدورة المستهلكة" else "Battery & Cycle Drain",
                            color = TextSecondary,
                            fontSize = 12.5.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        val diffPct = snap.currentPct - snap.startPct
                        val diffLabel = if (diffPct > 0) "+$diffPct%" else "$diffPct%"
                        val pctProgress = if (isAr)
                            "${snap.startPct}% ← ${snap.currentPct}% ($diffLabel)"
                        else
                            "${snap.startPct}% → ${snap.currentPct}% ($diffLabel)"
                        Text(
                            text = pctProgress,
                            color = TextPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val cycVal = TrackerStore.formatDecimal(snap.consumedCycles)
                        Text(
                            text = if (isAr)
                                "المستهلك من الدورة: $cycVal دورة"
                            else
                                "Consumed: $cycVal cycles",
                            color = GreenAccent,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            style = LocalTextStyle.current.copy(textDirection = textDir)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = CardBorder, thickness = 1.dp)
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val est20TimeBucket = snap.sotMs / 15_000L
                    val estText = remember(est20TimeBucket, snap.startPct, snap.currentPct, isAr) {
                        val drop = snap.startPct - snap.currentPct
                        if (drop >= 2 && snap.currentPct > 20 && snap.sotMs > 60_000L) {
                            val msPerPct = snap.sotMs / drop
                            val remPct = snap.currentPct - 20
                            val totalMs = (msPerPct * remPct).coerceAtLeast(0L)
                            val roundedMinMs = ((totalMs + 30_000L) / 60_000L) * 60_000L
                            val totalMins = roundedMinMs / 60_000L
                            val h = totalMins / 60L
                            val m = totalMins % 60L
                            if (isAr) String.format(Locale.US, "%d س %02d د", h, m)
                            else String.format(Locale.US, "%dh %02dm", h, m)
                        } else {
                            if (isAr) "قيد الحساب" else "Calculating..."
                        }
                    }

                    Text(
                        text = if (isAr) "المتوقع حتى 20%: $estText" else "Est. to 20%: $estText",
                        color = TextSecondary,
                        fontSize = 11.5.sp,
                        modifier = Modifier.weight(1f),
                        style = LocalTextStyle.current.copy(textDirection = textDir)
                    )

                    Spacer(modifier = Modifier.width(12.dp))

                    val maxT = TrackerStore.formatTemp(snap.maxTempC)
                    Text(
                        text = if (isAr)
                            "ذروة الحرارة: $maxT (${snap.maxTempTimeShort})"
                        else
                            "Peak Temp: $maxT (${snap.maxTempTimeShort})",
                        color = TextSecondary,
                        fontSize = 11.5.sp,
                        textAlign = TextAlign.End,
                        style = LocalTextStyle.current.copy(textDirection = textDir)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // === Physical Battery Telemetry & Drain Rate Card (v3.11) ===
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = CardBg,
            border = BorderStroke(1.dp, CardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Rounded.ElectricBolt,
                            contentDescription = null,
                            tint = CyanAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = if (isAr) "القياسات الفيزيائية ومعدل الاستهلاك" else "Physical Telemetry & Drain Rate",
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.5.sp,
                                style = LocalTextStyle.current.copy(textDirection = textDir)
                            )
                            Text(
                                text = TrackerStore.powerSourceLabel(snap.pluggedType, snap.isCharging, isAr),
                                color = TextSecondary,
                                fontSize = 11.5.sp,
                                style = LocalTextStyle.current.copy(textDirection = textDir)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (snap.healthCode == android.os.BatteryManager.BATTERY_HEALTH_GOOD) GreenMutedBg else AmberMutedBg,
                        border = BorderStroke(
                            1.dp,
                            if (snap.healthCode == android.os.BatteryManager.BATTERY_HEALTH_GOOD) GreenAccent.copy(alpha = 0.65f) else AmberAccent
                        )
                    ) {
                        Text(
                            text = TrackerStore.healthLabel(snap.healthCode, isAr),
                            color = if (snap.healthCode == android.os.BatteryManager.BATTERY_HEALTH_GOOD) GreenAccent else AmberAccent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                val unsupportedLabel = if (isAr) "غير مدعوم" else "Unsupported"
                val voltText = snap.voltageV?.let { TrackerStore.formatVoltage(it) } ?: "— ($unsupportedLabel)"
                val normalizedMa = snap.currentMa?.let { ma ->
                    val absMa = kotlin.math.abs(ma)
                    if (snap.isCharging) absMa else -absMa
                }
                val curText = normalizedMa?.let { ma ->
                    val sign = if (ma > 0) "+" else ""
                    "‎$sign$ma mA"
                } ?: "— ($unsupportedLabel)"
                val curAccent = when {
                    normalizedMa == null -> TextSecondary
                    normalizedMa > 0 -> GreenAccent
                    else -> LavenderAccent
                }

                val showVoltagePill = snap.voltageV != null || !snap.hideUnsupportedTelemetry
                val showCurrentPill = snap.currentMa != null || !snap.hideUnsupportedTelemetry
                val drainText = snap.drainRatePctPerHour?.let { rate ->
                    "‎" + String.format(Locale.US, "%.1f%%/h", rate)
                } ?: (if (isAr) "قيد الحساب" else "Calculating")

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (showVoltagePill) {
                        AdvisorMetricPill(
                            label = if (isAr) "الجهد (V)" else "Voltage",
                            value = voltText,
                            accent = CyanAccent,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (showCurrentPill) {
                        AdvisorMetricPill(
                            label = if (isAr) "التيار (mA)" else "Current",
                            value = curText,
                            accent = curAccent,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    AdvisorMetricPill(
                        label = if (isAr) "معدل الاستهلاك" else "Drain Rate",
                        value = drainText,
                        accent = if (snap.drainRatePctPerHour != null) AmberAccent else TextSecondary,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                val screenOnDrainStr = snap.drainRateScreenOnPctPerHour?.let {
                    "‎" + String.format(Locale.US, "%.1f%%/h", it)
                } ?: (if (isAr) "قيد الحساب" else "Calculating")
                val screenOffDrainStr = snap.drainRateScreenOffPctPerHour?.let {
                    "‎" + String.format(Locale.US, "%.1f%%/h", it)
                } ?: (if (isAr) "قيد الحساب" else "Calculating")

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AdvisorMetricPill(
                        label = if (isAr) "استهلاك الشاشة مضاءة" else "Screen On Drain",
                        value = screenOnDrainStr,
                        accent = if (snap.drainRateScreenOnPctPerHour != null) CyanAccent else TextSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    AdvisorMetricPill(
                        label = if (isAr) "استهلاك الشاشة مطفأة" else "Screen Off Drain",
                        value = screenOffDrainStr,
                        accent = if (snap.drainRateScreenOffPctPerHour != null) LavenderAccent else TextSecondary,
                        modifier = Modifier.weight(1f)
                    )
                }

                val sotRateBucket = snap.drainRateScreenOnPctPerHour?.let { kotlin.math.round(it * 10.0) / 10.0 }
                val sotTimeBucket = snap.sotMs / 15_000L
                val sotSmoothedMs = remember(snap.isCharging, snap.currentPct) {
                    mutableStateOf<Long?>(null)
                }
                val sotEstText = remember(
                    sotRateBucket,
                    snap.currentPct,
                    snap.isCharging,
                    sotTimeBucket,
                    isAr
                ) {
                    val onRate = sotRateBucket
                    if (!snap.isCharging && onRate != null && onRate > 0.2 && snap.currentPct > 0 && snap.sotMs >= 300_000L) {
                        val rawMs = ((snap.currentPct / onRate) * 3_600_000.0).toLong().coerceAtLeast(0L)
                        val prev = sotSmoothedMs.value
                        val blendedMs = if (prev == null) {
                            rawMs
                        } else {
                            ((prev * 0.70) + (rawMs * 0.30)).toLong()
                        }
                        sotSmoothedMs.value = blendedMs
                        val roundedMinMs = ((blendedMs + 30_000L) / 60_000L) * 60_000L
                        val totalMins = roundedMinMs / 60_000L
                        val h = totalMins / 60L
                        val m = totalMins % 60L
                        if (isAr) String.format(Locale.US, "%d س %02d د", h, m)
                        else String.format(Locale.US, "%dh %02dm", h, m)
                    } else {
                        sotSmoothedMs.value = null
                        null
                    }
                }

                val fullRateBucket = snap.drainRatePctPerHour?.let { kotlin.math.round(it * 10.0) / 10.0 }
                val fullTimeBucket = snap.sessionElapsedMs / 15_000L
                val fullSmoothedMs = remember(snap.isCharging, snap.currentPct) {
                    mutableStateOf<Long?>(null)
                }
                val fullEstText = remember(
                    fullRateBucket,
                    snap.currentPct,
                    snap.isCharging,
                    fullTimeBucket,
                    isAr
                ) {
                    val rate = fullRateBucket
                    if (!snap.isCharging && rate != null && rate > 0.2 && snap.currentPct > 0 && snap.sessionElapsedMs >= 600_000L) {
                        val rawMs = ((snap.currentPct / rate) * 3_600_000.0).toLong().coerceAtLeast(0L)
                        val prev = fullSmoothedMs.value
                        val blendedMs = if (prev == null) {
                            rawMs
                        } else {
                            ((prev * 0.70) + (rawMs * 0.30)).toLong()
                        }
                        fullSmoothedMs.value = blendedMs
                        val roundedMinMs = ((blendedMs + 30_000L) / 60_000L) * 60_000L
                        val totalMins = roundedMinMs / 60_000L
                        val h = totalMins / 60L
                        val m = totalMins % 60L
                        if (isAr) String.format(Locale.US, "%d س %02d د", h, m)
                        else String.format(Locale.US, "%dh %02dm", h, m)
                    } else {
                        fullSmoothedMs.value = null
                        null
                    }
                }

                if (sotEstText != null || fullEstText != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (sotEstText != null) {
                            Text(
                                text = if (isAr)
                                    "تقدير وقت الشاشة المضاءة حتى 0%: $sotEstText"
                                else
                                    "Est. active screen time to 0%: $sotEstText",
                                color = CyanAccent,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = LocalTextStyle.current.copy(textDirection = textDir)
                            )
                        }
                        if (fullEstText != null) {
                            Text(
                                text = if (isAr)
                                    "التقدير الإجمالي المختلط حتى 0%: $fullEstText"
                                else
                                    "Blended overall estimate to 0%: $fullEstText",
                                color = TextSecondary,
                                fontSize = 11.5.sp,
                                style = LocalTextStyle.current.copy(textDirection = textDir)
                            )
                        }
                    }
                } else if (!snap.isCharging && snap.currentPct > 0) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (isAr)
                            "جارٍ جمع عينات كافية للتقدير (الحد الأدنى: 5 د شاشة أو 10 د جلسة)"
                        else
                            "Collecting samples for estimate (min: 5m SOT or 10m session)",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        style = LocalTextStyle.current.copy(textDirection = textDir)
                    )
                }
            }
        }

        if (!snap.hideUnsupportedTelemetry || snap.currentMa != null || snap.chargePeakCurrentMa != null) {
                Spacer(modifier = Modifier.height(12.dp))

                val speedInfo = remember(
                    snap.isCharging,
                    snap.currentMa,
                    snap.chargePeakCurrentMa,
                    snap.currentPct,
                    snap.currentTempC,
                    snap.alertEnabled,
                    snap.alertTargetPct,
                    isAr
                ) {
                    TrackerStore.analyzeChargingSpeed(snap)
                }
                val speedBadgeBg = when (speedInfo.tierCode) {
                    3 -> CyanMutedBg
                    2 -> GreenMutedBg
                    1 -> CyanMutedBg
                    0 -> CardBg
                    else -> AmberMutedBg
                }
                val speedBadgeColor = when (speedInfo.tierCode) {
                    3 -> CyanAccent
                    2 -> GreenAccent
                    1 -> LavenderAccent
                    0 -> TextSecondary
                    else -> AmberAccent
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = CardBg,
                    border = BorderStroke(1.dp, CardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    imageVector = Icons.Rounded.ElectricBolt,
                                    contentDescription = null,
                                    tint = speedBadgeColor,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = if (isAr) "سرعة الشحن ومراقبة تباطؤ التيار" else "Charging Speed & Throttling Monitor",
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.5.sp,
                                        style = LocalTextStyle.current.copy(textDirection = textDir)
                                    )
                                    Text(
                                        text = if (isAr)
                                            "تمييز الشحن القياسي/السريع ورصد انخفاض التيار"
                                        else
                                            "Standard vs Fast charge & current taper detection",
                                        color = TextSecondary,
                                        fontSize = 11.5.sp,
                                        style = LocalTextStyle.current.copy(textDirection = textDir)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = speedBadgeBg,
                                border = BorderStroke(1.dp, speedBadgeColor.copy(alpha = 0.65f))
                            ) {
                                Text(
                                    text = if (isAr) speedInfo.badgeAr else speedInfo.badgeEn,
                                    color = speedBadgeColor,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    maxLines = 1
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        val unavailShort = if (isAr) "غير مدعوم" else "Unsupported"
                        val liveMaStr = speedInfo.liveMa?.let { ma ->
                            val sign = if (ma > 0) "+" else ""
                            "‎$sign$ma mA"
                        } ?: "— ($unavailShort)"
                        val peakMaStr = speedInfo.peakMa?.let { ma ->
                            "‎+$ma mA"
                        } ?: (if (speedInfo.supported) "—" else "— ($unavailShort)")
                        val throttleStr = when {
                            !speedInfo.supported -> "— ($unavailShort)"
                            !snap.isCharging -> if (isAr) "غير متصل" else "Not Charging"
                            speedInfo.throttleReasonCode > 0 -> "‎-${speedInfo.dropPct}%"
                            else -> if (isAr) "مستقر" else "Steady"
                        }
                        val throttleAccent = when {
                            !speedInfo.supported || !snap.isCharging -> TextSecondary
                            speedInfo.throttleReasonCode > 0 -> AmberAccent
                            else -> GreenAccent
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AdvisorMetricPill(
                                label = if (isAr) "التيار اللحظي" else "Live Current",
                                value = liveMaStr,
                                accent = if (speedInfo.liveMa != null) speedBadgeColor else TextSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            AdvisorMetricPill(
                                label = if (isAr) "ذروة الجلسة" else "Session Peak",
                                value = peakMaStr,
                                accent = if (speedInfo.peakMa != null) CyanAccent else TextSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            AdvisorMetricPill(
                                label = if (isAr) "تباطؤ التيار" else "Current Taper",
                                value = throttleStr,
                                accent = throttleAccent,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = if (isAr) speedInfo.noteAr else speedInfo.noteEn,
                            color = if (speedInfo.throttleReasonCode > 0) AmberAccent else TextSecondary,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            style = LocalTextStyle.current.copy(textDirection = textDir)
                        )
                    }
                }

        }

        Spacer(modifier = Modifier.height(12.dp))

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = CardBg,
            border = BorderStroke(1.dp, CardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(GreenMutedBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Autorenew,
                            contentDescription = null,
                            tint = GreenAccent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = if (isAr) "دورات الشحن منذ استخدام التطبيق" else "Cycles Since App Install",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.5.sp
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = if (isAr)
                                "يُحتسب كل 100% استهلاك كـ 1.00 دورة كاملة"
                            else
                                "Every 100% battery drain counts as 1.00 full cycle",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                val appCyc = TrackerStore.formatDecimal(snap.appUsageCycles)
                Text(
                    text = if (isAr) "$appCyc دورة" else "$appCyc cyc",
                    color = GreenAccent,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp,
                    style = LocalTextStyle.current.copy(textDirection = textDir)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = CardBg,
            border = BorderStroke(1.dp, CardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(CardElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BatteryStd,
                                contentDescription = null,
                                tint = LavenderAccent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = if (isAr) "دورات الشحن منذ أول شحن للجهاز" else "Total Device Charge Cycles",
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.5.sp
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = if (snap.systemCycles != null) {
                                    if (isAr) "مقروءة مباشرة من نظام البطارية" else "Read directly from battery system"
                                } else {
                                    if (isAr) "تعذرت القراءة من النظام — الحساب من الرصيد المدخل" else "System read unavailable — calculated from manual base"
                                },
                                color = TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    val devCyc = TrackerStore.formatDecimal(snap.deviceCyclesTotal)
                    Text(
                        text = if (isAr) "$devCyc دورة" else "$devCyc cyc",
                        color = LavenderAccent,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        style = LocalTextStyle.current.copy(textDirection = textDir)
                    )
                }

                if (snap.systemCycles == null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        onClick = {
                            manualCyclesInput = if (snap.manualDeviceCyclesBase > 0.0)
                                TrackerStore.formatDecimal(snap.manualDeviceCyclesBase) else ""
                            showManualCyclesDialog = true
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = CardElevated,
                        border = BorderStroke(1.dp, LavenderAccent.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = null,
                                tint = LavenderAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isAr)
                                    "إدخال عدد دورات البطارية يدوياً والبدء بالحساب منها"
                                else
                                    "Enter initial battery cycles manually",
                                color = LavenderAccent,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = CardBg,
            border = BorderStroke(1.dp, CardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = GreenAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = if (isAr)
                                    "تنبيه وصول الشحن (${snap.alertTargetPct}%)"
                                else
                                    "Charge Target Alert (${snap.alertTargetPct}%)",
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Text(
                                text = if (isAr)
                                    "اختياري • مستمر حتى توقفه بنفسك"
                                else
                                    "Optional • continues until you stop it",
                                color = TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }

                    Switch(
                        checked = snap.alertEnabled,
                        onCheckedChange = {
                            TrackerStore.updateAlertSettings(context, enabled = it)
                            onRefresh()
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.Black,
                            checkedTrackColor = GreenAccent
                        )
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = if (isAr) "اختر نسبة الشحن المستهدفة:" else "Select target charge percentage:",
                    color = TextSecondary,
                    fontSize = 12.5.sp
                )

                Spacer(modifier = Modifier.height(8.dp))

                val targets = listOf(80, 85, 90, 95, 100)
                val isCustomTarget = snap.alertTargetPct !in targets
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    targets.forEach { pct ->
                        val selected = snap.alertTargetPct == pct
                        Surface(
                            onClick = {
                                TrackerStore.updateAlertSettings(context, targetPct = pct)
                                onRefresh()
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) GreenMutedBg else CardElevated,
                            border = BorderStroke(
                                1.dp,
                                if (selected) GreenAccent else CardBorder
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "$pct%",
                                color = if (selected) GreenAccent else TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                maxLines = 1,
                                softWrap = false,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 10.dp),
                                style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isCustomTarget) GreenMutedBg else CardElevated,
                    border = BorderStroke(1.dp, if (isCustomTarget) GreenAccent else CardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isAr)
                                "نسبة مخصصة (80% - 100%): ${snap.alertTargetPct}%"
                            else
                                "Custom target (80% - 100%): ${snap.alertTargetPct}%",
                            color = if (isCustomTarget) GreenAccent else TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            style = LocalTextStyle.current.copy(textDirection = textDir)
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    val nextPct = (snap.alertTargetPct - 1).coerceIn(80, 100)
                                    TrackerStore.updateAlertSettings(context, targetPct = nextPct)
                                    onRefresh()
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Remove,
                                    contentDescription = "Decrease",
                                    tint = GreenAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            Text(
                                text = "${snap.alertTargetPct}%",
                                color = GreenAccent,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.5.sp,
                                modifier = Modifier.padding(horizontal = 6.dp),
                                style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr)
                            )

                            IconButton(
                                onClick = {
                                    val nextPct = (snap.alertTargetPct + 1).coerceIn(80, 100)
                                    TrackerStore.updateAlertSettings(context, targetPct = nextPct)
                                    onRefresh()
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "Increase",
                                    tint = GreenAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = if (isAr) "نمط التنبيه:" else "Alert mode:",
                    color = TextSecondary,
                    fontSize = 12.5.sp
                )

                Spacer(modifier = Modifier.height(8.dp))

                AlertModeGrid2x2(
                    selectedMode = snap.alertMode,
                    isAr = isAr,
                    accent = AmberAccent,
                    mutedBg = AmberMutedBg,
                    onSelectMode = { modeId ->
                        TrackerStore.updateAlertSettings(context, mode = modeId)
                        onRefresh()
                    }
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CardElevated)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = GreenAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isAr)
                                "النغمة المختارة: ${snap.alertToneName}"
                            else
                                "Selected tone: ${snap.alertToneName}",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                    Text(
                        text = if (isAr) "تغيير" else "Change",
                        color = GreenAccent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .clickable {
                                val pickerTitle = if (isAr) "اختر نغمة تنبيه الشحن" else "Select Charge Alert Tone"
                                val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                    putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
                                    putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, pickerTitle)
                                }
                                ringtoneLauncher.launch(intent)
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        val advisor = remember(
            snap.chargeSessions,
            snap.alertEnabled,
            snap.alertTargetPct,
            snap.tempAlertEnabled,
            snap.currentTempC,
            snap.smartPlugEnabled,
            snap.broadcastEnabled
        ) {
            TrackerStore.computeBatteryAdvisor(snap)
        }
        val advisorColor = when (advisor.level) {
            3 -> GreenAccent
            2 -> CyanAccent
            1 -> AmberAccent
            0 -> RedAccent
            else -> LavenderAccent
        }
        val advisorMutedBg = when (advisor.level) {
            3 -> GreenMutedBg
            2 -> CyanMutedBg
            1 -> AmberMutedBg
            0 -> RedMutedBg
            else -> CardElevated
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = CardBg,
            border = BorderStroke(1.dp, CardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = AmberAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            val threshFmt = TrackerStore.formatTemp(snap.tempAlertThresholdC)
                            Text(
                                text = if (isAr)
                                    "تنبيه ارتفاع حرارة الشحن ($threshFmt)"
                                else
                                    "Charging Heat Alert ($threshFmt)",
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.5.sp,
                                style = LocalTextStyle.current.copy(textDirection = textDir)
                            )
                            Text(
                                text = if (isAr)
                                    "اختياري • مستمر حتى توقفه بنفسك عند تجاوز الحد"
                                else
                                    "Optional • continues until you stop it when exceeded",
                                color = TextSecondary,
                                fontSize = 11.5.sp,
                                style = LocalTextStyle.current.copy(textDirection = textDir)
                            )
                        }
                    }
                    Switch(
                        checked = snap.tempAlertEnabled,
                        onCheckedChange = {
                            TrackerStore.updateTempAlertSettings(context, enabled = it)
                            onRefresh()
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.Black,
                            checkedTrackColor = AmberAccent
                        )
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                val tempPresets = listOf(35.0f, 38.0f, 40.0f, 42.0f, 45.0f)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    tempPresets.forEach { preset ->
                        val selected = kotlin.math.abs(snap.tempAlertThresholdC - preset) < 0.1f
                        Surface(
                            onClick = {
                                TrackerStore.updateTempAlertSettings(context, thresholdC = preset)
                                onRefresh()
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) AmberMutedBg else CardElevated,
                            border = BorderStroke(1.dp, if (selected) AmberAccent else CardBorder),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "‎${preset.toInt()}°C",
                                color = if (selected) AmberAccent else TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                maxLines = 1,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 8.dp),
                                style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CardElevated,
                    border = BorderStroke(1.dp, CardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable {
                                customTempInput = String.format(Locale.US, "%.1f", snap.tempAlertThresholdC)
                                showCustomTempDialog = true
                            }
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, tint = AmberAccent, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (isAr) "درجة مخصصة (اضغط للتعديل)" else "Custom temp (tap to edit)",
                                color = TextSecondary,
                                fontSize = 11.5.sp,
                                style = LocalTextStyle.current.copy(textDirection = textDir)
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    val next = ((snap.tempAlertThresholdC - 0.5f) * 2f).toInt() / 2f
                                    TrackerStore.updateTempAlertSettings(context, thresholdC = next.coerceIn(10.0f, 70.0f))
                                    onRefresh()
                                },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = null, tint = AmberAccent, modifier = Modifier.size(17.dp))
                            }
                            Text(
                                text = TrackerStore.formatTemp(snap.tempAlertThresholdC),
                                color = AmberAccent,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                modifier = Modifier
                                    .clickable {
                                        customTempInput = String.format(Locale.US, "%.1f", snap.tempAlertThresholdC)
                                        showCustomTempDialog = true
                                    }
                                    .padding(horizontal = 6.dp),
                                style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr)
                            )
                            IconButton(
                                onClick = {
                                    val next = ((snap.tempAlertThresholdC + 0.5f) * 2f).toInt() / 2f
                                    TrackerStore.updateTempAlertSettings(context, thresholdC = next.coerceIn(10.0f, 70.0f))
                                    onRefresh()
                                },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = AmberAccent, modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = if (isAr) "نمط تنبيه الحرارة:" else "Heat alert mode:",
                    color = TextSecondary,
                    fontSize = 12.sp
                )

                Spacer(modifier = Modifier.height(8.dp))

                AlertModeGrid2x2(
                    selectedMode = snap.tempAlertMode,
                    isAr = isAr,
                    accent = AmberAccent,
                    mutedBg = AmberMutedBg,
                    onSelectMode = { modeId ->
                        TrackerStore.updateTempAlertSettings(context, mode = modeId)
                        onRefresh()
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CardElevated)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = AmberAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isAr)
                                "نغمة الحرارة: ${snap.tempAlertToneName}"
                            else
                                "Heat tone: ${snap.tempAlertToneName}",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                    Text(
                        text = if (isAr) "تغيير" else "Change",
                        color = AmberAccent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .clickable {
                                val pickerTitle = if (isAr) "اختر نغمة تنبيه الحرارة" else "Select Heat Alert Tone"
                                val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                    putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
                                    putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, pickerTitle)
                                }
                                tempRingtoneLauncher.launch(intent)
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = CardBorder, thickness = 1.dp)
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Rounded.HealthAndSafety,
                            contentDescription = null,
                            tint = advisorColor,
                            modifier = Modifier.size(21.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = if (isAr) "مستشار ومؤشر الحفاظ على البطارية" else "Battery Care Advisor",
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.5.sp,
                                style = LocalTextStyle.current.copy(textDirection = textDir)
                            )
                            Text(
                                text = if (isAr) advisor.summaryAr else advisor.summaryEn,
                                color = TextSecondary,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                style = LocalTextStyle.current.copy(textDirection = textDir)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = advisorMutedBg,
                        border = BorderStroke(1.dp, advisorColor.copy(alpha = 0.7f))
                    ) {
                        Text(
                            text = if (advisor.hasData) "${advisor.score}/100" else if (isAr) "قيد التجميع" else "Pending",
                            color = advisorColor,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = if (advisor.hasData) 14.sp else 11.5.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            style = LocalTextStyle.current.copy(textDirection = if (advisor.hasData) TextDirection.Ltr else textDir)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AdvisorMetricPill(
                        label = if (isAr) "توقف صحي" else "80-86% Stops",
                        value = "${advisor.optimalStopsCount}",
                        accent = GreenAccent,
                        modifier = Modifier.weight(1f)
                    )
                    AdvisorMetricPill(
                        label = if (isAr) "شحن 100%" else "100% Charges",
                        value = "${advisor.fullStopsCount}",
                        accent = if (advisor.fullStopsCount > 0) AmberAccent else TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    AdvisorMetricPill(
                        label = if (isAr) "متوسط الحرارة" else "Avg Charge °C",
                        value = String.format(Locale.US, "%.1f°C", advisor.avgChargePeakTempC),
                        accent = if (advisor.avgChargePeakTempC >= 39f) RedAccent else CyanAccent,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AdvisorMetricPill(
                        label = if (isAr) "تفريغ <20%" else "Deep <20%",
                        value = "${advisor.deepDischargeCount}",
                        accent = if (advisor.deepDischargeCount > 0) AmberAccent else GreenAccent,
                        modifier = Modifier.weight(1f)
                    )
                    AdvisorMetricPill(
                        label = if (isAr) "بقاء 100%" else "Hold 100%",
                        value = TrackerStore.formatHms(advisor.hold100DurationMs),
                        accent = if (advisor.hold100DurationMs >= 900_000L) AmberAccent else CyanAccent,
                        modifier = Modifier.weight(1f)
                    )
                }

                val tipsList = if (isAr) advisor.tipsAr else advisor.tipsEn
                if (tipsList.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = CardElevated,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(11.dp)) {
                            tipsList.forEachIndexed { idx, tip ->
                                Row(verticalAlignment = Alignment.Top) {
                                    Icon(
                                        imageVector = Icons.Rounded.TipsAndUpdates,
                                        contentDescription = null,
                                        tint = advisorColor,
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = tip,
                                        color = TextPrimary,
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp,
                                        style = LocalTextStyle.current.copy(textDirection = textDir)
                                    )
                                }
                                if (idx < tipsList.lastIndex) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = CardBg,
            border = BorderStroke(1.dp, CardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = AmberAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = if (isAr) "سجل التنبيهات والأحداث الحرجة" else "Critical Alerts & Events Log",
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Text(
                                text = if (isAr)
                                    "توثيق الوصول للنسبة المستهدفة، ارتفاع الحرارة، والتفريغ العميق"
                                else
                                    "Logs target charge hits, high temperature, and deep discharge",
                                color = TextSecondary,
                                fontSize = 11.5.sp
                            )
                        }
                    }

                    if (snap.alertEvents.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = RedMutedBg,
                            border = BorderStroke(1.dp, RedAccent.copy(alpha = 0.55f)),
                            modifier = Modifier.clickable {
                                TrackerStore.clearAllAlertEvents(context)
                                onRefresh()
                            }
                        ) {
                            Text(
                                text = if (isAr) "مسح الكل" else "Clear All",
                                color = RedAccent,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (snap.alertEvents.isEmpty()) {
                    Text(
                        text = if (isAr)
                            "لا توجد تنبيهات أو أحداث حرجة مسجلة حتى الآن."
                        else
                            "No critical alerts or events logged yet.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                } else {
                    snap.alertEvents.take(8).forEach { ev ->
                        val evAccent = when (ev.type) {
                            "HIGH_TEMP", "DEEP_DISCHARGE" -> RedAccent
                            "HOLD_100_15M" -> AmberAccent
                            else -> GreenAccent
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = CardElevated,
                            border = BorderStroke(1.dp, CardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isAr) ev.titleAr else ev.titleEn,
                                        color = evAccent,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    val evTempTxt = TrackerStore.formatTemp(ev.tempC)
                                    Text(
                                        text = if (isAr)
                                            "${ev.timestamp} • البطارية ${ev.batteryPct}% • الحرارة $evTempTxt"
                                        else
                                            "${ev.timestamp} • Battery ${ev.batteryPct}% • Temp $evTempTxt",
                                        color = TextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                IconButton(
                                    onClick = {
                                        TrackerStore.deleteAlertEvent(context, ev.id)
                                        onRefresh()
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = null,
                                        tint = TextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = CardBg,
            border = BorderStroke(1.dp, CardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = GreenAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isAr)
                                "ملخص جلسات الشحن (${snap.chargeSessions.size})"
                            else
                                "Charge Sessions Summary (${snap.chargeSessions.size})",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }
                    val hasSavedChargeSessions = snap.chargeSessions.any { !it.isActive }
                    if (hasSavedChargeSessions) {
                        Surface(
                            onClick = { showClearAllChargeSessionsDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            color = RedMutedBg,
                            border = BorderStroke(1.dp, RedAccent.copy(alpha = 0.6f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteSweep,
                                    contentDescription = null,
                                    tint = RedAccent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isAr) "حذف الكل" else "Clear All",
                                    color = RedAccent,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (snap.chargeSessions.isEmpty()) {
                    Text(
                        text = if (isAr)
                            "سيظهر هنا ملخص كل جلسة شحن (نطاق النسبة، المدة الزمنية المستغرقة، وحساب الدورات الجزئية مثل 20% إلى 95% = 0.75 دورة)."
                        else
                            "Charging sessions appear here with percentage range, elapsed charge duration, and fractional cycles (e.g., 20% to 95% = 0.75 cycles).",
                        color = TextSecondary,
                        fontSize = 12.5.sp,
                        lineHeight = 19.sp,
                        style = LocalTextStyle.current.copy(textDirection = textDir)
                    )
                } else {
                    snap.chargeSessions.take(5).forEach { cs ->
                        val cycStr = TrackerStore.formatDecimal(cs.cycleImpact)
                        val durStr = TrackerStore.formatHms(cs.durationMs)
                        val tempStr = String.format(Locale.US, "%.1f °C", cs.maxTempC)
                        val rangeStr = if (isAr)
                            "${cs.startPct}% ← ${cs.endPct}% (+${cs.gainedPct}%)"
                        else
                            "${cs.startPct}% → ${cs.endPct}% (+${cs.gainedPct}%)"

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = CardElevated,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = rangeStr,
                                        color = GreenAccent,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr)
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = cs.timestamp,
                                            color = if (cs.isActive) AmberAccent else TextSecondary,
                                            fontSize = 11.5.sp,
                                            fontWeight = if (cs.isActive) FontWeight.Bold else FontWeight.Normal,
                                            style = LocalTextStyle.current.copy(textDirection = textDir)
                                        )
                                        if (!cs.isActive) {
                                            Spacer(modifier = Modifier.width(4.dp))
                                            IconButton(
                                                onClick = { pendingDeleteChargeSession = cs },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = if (isAr) "حذف جلسة الشحن" else "Delete charge session",
                                                    tint = AmberAccent,
                                                    modifier = Modifier.size(17.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = if (isAr)
                                        "مدة الشحن: $durStr  •  الدورة: $cycStr دورة"
                                    else
                                        "Charge time: $durStr  •  Cycles: $cycStr cyc",
                                    color = TextPrimary,
                                    fontSize = 12.5.sp,
                                    style = LocalTextStyle.current.copy(textDirection = textDir)
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (isAr)
                                        "ذروة الحرارة أثناء الشحن: $tempStr"
                                    else
                                        "Peak charge temp: $tempStr",
                                    color = TextSecondary,
                                    fontSize = 12.sp,
                                    style = LocalTextStyle.current.copy(textDirection = textDir)
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = {
                try {
                    val sb = StringBuilder()
                    sb.appendLine(
                        if (isAr) "SOT Tracker - التقرير الشامل لصحة البطارية والجلسات"
                        else "SOT Tracker - Complete Battery & Sessions Report"
                    )
                    val curMaExport = snap.currentMa?.let { ma -> "${if (ma > 0) "+" else ""}${ma}mA" } ?: (if (isAr) "غير مدعوم" else "Unsupported")
                    val drainExport = snap.drainRatePctPerHour?.let { String.format(Locale.US, "%.1f%%/h", it) } ?: "N/A"
                    val onDrainExp = snap.drainRateScreenOnPctPerHour?.let { String.format(Locale.US, "%.1f%%/h", it) } ?: "N/A"
                    val offDrainExp = snap.drainRateScreenOffPctPerHour?.let { String.format(Locale.US, "%.1f%%/h", it) } ?: "N/A"
                    sb.appendLine(
                        if (isAr)
                            "الحالة الفيزيائية: ${snap.currentPct}% | الحرارة: ${String.format(Locale.US, "%.1f°C", snap.currentTempC)} | الجهد: ${snap.voltageV?.let { String.format(Locale.US, "%.2fV", it) } ?: (if (isAr) "غير مدعوم" else "Unsupported")} | التيار: $curMaExport | الصحة: ${TrackerStore.healthLabel(snap.healthCode, true)} | معدل الاستهلاك: $drainExport (شاشة مضاءة: $onDrainExp | مطفأة: $offDrainExp)"
                        else
                            "Telemetry: ${snap.currentPct}% | Temp: ${String.format(Locale.US, "%.1f°C", snap.currentTempC)} | Voltage: ${String.format(Locale.US, "%.2fV", snap.voltageV)} | Current: $curMaExport | Health: ${TrackerStore.healthLabel(snap.healthCode, false)} | Drain: $drainExport"
                    )
                    sb.appendLine(
                        if (isAr)
                            "رصد التفريغ (<20%): ${snap.deepDischargeCount} مرة | البقاء عند 100%: ${TrackerStore.formatHms(snap.hold100DurationMs)}"
                        else
                            "Deep Discharge (<20%): ${snap.deepDischargeCount} | 100% Hold Time: ${TrackerStore.formatHms(snap.hold100DurationMs)}"
                    )
                    val speedExp = TrackerStore.analyzeChargingSpeed(snap)
                    sb.appendLine(
                        if (isAr)
                            "سرعة الشحن وتباطؤ التيار: ${speedExp.badgeAr} | الذروة: ${speedExp.peakMa?.let { "${it}mA" } ?: "غير مدعوم"}"
                        else
                            "Charging Speed & Taper: ${speedExp.badgeEn} | Peak: ${speedExp.peakMa?.let { "${it}mA" } ?: "Unsupported"}"
                    )
                    sb.appendLine("======================================")

                    val advExport = TrackerStore.computeBatteryAdvisor(snap)
                    sb.appendLine(
                        if (isAr) "أولاً: مؤشرات مستشار صحة البطارية"
                        else "1. Battery Health Advisor Indicators"
                    )
                    sb.appendLine("--------------------------------------")
                    val advGradeAr = when (advExport.level) {
                        3 -> "ممتاز"
                        2 -> "جيد جداً"
                        1 -> "يحتاج انتباه"
                        0 -> "مرتفع الإجهاد"
                        else -> "قيد التجميع"
                    }
                    val advGradeEn = when (advExport.level) {
                        3 -> "Optimal"
                        2 -> "Very Good"
                        1 -> "Needs Attention"
                        0 -> "High Stress"
                        else -> "Collecting Data"
                    }
                    val avgChargeTempExp = String.format(Locale.US, "%.1f°C", advExport.avgChargePeakTempC)
                    if (isAr) {
                        sb.appendLine("تقييم العناية بالبطارية: ${advExport.score}/100 ($advGradeAr)")
                        sb.appendLine("الشحنات المحللة: ${advExport.totalAnalyzedCharges} | توقف مثالي (≤85%): ${advExport.optimalStopsCount} | شحن كامل (≥95%): ${advExport.fullStopsCount}")
                        sb.appendLine("نوبات التفريغ العميق (<20%): ${advExport.deepDischargeCount} | نوبات البقاء عند 100% (≥15د): ${advExport.hold100EpisodesCount} (إجمالي: ${TrackerStore.formatHms(advExport.hold100DurationMs)})")
                        sb.appendLine("متوسط ذروة الحرارة أثناء الشحن: $avgChargeTempExp")
                        sb.appendLine("الخلاصة التشخيصية: ${advExport.summaryAr}")
                        advExport.tipsAr.forEachIndexed { idx, tip ->
                            sb.appendLine("• توصية ${idx + 1}: $tip")
                        }
                    } else {
                        sb.appendLine("Battery Care Score: ${advExport.score}/100 ($advGradeEn)")
                        sb.appendLine("Analyzed Charges: ${advExport.totalAnalyzedCharges} | Optimal Stops (<=85%): ${advExport.optimalStopsCount} | Full Charges (>=95%): ${advExport.fullStopsCount}")
                        sb.appendLine("Deep Discharges (<20%): ${advExport.deepDischargeCount} | 100% Hold Episodes (>=15m): ${advExport.hold100EpisodesCount} (Total: ${TrackerStore.formatHms(advExport.hold100DurationMs)})")
                        sb.appendLine("Avg Charge Peak Temp: $avgChargeTempExp")
                        sb.appendLine("Diagnostic Summary: ${advExport.summaryEn}")
                        advExport.tipsEn.forEachIndexed { idx, tip ->
                            sb.appendLine("• Tip ${idx + 1}: $tip")
                        }
                    }

                    sb.appendLine("======================================")
                    sb.appendLine(
                        if (isAr) "ثانياً: سجل التنبيهات والأحداث الحرجة (${snap.alertEvents.size})"
                        else "2. Critical Alerts & Events Log (${snap.alertEvents.size})"
                    )
                    sb.appendLine("--------------------------------------")
                    if (snap.alertEvents.isEmpty()) {
                        sb.appendLine(if (isAr) "لا توجد تنبيهات أو أحداث حرجة مسجلة بعد." else "No critical alerts or events recorded yet.")
                    } else {
                        snap.alertEvents.forEachIndexed { idx, ev ->
                            val evTemp = String.format(Locale.US, "%.1f°C", ev.tempC)
                            if (isAr) {
                                sb.appendLine("#${idx + 1} | ${ev.timestamp} | ${ev.titleAr}")
                                sb.appendLine("نسبة البطارية: ${ev.batteryPct}% | الحرارة: $evTemp | العتبة: ${ev.thresholdValue}")
                            } else {
                                sb.appendLine("#${idx + 1} | ${ev.timestamp} | ${ev.titleEn}")
                                sb.appendLine("Battery: ${ev.batteryPct}% | Temp: $evTemp | Threshold: ${ev.thresholdValue}")
                            }
                            sb.appendLine("--------------------------------------")
                        }
                    }

                    sb.appendLine("======================================")
                    sb.appendLine(
                        if (isAr) "ثالثاً: السجل التاريخي للجلسات (${snap.historyLogs.size})"
                        else "3. Session History Logs (${snap.historyLogs.size})"
                    )
                    sb.appendLine("--------------------------------------")
                    if (snap.historyLogs.isEmpty()) {
                        sb.appendLine(if (isAr) "لا توجد جلسات محفوظة في السجل التاريخي." else "No saved sessions in history yet.")
                    } else {
                        snap.historyLogs.forEachIndexed { idx, entry ->
                            sb.appendLine("#${idx + 1} | ${entry.timestamp}")
                            sb.appendLine(if (isAr) "الملاحظة: ${entry.note}" else "Note: ${entry.note}")
                            sb.appendLine("SOT: ${TrackerStore.formatHms(entry.sotMs)} | Off: ${TrackerStore.formatHms(entry.offMs)}")
                            val cStr = TrackerStore.formatDecimal(entry.consumedCycles)
                            val tStr = String.format(Locale.US, "%.1f°C", entry.maxTempC)
                            if (isAr) {
                                sb.appendLine("المستهلك من الدورة: $cStr دورة (${entry.startPct}% -> ${entry.endPct}%) | ذروة الحرارة: $tStr")
                            } else {
                                sb.appendLine("Consumed: $cStr cycles (${entry.startPct}% -> ${entry.endPct}%) | Peak Temp: $tStr")
                            }
                            sb.appendLine("--------------------------------------")
                        }
                        val exportStats = TrackerStore.computeHistoryStats(snap.historyLogs)
                        val avgT = String.format(Locale.US, "%.1f°C", exportStats.avgPeakTempC)
                        val totCyc = TrackerStore.formatDecimal(exportStats.totalConsumedCycles)
                        sb.appendLine(
                            if (isAr)
                                "ملخص السجل التاريخي: ${exportStats.sessionCount} جلسات | إجمالي SOT: ${TrackerStore.formatHms(exportStats.totalSotMs)} | متوسط الذروة: $avgT | إجمالي الدورات: $totCyc"
                            else
                                "History Summary: ${exportStats.sessionCount} sessions | Total SOT: ${TrackerStore.formatHms(exportStats.totalSotMs)} | Avg Peak Temp: $avgT | Total Cycles: $totCyc"
                        )
                    }

                    sb.appendLine("======================================")
                    sb.appendLine(
                        if (isAr) "رابعاً: جلسات الشحن (${snap.chargeSessions.size})"
                        else "4. Charge Sessions (${snap.chargeSessions.size})"
                    )
                    sb.appendLine("--------------------------------------")
                    if (snap.chargeSessions.isEmpty()) {
                        sb.appendLine(if (isAr) "لا توجد جلسات شحن مسجلة بعد." else "No charge sessions recorded yet.")
                    } else {
                        snap.chargeSessions.forEachIndexed { idx, cs ->
                            val cycStr = TrackerStore.formatDecimal(cs.cycleImpact)
                            val durStr = TrackerStore.formatHms(cs.durationMs)
                            val tempStr = String.format(Locale.US, "%.1f°C", cs.maxTempC)
                            if (isAr) {
                                sb.appendLine("#${idx + 1} | ${cs.timestamp} | من ${cs.startPct}% إلى ${cs.endPct}% (+${cs.gainedPct}%)")
                                sb.appendLine("مدة الشحن: $durStr | الدورة: $cycStr دورة | ذروة الحرارة: $tempStr")
                            } else {
                                sb.appendLine("#${idx + 1} | ${cs.timestamp} | ${cs.startPct}% -> ${cs.endPct}% (+${cs.gainedPct}%)")
                                sb.appendLine("Duration: $durStr | Cycles: $cycStr cyc | Peak Temp: $tempStr")
                            }
                            sb.appendLine("--------------------------------------")
                        }
                    }
                    val file = File(context.cacheDir, "SOT_Tracker_History.txt")
                    file.writeText(sb.toString(), Charsets.UTF_8)
                    val fileUri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file
                    )
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_STREAM, fileUri)
                        putExtra(
                            Intent.EXTRA_SUBJECT,
                            if (isAr) "السجل التاريخي - SOT Tracker" else "SOT Tracker Session History"
                        )
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    val chooserTitle = if (isAr) "مشاركة ملف السجل التاريخي" else "Share Session History File"
                    context.startActivity(Intent.createChooser(shareIntent, chooserTitle))
                } catch (e: Exception) {
                    val err = if (isAr) "تعذر تصدير السجل: ${e.message}" else "Failed to export history: ${e.message}"
                    Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                }
            },
            colors = ButtonDefaults.buttonColors(
                containerColor = LavenderAccent,
                contentColor = Color.Black
            ),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Icon(Icons.Rounded.IosShare, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isAr) "تصدير ومشاركة جميع الجلسات" else "Export & Share All Sessions",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = CardBg,
            border = BorderStroke(1.dp, CardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = LavenderAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isAr)
                            "السجل التاريخي للجلسات (${snap.historyLogs.size})"
                        else
                            "Session History (${snap.historyLogs.size})",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (snap.historyLogs.isEmpty()) {
                    Text(
                        text = if (isAr)
                            "لا توجد سجلات محفوظة بعد. عند الضغط على زر «تصفير» في الأعلى وكتابة ملاحظتك، ستُحفظ الجلسة هنا تلقائياً."
                        else
                            "No saved sessions yet. Tap 'Reset' at the top and add a note to archive your current session here.",
                        color = TextSecondary,
                        fontSize = 12.5.sp,
                        lineHeight = 19.sp
                    )
                } else {
                    val histStats = remember(snap.historyLogs) { TrackerStore.computeHistoryStats(snap.historyLogs) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AdvisorMetricPill(
                            label = if (isAr) "إجمالي الشاشة" else "Total SOT",
                            value = TrackerStore.formatHms(histStats.totalSotMs),
                            accent = GreenAccent,
                            modifier = Modifier.weight(1f)
                        )
                        AdvisorMetricPill(
                            label = if (isAr) "متوسط الذروة" else "Avg Peak °C",
                            value = String.format(Locale.US, "%.1f°C", histStats.avgPeakTempC),
                            accent = AmberAccent,
                            modifier = Modifier.weight(1f)
                        )
                        AdvisorMetricPill(
                            label = if (isAr) "إجمالي الدورات" else "Total Cycles",
                            value = TrackerStore.formatDecimal(histStats.totalConsumedCycles),
                            accent = LavenderAccent,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = historySearchQuery,
                        onValueChange = { historySearchQuery = it },
                        placeholder = {
                            Text(
                                text = if (isAr) "ابحث في الملاحظات أو التاريخ..." else "Search notes or dates...",
                                fontSize = 12.sp
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Rounded.Search, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                        },
                        trailingIcon = {
                            if (historySearchQuery.isNotEmpty()) {
                                IconButton(onClick = { historySearchQuery = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = LocalTextStyle.current.copy(fontSize = 12.5.sp, textDirection = textDir)
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    val filterOptions = if (isAr) {
                        listOf(0 to "الكل", 1 to "حرارة ≥38°C", 2 to "دورة ≥0.5")
                    } else {
                        listOf(0 to "All", 1 to "Temp ≥38°C", 2 to "≥0.5 cyc")
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        filterOptions.forEach { (fid, flabel) ->
                            val active = historyFilterMode == fid
                            Surface(
                                onClick = { historyFilterMode = fid },
                                shape = RoundedCornerShape(10.dp),
                                color = if (active) GreenMutedBg else CardElevated,
                                border = BorderStroke(1.dp, if (active) GreenAccent else CardBorder),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = flabel,
                                    color = if (active) GreenAccent else TextSecondary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.5.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 7.dp),
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    val filteredLogs = remember(snap.historyLogs, historySearchQuery, historyFilterMode) {
                        val q = historySearchQuery.trim().lowercase(Locale.ROOT)
                        snap.historyLogs.filter { entry ->
                            val matchesQuery = q.isEmpty() ||
                                entry.note.lowercase(Locale.ROOT).contains(q) ||
                                entry.timestamp.lowercase(Locale.ROOT).contains(q)
                            val matchesFilter = when (historyFilterMode) {
                                1 -> entry.maxTempC >= 38.0f
                                2 -> entry.consumedCycles >= 0.5
                                else -> true
                            }
                            matchesQuery && matchesFilter
                        }
                    }

                    if (filteredLogs.isEmpty()) {
                        Text(
                            text = if (isAr) "لا توجد جلسات مطابقة للبحث أو التصفية." else "No sessions match your search or filter.",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(vertical = 8.dp),
                            style = LocalTextStyle.current.copy(textDirection = textDir)
                        )
                    }

                    filteredLogs.forEach { item ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = CardElevated,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = item.note,
                                        color = GreenAccent,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        modifier = Modifier.weight(1f),
                                        style = LocalTextStyle.current.copy(textDirection = textDir)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = item.timestamp,
                                        color = TextSecondary,
                                        fontSize = 11.5.sp,
                                        style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    IconButton(
                                        onClick = { pendingDeleteEntry = item },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = if (isAr) "حذف السجل" else "Delete log",
                                            tint = AmberAccent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "SOT: ${TrackerStore.formatHms(item.sotMs)}  •  Off: ${TrackerStore.formatHms(item.offMs)}",
                                    color = TextPrimary,
                                    fontSize = 12.5.sp,
                                    style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr)
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                val peakTempFormatted = String.format(Locale.US, "%.1f °C", item.maxTempC)
                                val cycFormatted = TrackerStore.formatDecimal(item.consumedCycles)
                                Text(
                                    text = if (isAr)
                                        "المستهلك: $cycFormatted دورة (${item.startPct}% ← ${item.endPct}%)"
                                    else
                                        "Consumed: $cycFormatted cycles (${item.startPct}% → ${item.endPct}%)",
                                    color = TextSecondary,
                                    fontSize = 12.sp,
                                    style = LocalTextStyle.current.copy(textDirection = textDir)
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (isAr)
                                        "ذروة الحرارة: $peakTempFormatted"
                                    else
                                        "Peak Temp: $peakTempFormatted",
                                    color = TextSecondary,
                                    fontSize = 12.sp,
                                    style = LocalTextStyle.current.copy(textDirection = textDir)
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = CardBg,
            border = BorderStroke(1.dp, CardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.dp, horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "SOT Tracker : Developed by IbnAlHaythamLab  -  2026 ©",
                        color = TextSecondary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr)
                    )
                }
            }
        }




        } else {
        Spacer(modifier = Modifier.height(12.dp))

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = CardBg,
            border = BorderStroke(1.dp, CardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Power,
                        contentDescription = null,
                        tint = CyanAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = if (isAr) "المقبس الذكي والأتمتة التلقائية" else "Smart Plug & Automation",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            style = LocalTextStyle.current.copy(textDirection = textDir)
                        )
                        Text(
                            text = if (isAr)
                                "إرسال إشارة عند الوصول لـ ${snap.alertTargetPct}% (MacroDroid / Tasker / مقبس ذكي)"
                            else
                                "Trigger automation at ${snap.alertTargetPct}% (MacroDroid / Tasker / Smart Plug)",
                            color = TextSecondary,
                            fontSize = 11.5.sp,
                            style = LocalTextStyle.current.copy(textDirection = textDir)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isAr) "بث إشارة نظامية (Broadcast Intent)" else "System Broadcast Intent",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            style = LocalTextStyle.current.copy(textDirection = textDir)
                        )
                        Text(
                            text = SmartAutomationManager.ACTION_CHARGE_TARGET_REACHED,
                            color = CyanAccent,
                            fontSize = 11.sp,
                            style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr)
                        )
                    }
                    Switch(
                        checked = snap.broadcastEnabled,
                        onCheckedChange = {
                            TrackerStore.updateAutomationSettings(context, broadcastEnabled = it)
                            onRefresh()
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.Black,
                            checkedTrackColor = CyanAccent
                        )
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = if (isAr)
                        "المتغيرات المرسلة (Extras): battery_pct, target_pct, is_charging, temperature_c"
                    else
                        "Included Extras: battery_pct, target_pct, is_charging, temperature_c",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr)
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            cm.setPrimaryClip(
                                android.content.ClipData.newPlainText(
                                    "SOTTracker Action",
                                    SmartAutomationManager.ACTION_CHARGE_TARGET_REACHED
                                )
                            )
                            val msg = if (isAr) "تم نسخ اسم الإشارة (Action)" else "Broadcast Action copied"
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = CardElevated,
                        border = BorderStroke(1.dp, CardBorder),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 9.dp, horizontal = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isAr) "نسخ الإشارة" else "Copy Action",
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            SmartAutomationManager.sendTargetReachedBroadcast(
                                context = context,
                                batteryPct = snap.currentPct,
                                targetPct = snap.alertTargetPct,
                                isCharging = snap.isCharging,
                                tempC = snap.currentTempC,
                                isTest = true
                            )
                            val msg = if (isAr) "تم إرسال بث تجريبي بنجاح" else "Test broadcast sent"
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = CyanMutedBg,
                        border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.6f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 9.dp, horizontal = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isAr) "اختبار البث" else "Test Broadcast",
                                color = CyanAccent,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = CardBorder, thickness = 1.dp)
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isAr) "ربط مباشر مع المقبس الذكي (Webhook)" else "Direct Smart Plug (Webhook)",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            style = LocalTextStyle.current.copy(textDirection = textDir)
                        )
                        Text(
                            text = if (isAr)
                                "يرسل أمر HTTP لفصل الشاحن تلقائياً (Shelly / Home Assistant / IFTTT)"
                            else
                                "Sends HTTP command to cut charger power (Shelly / Home Assistant / IFTTT)",
                            color = TextSecondary,
                            fontSize = 11.5.sp,
                            style = LocalTextStyle.current.copy(textDirection = textDir)
                        )
                    }
                    Switch(
                        checked = snap.smartPlugEnabled,
                        onCheckedChange = {
                            TrackerStore.updateAutomationSettings(context, smartPlugEnabled = it)
                            onRefresh()
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.Black,
                            checkedTrackColor = GreenAccent
                        )
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("POST", "GET").forEach { m ->
                        val selected = snap.smartPlugMethod.equals(m, ignoreCase = true)
                        Surface(
                            onClick = {
                                TrackerStore.updateAutomationSettings(context, smartPlugMethod = m)
                                onRefresh()
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) GreenMutedBg else CardElevated,
                            border = BorderStroke(1.dp, if (selected) GreenAccent else CardBorder),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "HTTP $m",
                                color = if (selected) GreenAccent else TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 8.dp),
                                style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = smartPlugUrlInput,
                    onValueChange = { smartPlugUrlInput = it },
                    label = { Text(if (isAr) "رابط أمر فصل المقبس (URL)" else "Smart Plug Webhook URL", fontSize = 12.sp) },
                    placeholder = { Text("http://192.168.1.50/relay/0?turn=off", fontSize = 11.5.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = LocalTextStyle.current.copy(fontSize = 12.5.sp, textDirection = TextDirection.Ltr)
                )

                if (snap.smartPlugMethod.equals("POST", ignoreCase = true)) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = smartPlugPayloadInput,
                        onValueChange = { smartPlugPayloadInput = it },
                        label = { Text(if (isAr) "بيانات JSON (اختياري)" else "JSON Payload (optional)", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = LocalTextStyle.current.copy(fontSize = 11.5.sp, textDirection = TextDirection.Ltr)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = {
                            TrackerStore.updateAutomationSettings(
                                context,
                                smartPlugUrl = smartPlugUrlInput,
                                smartPlugPayload = smartPlugPayloadInput
                            )
                            onRefresh()
                            val msg = if (isAr) "تم حفظ إعدادات المقبس الذكي" else "Smart plug settings saved"
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = CardElevated,
                        border = BorderStroke(1.dp, GreenAccent.copy(alpha = 0.55f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 9.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null, tint = GreenAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isAr) "حفظ الإعداد" else "Save Config",
                                color = GreenAccent,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            if (!smartPlugTesting) {
                                TrackerStore.updateAutomationSettings(
                                    context,
                                    smartPlugUrl = smartPlugUrlInput,
                                    smartPlugPayload = smartPlugPayloadInput
                                )
                                smartPlugTesting = true
                                SmartAutomationManager.triggerSmartPlugWebhook(
                                    context = context,
                                    rawUrl = smartPlugUrlInput,
                                    method = snap.smartPlugMethod,
                                    rawPayload = smartPlugPayloadInput,
                                    batteryPct = snap.currentPct,
                                    targetPct = snap.alertTargetPct,
                                    tempC = snap.currentTempC
                                ) { _, statusMsg ->
                                    smartPlugTesting = false
                                    onRefresh()
                                    Toast.makeText(context, statusMsg, Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = GreenMutedBg,
                        border = BorderStroke(1.dp, GreenAccent),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 9.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = GreenAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (smartPlugTesting) {
                                    if (isAr) "جارٍ الإرسال..." else "Sending..."
                                } else {
                                    if (isAr) "اختبار الفصل" else "Test Trigger"
                                },
                                color = GreenAccent,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                if (snap.smartPlugLastStatus.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (isAr) "آخر حالة: ${snap.smartPlugLastStatus}" else "Last status: ${snap.smartPlugLastStatus}",
                        color = TextSecondary,
                        fontSize = 11.5.sp,
                        style = LocalTextStyle.current.copy(textDirection = textDir)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = CardBg,
            border = BorderStroke(1.dp, CardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = LavenderAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = if (isAr) "تخصيص محتوى الإشعار المباشر" else "Live Notification Content",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Text(
                            text = if (isAr)
                                "اختر العناصر التي تظهر في الإشعار"
                            else
                                "Choose which metrics appear in the notification",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = CardBg,
                    border = BorderStroke(1.dp, CardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isAr)
                                    "إخفاء بطاقات الجهد والتيار غير المدعومة"
                                else
                                    "Hide Unsupported Voltage/Current Cards",
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = if (isAr)
                                    "إخفاء خانات القراءات غير المدعومة وبطاقة سرعة الشحن عند غياب حساس التيار في الواجهة الرئيسية"
                                else
                                    "Hide unsupported voltage/current pills and charging speed card on main screen",
                                color = TextSecondary,
                                fontSize = 11.sp,
                                lineHeight = 15.sp
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Switch(
                            checked = snap.hideUnsupportedTelemetry,
                            onCheckedChange = { checked ->
                                TrackerStore.setHideUnsupportedTelemetry(context, checked)
                                onRefresh()
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.Black,
                                checkedTrackColor = CyanAccent
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                val notifOptions = listOf(
                    Triple(
                        if (isAr) "عداد الشاشة (SOT)" else "Screen On Time (SOT)",
                        snap.notifShowSot,
                        { next: Boolean ->
                            TrackerStore.updateNotificationSettings(context, showSot = next)
                            onRefresh()
                        }
                    ),
                    Triple(
                        if (isAr) "عداد الشاشة وهي مطفأة" else "Screen Off Counter",
                        snap.notifShowOff,
                        { next: Boolean ->
                            TrackerStore.updateNotificationSettings(context, showOff = next)
                            onRefresh()
                        }
                    ),
                    Triple(
                        if (isAr) "دورات البطارية منذ أول شحن" else "Total Device Battery Cycles",
                        snap.notifShowDeviceCycles,
                        { next: Boolean ->
                            TrackerStore.updateNotificationSettings(context, showDeviceCycles = next)
                            onRefresh()
                        }
                    ),
                    Triple(
                        if (isAr) "دورات البطارية منذ استخدام التطبيق" else "Cycles Since App Install",
                        snap.notifShowAppCycles,
                        { next: Boolean ->
                            TrackerStore.updateNotificationSettings(context, showAppCycles = next)
                            onRefresh()
                        }
                    ),
                    Triple(
                        if (isAr) "نسبة البطارية (%)" else "Battery Percentage (%)",
                        snap.notifShowBatteryPct,
                        { next: Boolean ->
                            TrackerStore.updateNotificationSettings(context, showBatteryPct = next)
                            onRefresh()
                        }
                    ),
                    Triple(
                        if (isAr) "درجة حرارة البطارية (°C)" else "Battery Temperature (°C)",
                        snap.notifShowTemp,
                        { next: Boolean ->
                            TrackerStore.updateNotificationSettings(context, showTemp = next)
                            onRefresh()
                        }
                    )
                )

                notifOptions.forEachIndexed { idx, (optLabel, checkedVal, onToggleFn) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onToggleFn(!checkedVal) }
                            .padding(vertical = 4.dp, horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = optLabel,
                            color = TextPrimary,
                            fontSize = 13.sp,
                            modifier = Modifier.weight(1f),
                            style = LocalTextStyle.current.copy(textDirection = textDir)
                        )
                        Switch(
                            checked = checkedVal,
                            onCheckedChange = { onToggleFn(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.Black,
                                checkedTrackColor = LavenderAccent
                            )
                        )
                    }
                    if (idx < notifOptions.lastIndex) {
                        HorizontalDivider(color = CardBorder.copy(alpha = 0.55f), thickness = 0.7.dp)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = CardBg,
            border = BorderStroke(1.dp, CardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = if (bgAllowed) GreenAccent else AmberAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = if (isAr) "استقرار الخلفية واختصارات النظام" else "Background Stability & Shortcuts",
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.5.sp,
                                style = LocalTextStyle.current.copy(textDirection = textDir)
                            )
                            Text(
                                text = if (isAr)
                                    "حفظ عند تغيّر الشاشة والبطارية • ${snap.lastCheckpointTimeText}"
                                else
                                    "Event-based save • ${snap.lastCheckpointTimeText}",
                                color = TextSecondary,
                                fontSize = 11.5.sp,
                                style = LocalTextStyle.current.copy(textDirection = textDir)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (bgAllowed) GreenMutedBg else AmberMutedBg,
                        border = BorderStroke(1.dp, if (bgAllowed) GreenAccent else AmberAccent)
                    ) {
                        Text(
                            text = if (bgAllowed) {
                                if (isAr) "مستقر" else "Unrestricted"
                            } else {
                                if (isAr) "مقيّد" else "Restricted"
                            },
                            color = if (bgAllowed) GreenAccent else AmberAccent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Surface(
                    onClick = { SystemSettingsHelper.openBackgroundActivitySettings(context, isAr) },
                    shape = RoundedCornerShape(12.dp),
                    color = CardElevated,
                    border = BorderStroke(1.dp, LavenderAccent.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 11.dp, horizontal = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.RocketLaunch, contentDescription = null, tint = LavenderAccent, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isAr) "العمل في الخلفية" else "Background Activity",
                            color = LavenderAccent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = CardBg,
            border = BorderStroke(1.dp, CardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocalCafe,
                        contentDescription = null,
                        tint = LavenderAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (isAr) "دعم تطوير التطبيق" else "Support Development",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            style = LocalTextStyle.current.copy(textDirection = textDir)
                        )
                        Text(
                            text = if (isAr)
                                "مساهمة اختيارية لدعم التحديثات المستمرة"
                            else
                                "Optional support for ongoing updates",
                            color = TextSecondary,
                            fontSize = 11.5.sp,
                            style = LocalTextStyle.current.copy(textDirection = textDir)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Surface(
                    onClick = {
                        try {
                            val intent = Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://ko-fi.com/ibnalhaythamlab")
                            )
                            context.startActivity(intent)
                        } catch (_: Exception) {
                            val msg = if (isAr) "تعذّر فتح المتصفح" else "Unable to open browser"
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = CardElevated,
                    border = BorderStroke(1.dp, LavenderAccent.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isAr) "دعم" else "Support",
                            color = LavenderAccent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = LavenderAccent,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }

        }
        Spacer(modifier = Modifier.height(16.dp))
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            containerColor = CardBg,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, tint = AmberAccent)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isAr) "تصفير العداد وحفظ الجلسة" else "Reset Counter & Save Session",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AmberMutedBg,
                        border = BorderStroke(1.dp, AmberAccent.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = if (isAr)
                                "تنبيه: سيتم تصفير عداد وقت تشغيل الشاشة (SOT) وعداد الشاشة المطفأة والمستهلك من الدورة للبدء بحساب جديد من الصفر فوراً، بعد حفظ بيانات الجلسة الحالية مع ملاحظتك في السجل التاريخي بالأسفل (مع بقاء إجمالي الدورات التراكمية محفوظاً)."
                            else
                                "Notice: SOT, Screen Off, and current cycle drain counters will reset to zero immediately after archiving this session with your note in the history log below (cumulative total cycles remain preserved).",
                            color = TextPrimary,
                            fontSize = 12.5.sp,
                            lineHeight = 19.sp,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = if (isAr) "فوائد وحالات استخدام زر التصفير:" else "Benefits & use cases for Reset:",
                        color = GreenAccent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (isAr)
                            """• فصل فترات القياس دون انتظار شحن الهاتف أو إعادة تشغيل التطبيق.
• اختبار استهلاك تطبيق معين أو شبكة (Wi-Fi / 5G) وتوثيق النتيجة.
• مقارنة الأداء قبل وبعد تغيير إعدادات الشاشة أو وضع توفير الطاقة.
• توثيق كل جلسة بملاحظة خاصة في السجل التاريخي بالأسفل.""".trimIndent()
                        else
                            """• Split measurement periods without waiting to charge or restarting the app.
• Benchmark a specific app or network (Wi-Fi / 5G) and record the result.
• Compare battery drain before and after changing display or power-saving settings.
• Document each session with a custom note in the historical log below.""".trimIndent(),
                        color = TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = resetNoteInput,
                        onValueChange = { resetNoteInput = it },
                        label = { Text(if (isAr) "اكتب ملاحظة لهذه الجلسة (اختياري)" else "Session note (optional)") },
                        placeholder = { Text(if (isAr) "مثال: تجربة الألعاب على 5G" else "e.g., 5G gaming benchmark") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        TrackerStore.resetSessionWithNote(context, resetNoteInput)
                        showResetDialog = false
                        onRefresh()
                        val toastMsg = if (isAr) "تم حفظ الجلسة في السجل وتصفير العداد" else "Session archived & counter reset"
                        Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GreenAccent, contentColor = Color.Black)
                ) {
                    Text(if (isAr) "حفظ وتصفير الآن" else "Save & Reset Now", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text(if (isAr) "إلغاء" else "Cancel", color = TextSecondary)
                }
            }
        )
    }

    if (showManualCyclesDialog) {
        AlertDialog(
            onDismissRequest = { showManualCyclesDialog = false },
            containerColor = CardBg,
            title = {
                Text(
                    text = if (isAr) "إدخال دورات البطارية السابقة" else "Enter Initial Battery Cycles",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        text = if (isAr)
                            "أدخل عدد دورات شحن البطارية الحالية لجهازك، وسيبدأ التطبيق بالحساب التراكمي فوقها تلقائياً مع كل دورة جديدة."
                        else
                            "Enter your device's current battery cycle count. The app will automatically accumulate new cycles on top of this baseline.",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = manualCyclesInput,
                        onValueChange = { manualCyclesInput = it },
                        label = { Text(if (isAr) "عدد الدورات (مثال: 45 أو 45.5)" else "Cycle count (e.g., 45 or 45.5)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val parsed = manualCyclesInput.trim().toDoubleOrNull()
                        if (parsed != null && parsed >= 0.0) {
                            TrackerStore.setManualDeviceCycles(context, parsed)
                            showManualCyclesDialog = false
                            onRefresh()
                        } else {
                            val err = if (isAr) "يرجى إدخال رقم صحيح" else "Please enter a valid number"
                            Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LavenderAccent, contentColor = Color.Black)
                ) {
                    Text(if (isAr) "اعتماد والبدء بالحساب" else "Save & Start Tracking", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showManualCyclesDialog = false }) {
                    Text(if (isAr) "إلغاء" else "Cancel", color = TextSecondary)
                }
            }
        )
    }

    if (showCustomTempDialog) {
        AlertDialog(
            onDismissRequest = { showCustomTempDialog = false },
            containerColor = CardBg,
            title = {
                Text(
                    text = if (isAr) "تحديد درجة حرارة مخصصة" else "Set Custom Temperature Limit",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        text = if (isAr)
                            "أدخل أي درجة حرارة مطلوبة (مثال: 33 أو 37.5 أو 48) لتنبيهك عند تجاوزها أثناء الشحن."
                        else
                            "Enter any temperature threshold in °C (e.g., 33, 37.5, or 48) to alert when exceeded while charging.",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = customTempInput,
                        onValueChange = { customTempInput = it },
                        label = { Text(if (isAr) "درجة الحرارة (°C)" else "Temperature (°C)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val parsed = customTempInput.trim().replace(",", ".").toFloatOrNull()
                        if (parsed != null && parsed in 10.0f..70.0f) {
                            TrackerStore.updateTempAlertSettings(context, thresholdC = parsed)
                            showCustomTempDialog = false
                            onRefresh()
                        } else {
                            val err = if (isAr) "يرجى إدخال درجة بين 10 و 70 °C" else "Please enter a value between 10 and 70 °C"
                            Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AmberAccent, contentColor = Color.Black)
                ) {
                    Text(if (isAr) "اعتماد" else "Save", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomTempDialog = false }) {
                    Text(if (isAr) "إلغاء" else "Cancel", color = TextSecondary)
                }
            }
        )
    }

    pendingDeleteChargeSession?.let { targetCs ->
        AlertDialog(
            onDismissRequest = { pendingDeleteChargeSession = null },
            containerColor = CardBg,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = AmberAccent)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isAr) "حذف جلسة الشحن" else "Delete Charge Session",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                Text(
                    text = if (isAr)
                        "هل تريد حذف جلسة الشحن (${targetCs.startPct}% ← ${targetCs.endPct}%) بتاريخ ${targetCs.timestamp}؟"
                    else
                        "Delete charge session (${targetCs.startPct}% -> ${targetCs.endPct}%) from ${targetCs.timestamp}?",
                    color = TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        TrackerStore.deleteChargeSession(context, targetCs.id)
                        pendingDeleteChargeSession = null
                        onRefresh()
                        val msg = if (isAr) "تم حذف جلسة الشحن" else "Charge session deleted"
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AmberAccent, contentColor = Color.Black)
                ) {
                    Text(if (isAr) "حذف" else "Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteChargeSession = null }) {
                    Text(if (isAr) "إلغاء" else "Cancel", color = TextSecondary)
                }
            }
        )
    }

    if (showClearAllChargeSessionsDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllChargeSessionsDialog = false },
            containerColor = CardBg,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = RedAccent)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isAr) "حذف جميع جلسات الشحن" else "Clear All Charge Sessions",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                Text(
                    text = if (isAr)
                        "هل تريد حذف جميع جلسات الشحن المحفوظة بالكامل؟ لا يمكن التراجع عن هذا الإجراء."
                    else
                        "Delete all saved charge sessions completely? This action cannot be undone.",
                    color = TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        TrackerStore.clearAllChargeSessions(context)
                        showClearAllChargeSessionsDialog = false
                        onRefresh()
                        val msg = if (isAr) "تم حذف جميع جلسات الشحن" else "All charge sessions cleared"
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RedAccent, contentColor = Color.White)
                ) {
                    Text(if (isAr) "حذف الكل" else "Clear All", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllChargeSessionsDialog = false }) {
                    Text(if (isAr) "إلغاء" else "Cancel", color = TextSecondary)
                }
            }
        )
    }

    pendingDeleteEntry?.let { targetEntry ->
        AlertDialog(
            onDismissRequest = { pendingDeleteEntry = null },
            containerColor = CardBg,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = AmberAccent)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isAr) "حذف سجل الجلسة" else "Delete Session Log",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                Text(
                    text = if (isAr)
                        "هل تريد حذف السجل «${targetEntry.note}» بتاريخ ${targetEntry.timestamp}؟ لا يمكن التراجع عن هذا الإجراء."
                    else
                        "Delete session \"${targetEntry.note}\" from ${targetEntry.timestamp}? This action cannot be undone.",
                    color = TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        TrackerStore.deleteSessionLog(context, targetEntry.id)
                        pendingDeleteEntry = null
                        onRefresh()
                        val msg = if (isAr) "تم حذف السجل المحدد" else "Selected log deleted"
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AmberAccent, contentColor = Color.Black)
                ) {
                    Text(if (isAr) "حذف" else "Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteEntry = null }) {
                    Text(if (isAr) "إلغاء" else "Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun AdvisorMetricPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CardElevated,
        border = BorderStroke(1.dp, CardBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                color = TextSecondary,
                fontSize = 10.5.sp,
                maxLines = 1,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = value,
                color = accent,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 12.5.sp,
                maxLines = 1,
                textAlign = TextAlign.Center,
                style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr)
            )
        }
    }
}

@Composable
private fun AlertModeGrid2x2(
    selectedMode: Int,
    isAr: Boolean,
    accent: Color,
    mutedBg: Color,
    onSelectMode: (Int) -> Unit
) {
    val row1 = if (isAr) {
        listOf(
            TrackerStore.ALERT_MODE_TONE to "نغمة محددة",
            TrackerStore.ALERT_MODE_VIBRATE to "هزاز فقط"
        )
    } else {
        listOf(
            TrackerStore.ALERT_MODE_TONE to "Selected tone",
            TrackerStore.ALERT_MODE_VIBRATE to "Vibrate only"
        )
    }
    val row2 = if (isAr) {
        listOf(
            TrackerStore.ALERT_MODE_TONE_VIBRATE to "نغمة مع هزاز",
            TrackerStore.ALERT_MODE_SILENT to "إشعار صامت"
        )
    } else {
        listOf(
            TrackerStore.ALERT_MODE_TONE_VIBRATE to "Tone + Vibrate",
            TrackerStore.ALERT_MODE_SILENT to "Silent alert"
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(row1, row2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                pair.forEach { (modeId, label) ->
                    val selected = selectedMode == modeId
                    Surface(
                        onClick = { onSelectMode(modeId) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) mutedBg else CardElevated,
                        border = BorderStroke(1.dp, if (selected) accent else CardBorder),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (selected) accent else TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                maxLines = 1,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}
