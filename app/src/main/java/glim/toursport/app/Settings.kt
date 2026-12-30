package glim.toursport.app

import android.content.*
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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

@Composable fun SettingLine(icon: ImageVector, title: String, sub: String, trailing: @Composable () -> Unit = { Icon(Icons.Rounded.ChevronRight, null) }, click: () -> Unit) {
    Surface(onClick = click, shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest) {
        ListItem(headlineContent = { Text(title) }, supportingContent = { Text(sub) }, leadingContent = { Icon(icon, null) }, trailingContent = trailing,
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest))
    }
}

@Composable private fun Group(i: Int, title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.appear(i)) {
        Text(title, Modifier.padding(start = 8.dp, top = 8.dp, bottom = 8.dp), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLargeEmphasized)
        Column(Modifier.clip(RoundedCornerShape(24.dp)), verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
    }
}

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
                    Surface(Modifier.size(64.dp), shape = ControlShape, color = scheme.tertiaryContainer) {
                        Box(contentAlignment = Alignment.Center) { Text(name.take(1).uppercase(), style = MaterialTheme.typography.headlineMediumEmphasized) }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(name.ifBlank { "Pengguna" }, style = MaterialTheme.typography.titleLargeEmphasized)
                        Text("%.1f km · %d aktivitas".format(trips.sumOf { it.km }, trips.size))
                    }
                    Icon(Icons.Rounded.Edit, "Ubah profil")
                }
            }
            Group(1, "Rekaman") {
                SettingLine(Icons.Rounded.LocationOn, "Izin lokasi", if (c.hasGps()) "Diizinkan" else "Belum diizinkan") { appInfo() }
                SettingLine(Icons.Rounded.Notifications, "Notifikasi rekaman", "Atur di setelan Android") { appInfo() }
                fun flip() { awake = !awake; prefs.edit().putBoolean("awake", awake).apply() }
                SettingLine(Icons.Rounded.LightMode, "Layar tetap nyala", "Selama merekam", { Switch(awake, { flip() }) }) { flip() }
            }
            Group(2, "Kendaraan & olahraga") {
                SettingLine(Icons.Rounded.Garage, "Garasi", "Motor, mobil, konsumsi BBM", click = garage)
                SettingLine(Icons.Rounded.DirectionsRun, "Olahraga favorit", "Ubah lewat profil", click = profile)
            }
            Group(3, "Tema") {
                Segments(listOf("Sistem", "Terang", "Gelap"), ThemeMode.mode, Modifier.fillMaxWidth()) { ThemeMode.mode = it; prefs.edit().putInt("theme", it).apply() }
            }
            Group(4, "Sinkronisasi & data") {
                HealthSync(trips, save, flat = true)
                WatchGuide(flat = true)
                val (restoreData, backupData) = rememberBackup(prefs, reload)
                SettingLine(Icons.Rounded.Restore, "Pulihkan data", "Dari file cadangan GlimGo", click = restoreData)
                SettingLine(Icons.Rounded.Backup, "Simpan cadangan", "Profil, kendaraan, dan riwayat", click = backupData)
                SettingLine(Icons.Rounded.Download, "Ekspor semua GPX", "Satu file zip") { if (trips.isEmpty()) say("Belum ada trip") else export.launch("GlimGo-GPX.zip") }
                SettingLine(Icons.Rounded.Delete, "Hapus semua riwayat", "Selalu minta konfirmasi") { confirm = true }
            }
            Group(5, "Tentang") {
                SettingLine(Icons.Rounded.Help, "Panduan", "Ulangi pengenalan app") { prefs.edit().putBoolean("intro", false).apply(); say("Intro muncul saat app dibuka ulang") }
                SettingLine(Icons.Rounded.SystemUpdate, "Pembaruan", "Versi $version") { update = true }
                SettingLine(Icons.Rounded.Map, "Lisensi peta", "OpenFreeMap, OpenStreetMap") { go(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.openstreetmap.org/copyright"))) }
            }
        }
    }
    if (update) UpdateSheet(version) { update = false }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Hapus semua riwayat?") },
        text = { Text("${trips.size} aktivitas akan hilang dan tidak bisa dikembalikan tanpa cadangan.") },
        confirmButton = { Button(onClick = { confirm = false; say(if (save(emptyList())) "Riwayat dihapus" else "Gagal menghapus") }) { Text("Hapus") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Batal") } })
}
