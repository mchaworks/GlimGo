package glim.toursport.app

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import android.Manifest
import android.content.*
import android.content.pm.PackageManager
import android.os.*
import android.widget.Toast
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import org.osmdroid.config.Configuration
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    private fun receive(i: android.content.Intent?) {
        if (i?.action == android.content.Intent.ACTION_SEND) Incoming.text = i.getStringExtra(android.content.Intent.EXTRA_TEXT)
    }
    override fun onNewIntent(intent: android.content.Intent) { super.onNewIntent(intent); receive(intent) }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b); enableEdgeToEdge()
        if (b == null) receive(intent)
        if (Build.VERSION.SDK_INT >= 31) { Splash.logo = null; splashScreen.setOnExitAnimationListener { splashExit(it) } }
        // minta refresh rate tertinggi (mis. 120 Hz) pada resolusi yang sama
        @Suppress("DEPRECATION") val screen = windowManager.defaultDisplay
        val now = screen.mode
        screen.supportedModes.filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight }
            .maxByOrNull { it.refreshRate }?.let { best -> window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId } }
        Configuration.getInstance().userAgentValue = packageName
        Ride.init(this)
        ThemeMode.mode = getSharedPreferences("user", 0).getInt("theme", 0)
        setContent {
            val system = isSystemInDarkTheme()
            val dark = if (ThemeMode.mode == 0) system else ThemeMode.mode == 2
            val base = androidx.compose.ui.platform.LocalConfiguration.current
            val config = android.content.res.Configuration(base).apply {
                uiMode = (uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    (if (dark) android.content.res.Configuration.UI_MODE_NIGHT_YES else android.content.res.Configuration.UI_MODE_NIGHT_NO)
            }
            SideEffect { androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).run { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark } }
            val colors = if (Build.VERSION.SDK_INT >= 31) { if (dark) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this) }
                else if (dark) darkColorScheme() else expressiveLightColorScheme()
            CompositionLocalProvider(androidx.compose.ui.platform.LocalConfiguration provides config) { MaterialExpressiveTheme(colorScheme = colors, motionScheme = MotionScheme.expressive(), typography = glimTypography(), shapes = AppShapes) { Surface(Modifier.fillMaxSize()) { App() } } }
        }
    }
}

fun Context.hasGps() = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
fun clock(s: Long) = "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
fun SharedPreferences.number(key: String) = getString(key, "0")!!.toDoubleOrNull() ?: 0.0

@Composable fun App() {
    val c = LocalContext.current
    val prefs = remember { c.getSharedPreferences("user", 0) }
    var setup by rememberSaveable { mutableStateOf(!prefs.contains("name")) }
    var intro by rememberSaveable { mutableStateOf(!prefs.getBoolean("intro", false)) }
    var step by rememberSaveable { mutableIntStateOf(0) }
    AnimatedVisibility(intro || setup, enter = fadeIn(), exit = fadeOut()) { Backdrop(if (intro) -1 else step) }
    // contentKey: sambutan dan setup satu wadah, supaya elemennya bisa dibagi
    AnimatedContent(if (intro) 0 else if (setup) 1 else 2, contentKey = { it == 2 },
        transitionSpec = { (fadeIn() + scaleIn(initialScale = .94f)) togetherWith fadeOut() }, label = "app") { screen ->
        if (screen == 2) Home(prefs) { step = 0; setup = true }
        else SharedTransitionLayout {
            AnimatedContent(screen, transitionSpec = { fadeIn(androidx.compose.animation.core.tween(600, 150)) togetherWith fadeOut(androidx.compose.animation.core.tween(450)) }, label = "first") { first ->
                CompositionLocalProvider(LocalShared provides this@SharedTransitionLayout, LocalVisibility provides this@AnimatedContent) {
                    if (first == 0) Intro(prefs) { prefs.edit().putBoolean("intro", true).apply(); setup = !prefs.contains("name"); intro = false }
                    else Setup(prefs, { step = it }) { setup = false }
                }
            }
        }
    }
}

/** Ikon di dalam bentuk MaterialShapes. */
@Composable fun ShapeIcon(shape: androidx.compose.ui.graphics.Shape, size: Int, color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primaryContainer, content: @Composable () -> Unit) {
    Surface(Modifier.size(size.dp), shape = shape, color = color) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

@Composable fun Home(prefs: SharedPreferences, edit: () -> Unit) {
    val c = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(if (Ride.state != 0) 1 else 0) }
    var trips by remember { mutableStateOf(Vehicles.migrateTrips(c, prefs, Store.load(c))) }
    var open by remember { mutableStateOf<Trip?>(null) }
    var settings by rememberSaveable { mutableStateOf(false) }
    val motion = MaterialTheme.motionScheme
    val riding = tab == 1 && Ride.state == 1 // mode berkendara: navigasi disembunyikan
    val back = rememberBackdrop()
    BackHandler(tab >= 2) { tab = 0 }
    LaunchedEffect(Incoming.text) { if (Incoming.text != null) tab = 1 }
    Box(Modifier.fillMaxSize()) {
        AnimatedContent(tab, Modifier.fillMaxSize().source(back).background(MaterialTheme.colorScheme.surfaceContainer), transitionSpec = {
            (fadeIn(androidx.compose.animation.core.tween(220, 60)) + scaleIn(androidx.compose.animation.core.tween(220, 60), initialScale = .96f)) togetherWith fadeOut(androidx.compose.animation.core.tween(90))
        }, label = "tab") { t ->
            when (t) {
                0, 3 -> SharedTransitionLayout { AnimatedContent(open, label = "trip", contentKey = { it?.date }) { trip -> CompositionLocalProvider(LocalShared provides this@SharedTransitionLayout, LocalVisibility provides this@AnimatedContent) {
                    if (trip == null && t == 3) HistoryPage(trips) { open = it }
                    else if (trip == null) Feed(prefs, trips, { open = it }, { tab = 1 }, { settings = true }) {
                        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                            HealthSync(trips, { next ->
                                Store.save(c, next).also { ok -> if (ok) trips = next }
                            })
                            WatchGuide(1, 2)
                        }
                    }
                    else Box(Modifier.shared("${Splash.from}${trip.date}")) { Detail(trip, { open = null }, { new ->
                        val next = trips.map { if (it.date == new.date) new else it }
                        Store.save(c, next).also { ok -> if (ok) { trips = next; open = new } }
                    }) {
                        val next = trips - trip
                        if (Store.save(c, next)) { trips = next; open = null }
                        else Toast.makeText(c, "Gagal menghapus, data tetap aman", Toast.LENGTH_LONG).show()
                    } }
                } } }
                1 -> Gas { trip ->
                    val next = listOf(trip) + trips
                    Store.save(c, next).also { ok -> if (ok) { trips = next; tab = 0 } }
                }
                4 -> StatsPage(trips)
                else -> Garage(prefs, trips, { next -> Store.save(c, next).also { ok -> if (ok) trips = next } }, edit) { tab = 0 }
            }
        }
        AnimatedVisibility(open == null && !riding, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 12.dp),
            enter = slideInVertically { it * 2 }, exit = slideOutVertically { it * 2 }) {
            val scheme = MaterialTheme.colorScheme
            Row(Modifier.glass(back, CircleShape, scheme.surfaceContainerHigh, 24.dp).padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(Triple(0, "Beranda", Icons.Rounded.Home), Triple(3, "Riwayat", Icons.Rounded.History), Triple(1, "Gas", Icons.Rounded.Navigation),
                    Triple(4, "Statistik", Icons.Rounded.BarChart), Triple(2, "Garasi", Icons.Rounded.Garage)).forEach { (i, label, icon) ->
                    ToggleButton(checked = tab == i, onCheckedChange = { tab = i }, modifier = Modifier.height(56.dp), contentPadding = PaddingValues(horizontal = 16.dp),
                        shapes = ToggleButtonShapes(CircleShape, CircleShape, CircleShape),
                        colors = ToggleButtonDefaults.colors(
                            containerColor = if (i == 1) scheme.primaryContainer else Color.Transparent,
                            contentColor = if (i == 1) scheme.onPrimaryContainer else scheme.onSurfaceVariant)) {
                        Icon(icon, label)
                        AnimatedVisibility(tab == i) { Text(label, Modifier.padding(start = 8.dp)) }
                    }
                }
            }
        }
        AnimatedVisibility(settings, enter = slideInHorizontally { it } + fadeIn(), exit = slideOutHorizontally { it } + fadeOut()) {
            SettingsScreen(prefs, trips, { next -> Store.save(c, next).also { ok -> if (ok) trips = next } },
                { trips = Vehicles.migrateTrips(c, prefs, Store.load(c)) }, { settings = false; edit() },
                { settings = false; tab = 2 }) { settings = false }
        }
        UpdatePopups(prefs, Ride.state != 0)
    }
}
