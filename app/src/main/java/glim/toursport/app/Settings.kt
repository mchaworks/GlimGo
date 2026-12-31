package glim.toursport.app

import android.content.*
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Pilihan tema: 0 ikuti sistem, 1 terang, 2 gelap. */
object ThemeMode { var mode by mutableIntStateOf(0) }

private val LocalTone = compositionLocalOf { Color.Unspecified }

/** Saat ditekan baris mengecil, sudutnya membulat, dan cookie-nya berputar. */
@Composable fun SettingLine(icon: ImageVector, title: String, sub: String, trailing: @Composable () -> Unit = { Icon(Icons.Rounded.ChevronRight, null) }, click: () -> Unit) {
    val s = MaterialTheme.colorScheme
    val press = remember { MutableInteractionSource() }
    val down by press.collectIsPressedAsState()
    val corner by animateDpAsState(if (down) 28.dp else 8.dp, spring(.7f, 500f), label = "corner")
    val scale by animateFloatAsState(if (down) .96f else 1f, spring(.45f, 600f), label = "scale")
    val turn by animateFloatAsState(if (down) 80f else 0f, spring(.4f, 300f), label = "turn")
    val tone = LocalTone.current.takeOrElse { s.secondaryContainer }
    Surface(onClick = click, modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale }, shape = RoundedCornerShape(corner.coerceAtLeast(0.dp)),
        color = s.surfaceContainerLowest, interactionSource = press) {
        ListItem(headlineContent = { Text(title, style = MaterialTheme.typography.titleMedium) }, supportingContent = { Text(sub) },
            leadingContent = {
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = turn }.clip(MaterialShapes.Cookie9Sided.toShape()).background(tone))
                    Icon(icon, null, tint = contentColorFor(tone))
                }
            }, trailingContent = trailing, colors = ListItemDefaults.colors(containerColor = s.surfaceContainerLowest))
    }
}

@Composable private fun Group(i: Int, title: String, tone: Color, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.appear(i)) {
        Row(Modifier.padding(start = 8.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(14.dp).clip(MaterialShapes.Sunny.toShape()).background(MaterialTheme.colorScheme.primary))
            Text(title, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLargeEmphasized)
        }
        CompositionLocalProvider(LocalTone provides tone) {
            Column(Modifier.clip(RoundedCornerShape(24.dp)), verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
        }
    }
}

/** Tiga kartu tema; yang terpilih membulat jadi pil dan ikonnya berputar. */
@Composable private fun ThemeCards(selected: Int, pick: (Int) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    val s = MaterialTheme.colorScheme
    listOf("Sistem" to Icons.Rounded.BrightnessAuto, "Terang" to Icons.Rounded.LightMode, "Gelap" to Icons.Rounded.DarkMode).forEachIndexed { i, (name, icon) ->
        val on = i == selected
        val corner by animateDpAsState(if (on) 44.dp else 16.dp, spring(.6f, 300f), label = "corner")
        val color by animateColorAsState(if (on) s.primary else s.surfaceContainerLowest, label = "color")
        val turn by animateFloatAsState(if (on) 360f else 0f, spring(.6f, 120f), label = "turn")
        Surface(onClick = { pick(i) }, modifier = Modifier.weight(1f).height(88.dp), shape = RoundedCornerShape(corner.coerceAtLeast(0.dp)),
            color = color, contentColor = if (on) s.onPrimary else s.onSurface) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(icon, null, Modifier.graphicsLayer { rotationZ = turn })
                Text(name, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable fun SettingsScreen(prefs: SharedPreferences, trips: List<Trip>, save: (List<Trip>) -> Boolean, reload: () -> Unit,
    profile: () -> Unit, garage: () -> Unit, close: () -> Unit) {
    val c = LocalContext.current
    fun say(s: String) = Toast.makeText(c, s, Toast.LENGTH_LONG).show()
    fun go(i: Intent) { runCatching { c.startActivity(i) }.onFailure { say("Tidak bisa dibuka") } }
    fun appInfo() = go(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", c.packageName, null)))
    var awake by remember { mutableStateOf(prefs.getBoolean("awake", true)) }
    var confirm by remember { mutableStateOf(false) }
    var update by remember { mutableStateOf(false) }
    val version = remember { c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: "?" }
    val export = rememberLauncherForActivityResult(CreateDocument("application/zip")) { uri ->
        if (uri != null) say(runCatching {
            ZipOutputStream(c.contentResolver.openOutputStream(uri)!!).use { z ->
                trips.forEachIndexed { i, t -> z.putNextEntry(ZipEntry("${i + 1}-${gpxName(t)}")); z.write(gpx(t).toByteArray()); z.closeEntry() }
            }
            "${trips.size} GPX tersimpan"
        }.getOrDefault("Gagal mengekspor"))
    }
    BackHandler(onBack = close)
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().background(scheme.surfaceContainer)) {
        Header("Setelan", "Atur GlimGo sesukamu", back = close)
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val name = prefs.getString("name", "")!!
            Surface(onClick = profile, modifier = Modifier.fillMaxWidth().appear(0), shape = PanelShape, color = scheme.primaryContainer) {
                    Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                            Box(Modifier.fillMaxSize().clip(MaterialShapes.Sunny.toShape()).background(scheme.primary))
                            Text(name.take(1).uppercase(), style = MaterialTheme.typography.headlineMediumEmphasized, color = scheme.onPrimary)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(name.ifBlank { "Pengguna" }, style = MaterialTheme.typography.titleLargeEmphasized)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("%.1f km".format(trips.sumOf { it.km }), "${trips.size} aktivitas").forEach {
                                    Surface(shape = CircleShape, color = scheme.surface) { Text(it, Modifier.padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium) }
                                }
                            }
                        }
                        Icon(Icons.Rounded.Edit, "Ubah profil")
                    }
            }
            Group(1, "Rekaman", scheme.primaryContainer) {
                SettingLine(Icons.Rounded.LocationOn, "Izin lokasi", if (c.hasGps()) "Diizinkan" else "Belum diizinkan") { appInfo() }
                SettingLine(Icons.Rounded.Notifications, "Notifikasi rekaman", "Atur di setelan Android") { appInfo() }
                fun flip() { awake = !awake; prefs.edit().putBoolean("awake", awake).apply() }
                SettingLine(Icons.Rounded.LightMode, "Layar tetap nyala", "Selama merekam", { Switch(awake, { flip() }, thumbContent = { Icon(if (awake) Icons.Rounded.Check else Icons.Rounded.Close, null, Modifier.size(SwitchDefaults.IconSize)) }) }) { flip() }
            }
            Group(2, "Kendaraan & olahraga", scheme.tertiaryContainer) {
                SettingLine(Icons.Rounded.Garage, "Garasi", "Motor, mobil, konsumsi BBM", click = garage)
                SettingLine(Icons.Rounded.DirectionsRun, "Olahraga favorit", "Ubah lewat profil", click = profile)
            }
            Group(3, "Tema", scheme.secondaryContainer) {
                ThemeCards(ThemeMode.mode) { ThemeMode.mode = it; prefs.edit().putInt("theme", it).apply() }
            }
            Group(4, "Sinkronisasi & data", scheme.secondaryContainer) {
                HealthSync(trips, save, flat = true)
                WatchGuide(flat = true)
                val (restoreData, backupData) = rememberBackup(prefs, reload)
                SettingLine(Icons.Rounded.Restore, "Pulihkan data", "Dari file cadangan GlimGo", click = restoreData)
                SettingLine(Icons.Rounded.Backup, "Simpan cadangan", "Profil, kendaraan, dan riwayat", click = backupData)
                SettingLine(Icons.Rounded.Download, "Ekspor semua GPX", "Satu file zip") { if (trips.isEmpty()) say("Belum ada trip") else export.launch("GlimGo-GPX.zip") }
                CompositionLocalProvider(LocalTone provides scheme.errorContainer) {
                    SettingLine(Icons.Rounded.Delete, "Hapus semua riwayat", "Selalu minta konfirmasi") { confirm = true }
                }
            }
            Group(5, "Tentang", scheme.surfaceContainerHighest) {
                SettingLine(Icons.Rounded.Help, "Panduan", "Ulangi pengenalan app") { prefs.edit().putBoolean("intro", false).apply(); say("Intro muncul saat app dibuka ulang") }
                SettingLine(Icons.Rounded.SystemUpdate, "Pembaruan", "Versi $version") { update = true }
                SettingLine(Icons.Rounded.Map, "Lisensi peta", "OpenFreeMap, OpenStreetMap") { go(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.openstreetmap.org/copyright"))) }
            }
        }
    }
    if (update) UpdateSheet(version) { update = false }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        icon = { ShapeIcon(MaterialShapes.Cookie9Sided.toShape(), 64, scheme.errorContainer) { Icon(Icons.Rounded.Delete, null) } },
        title = { Text("Hapus semua riwayat?") },
        text = { Text("${trips.size} aktivitas akan hilang dan tidak bisa dikembalikan tanpa cadangan.") },
        confirmButton = { Button(onClick = { confirm = false; say(if (save(emptyList())) "Riwayat dihapus" else "Gagal menghapus") }) { Text("Hapus") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Batal") } })
}
