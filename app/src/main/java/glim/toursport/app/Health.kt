package glim.toursport.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.material3.*
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.aggregate.AggregateMetric
import androidx.health.connect.client.contracts.ExerciseRouteRequestContract
import androidx.health.connect.client.permission.HealthPermission.Companion.getReadPermission
import androidx.health.connect.client.records.*
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import androidx.health.connect.client.permission.HealthPermission
import java.time.Instant
import java.time.temporal.ChronoUnit

private val exercise = getReadPermission(ExerciseSessionRecord::class)
private val distance = getReadPermission(DistanceRecord::class)
private val heart = getReadPermission(HeartRateRecord::class)
private val climb = getReadPermission(ElevationGainedRecord::class)
private val required = setOf(exercise, distance)
private val optional = setOf(heart, climb)

private fun points(r: ExerciseRoute) = r.route.map { RoutePoint(it.time.toEpochMilli(), it.latitude, it.longitude, it.altitude?.inMeters) }

private fun appName(c: Context, pkg: String) = runCatching {
    c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(pkg, 0)).toString()
}.getOrDefault(pkg)

/** Tanpa UI, jadi nanti bisa dipanggil dari sinkron latar belakang. */
private suspend fun fetch(c: Context, client: HealthConnectClient, days: Int): Pair<List<Session>, Int> {
    val granted = client.permissionController.getGrantedPermissions()
    val range = TimeRangeFilter.between(Instant.now().minus(days.toLong(), ChronoUnit.DAYS), Instant.now())
    val records = mutableListOf<ExerciseSessionRecord>()
    var token: String? = null
    do {
        val page = client.readRecords(ReadRecordsRequest(ExerciseSessionRecord::class, range, pageToken = token))
        records += page.records; token = page.pageToken
    } while (!token.isNullOrEmpty())
    var failed = 0
    val out = records.filter { sportOf(it.exerciseType) != null }.mapNotNull { s ->
        try {
            val metrics = buildSet<AggregateMetric<*>> {
                add(DistanceRecord.DISTANCE_TOTAL)
                if (heart in granted) add(HeartRateRecord.BPM_AVG)
                if (climb in granted) add(ElevationGainedRecord.ELEVATION_GAINED_TOTAL)
            }
            val a = client.aggregate(AggregateRequest(metrics, TimeRangeFilter.between(s.startTime, s.endTime), setOf(s.metadata.dataOrigin)))
            val result = s.exerciseRouteResult
            val pkg = s.metadata.dataOrigin.packageName
            Session(s.metadata.id, pkg, appName(c, pkg), s.title ?: "", s.startTime.toEpochMilli(), s.endTime.toEpochMilli(),
                a[DistanceRecord.DISTANCE_TOTAL]?.inMeters,
                if (heart in granted) a[HeartRateRecord.BPM_AVG]?.toInt() else null,
                if (climb in granted) a[ElevationGainedRecord.ELEVATION_GAINED_TOTAL]?.inMeters else null,
                (result as? ExerciseRouteResult.Data)?.let { points(it.exerciseRoute) },
                when (result) { is ExerciseRouteResult.ConsentRequired -> "izin"; is ExerciseRouteResult.NoData -> "tidak ada"; else -> "ada" }, sportOf(s.exerciseType)!!)
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { failed++; null }
    }
    return out to failed
}

private fun sportOf(hc: Int) = when (hc) {
    ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> Sport.Lari.ordinal
    ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> Sport.Jalan.ordinal
    ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> Sport.Hiking.ordinal
    ExerciseSessionRecord.EXERCISE_TYPE_BIKING -> Sport.Sepeda.ordinal
    else -> null
}

@Composable fun HealthSync(trips: List<Trip>, save: (List<Trip>) -> Boolean, flat: Boolean = false) {
    var open by rememberSaveable { mutableStateOf(false) }
    if (flat) SettingLine(Icons.Rounded.Sync, "Sinkronisasi", "${trips.count { it.imported }} aktivitas dari aplikasi lain") { open = true }
    else SegmentedListItem(onClick = { open = true }, shapes = ListItemDefaults.segmentedShapes(0, 2),
        leadingContent = { Icon(Icons.Rounded.Sync, null) },
        supportingContent = { Text("${trips.count { it.imported }} aktivitas dari aplikasi lain") },
    ) { Text("Sinkronisasi", style = MaterialTheme.typography.titleMedium) }
    if (open) SyncDialog(trips, save) { open = false }
}

@Composable private fun AppIcon(pkg: String) {
    val c = LocalContext.current
    val image = remember(pkg) {
        runCatching {
            val d = c.packageManager.getApplicationIcon(pkg)
            android.graphics.Bitmap.createBitmap(128, 128, android.graphics.Bitmap.Config.ARGB_8888)
                .also { d.setBounds(0, 0, 128, 128); d.draw(android.graphics.Canvas(it)) }.asImageBitmap()
        }.getOrNull()
    }
    if (image != null) Image(image, null, Modifier.size(40.dp)) else Icon(Icons.Rounded.Apps, null, Modifier.size(40.dp))
}

@Composable private fun SyncDialog(trips: List<Trip>, save: (List<Trip>) -> Boolean, close: () -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { c.getSharedPreferences("user", 0) }
    var last by remember { mutableLongStateOf(prefs.getLong("hcSync", 0)) }
    var days by remember { mutableIntStateOf(30) }
    var granted by remember { mutableStateOf(emptySet<String>()) }
    var status by remember { mutableStateOf(prefs.getString("hcResult", "")!!) }
    var busy by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf(emptyMap<String, Int>()) }
    val current by rememberUpdatedState(trips)
    val sdk = remember { HealthConnectClient.getSdkStatus(c) }
    val client = remember { if (sdk == HealthConnectClient.SDK_AVAILABLE) HealthConnectClient.getOrCreate(c) else null }
    suspend fun refresh() { granted = runCatching { client!!.permissionController.getGrantedPermissions() }.getOrDefault(emptySet()) }
    LaunchedEffect(Unit) { refresh() }
    val ask = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        scope.launch { refresh(); status = if (granted.containsAll(required)) "Izin diperbarui, tekan Sinkron" else "Izin olahraga dan jarak diperlukan" }
    }
    fun sync() = scope.launch {
        val hc = client ?: return@launch
        busy = true; status = "Menyinkronkan..."
        try {
            refresh() // izin bisa saja sudah dicabut
            val history = HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY
            val need = required + (if (days > 30) setOf(history) else emptySet())
            if (!granted.containsAll(need)) {
                // data opsional hanya ikut diminta pada permintaan pertama
                ask.launch(need + (if (required.none { it in granted }) optional else emptySet()) - granted)
                status = "Menunggu izin"
            } else {
                val (sessions, failed) = fetch(c, hc, days)
                found = sessions.groupingBy { it.pkg }.eachCount()
                val p = plan(current, sessions)
                if (p.trips != current && !save(p.trips)) status = "Gagal menyimpan"
                else {
                    status = "${p.added} baru, ${p.duplicate} sudah ada, ${p.noDistance} tanpa jarak, $failed gagal dibaca"
                    prefs.edit().putString("hcResult", status).apply()
                    if (failed == 0) { last = System.currentTimeMillis(); prefs.edit().putLong("hcSync", last).apply() }
                }
            }
        } catch (e: CancellationException) { throw e }
        catch (e: SecurityException) { refresh(); status = "Izin ditolak atau dicabut" }
        catch (e: Exception) { status = "Sinkron gagal: ${e.message}" }
        finally { busy = false }
    }
    val sources = trips.groupBy { if (it.imported) it.sourcePackageName else c.packageName }.entries.sortedByDescending { e -> e.value.maxOf { it.date } }
    val access = listOf("Sesi olahraga" to exercise, "Jarak" to distance, "Detak jantung (opsional)" to heart, "Tanjakan (opsional)" to climb)
    val format = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
    Dialog(onDismissRequest = { if (!busy) close() }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize()) {
            Page("Sinkronisasi", "Lewat Health Connect", { if (!busy) close() }) {
                item {
                    Surface(Modifier.fillMaxWidth(), shape = PanelShape, color = MaterialTheme.colorScheme.primaryContainer) {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (client == null) Text(if (sdk == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED) "Health Connect perlu dipasang atau diperbarui" else "Health Connect tidak tersedia di perangkat ini")
                            Text("Sinkron terakhir: " + if (last == 0L) "belum pernah" else format.format(Date(last)), style = MaterialTheme.typography.titleMedium)
                            if (status.isNotEmpty()) Text(status)
                            if (busy) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                            Text("Rentang data")
                            Segments(listOf("7h", "30h", "90h", "365h"), listOf(7, 30, 90, 365).indexOf(days)) { days = listOf(7, 30, 90, 365)[it] }
                            Button(enabled = client != null && !busy, onClick = { sync() }, shapes = ButtonDefaults.shapes(),
                                modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("Sinkron sekarang") }
                        }
                    }
                }
                item { Text("Sumber data", Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.titleLargeEmphasized) }
                if (sources.isEmpty()) item { Text("Belum ada data. Sambungkan aplikasi jam atau olahragamu ke Health Connect, lalu sinkron.") }
                itemsIndexed(sources) { i, (pkg, list) ->
                    val latest = list.maxBy { it.date }
                    SegmentedListItem(onClick = {}, shapes = ListItemDefaults.segmentedShapes(i, sources.size),
                        modifier = Modifier.padding(bottom = ListItemDefaults.SegmentedGap),
                        leadingContent = { AppIcon(pkg) },
                        supportingContent = {
                            Column {
                                Text("%d aktivitas · %.1f km".format(list.size, list.sumOf { it.km }) + (found[pkg]?.let { " · $it sesi terbaca" } ?: ""))
                                Text(list.map { sport(it.type).label }.distinct().joinToString())
                                Text("Terakhir ${format.format(Date(latest.date))}")
                                Text(pkg, style = MaterialTheme.typography.labelSmall)
                            }
                        },
                    ) { Text(if (latest.imported) sourceName(latest) else "GlimGo (rekaman sendiri)", style = MaterialTheme.typography.titleMedium) }
                }
                item { Text("Izin", Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.titleLargeEmphasized) }
                itemsIndexed(access) { i, (name, permission) ->
                    val on = permission in granted
                    SegmentedListItem(onClick = { if (!on && client != null) ask.launch(setOf(permission)) }, shapes = ListItemDefaults.segmentedShapes(i, access.size),
                        modifier = Modifier.padding(bottom = ListItemDefaults.SegmentedGap),
                        leadingContent = { Icon(if (on) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null) },
                        supportingContent = { Text(if (on) "Diizinkan" else "Ketuk untuk mengizinkan") },
                    ) { Text(name) }
                }
            }
        }
    }
}

/** Rute milik aplikasi lain butuh persetujuan per sesi; hanya atas permintaan pengguna. */
@Composable fun RouteButton(t: Trip, save: (Trip) -> Boolean) {
    var status by remember { mutableStateOf("") }
    val ask = rememberLauncherForActivityResult(ExerciseRouteRequestContract()) { route ->
        val next = route?.let { t.withRoute(points(it)) }
        status = when {
            route == null -> "Izin ditolak atau rute tidak diberikan"
            next == null || !save(next) -> "Gagal menyimpan rute"
            next?.routeState == "kosong" -> "Rute kosong atau tidak valid"
            else -> ""
        }
    }
    OutlinedButton(onClick = { runCatching { ask.launch(t.sourceRecordId) }.onFailure { status = "Gagal mengambil rute" } }, shapes = ButtonDefaults.shapes()) { Text("Ambil rute") }
    if (status.isNotEmpty()) Text(status)
}
