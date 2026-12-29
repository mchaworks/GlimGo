package id.touring.app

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
    val out = records.filter { it.exerciseType == ExerciseSessionRecord.EXERCISE_TYPE_RUNNING || it.exerciseType == ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL }.mapNotNull { s ->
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
                when (result) { is ExerciseRouteResult.ConsentRequired -> "izin"; is ExerciseRouteResult.NoData -> "tidak ada"; else -> "ada" })
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { failed++; null }
    }
    return out to failed
}

@Composable fun HealthSync(trips: List<Trip>, save: (List<Trip>) -> Boolean) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, shape = ControlShape) { Text("Health Connect") }
    if (open) SyncDialog(trips, save) { open = false }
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
    fun mark(p: String) = if (p in granted) "diizinkan" else "belum"
    AlertDialog(onDismissRequest = { if (!busy) close() }, title = { Text("Health Connect") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (client == null) Text(if (sdk == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED) "Health Connect perlu dipasang atau diperbarui" else "Tidak tersedia di perangkat ini")
                else {
                    Text("Wajib · olahraga: ${mark(exercise)}, jarak: ${mark(distance)}")
                    Text("Opsional · detak jantung: ${mark(heart)}, tanjakan: ${mark(climb)}. Tanpa ini lari tetap bisa diimpor.")
                    if (granted.containsAll(required) && !granted.containsAll(optional))
                        TextButton(onClick = { ask.launch(optional - granted) }) { Text("Izinkan data opsional") }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(7, 30, 90, 365).forEach { d -> FilterChip(days == d, { days = d }, { Text("${d}h") }, shape = ControlShape) }
                    }
                    Text("Sinkron terakhir: " + if (last == 0L) "belum pernah" else DateFormat.getDateTimeInstance().format(Date(last)))
                    if (status.isNotEmpty()) Text(status)
                }
            }
        },
        confirmButton = { Button(enabled = client != null && !busy, onClick = { sync() }, shape = ControlShape) { Text("Sinkron") } },
        dismissButton = { TextButton(enabled = !busy, onClick = close) { Text("Tutup") } })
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
    OutlinedButton(onClick = { runCatching { ask.launch(t.sourceRecordId) }.onFailure { status = "Gagal mengambil rute" } }, shape = ControlShape) { Text("Ambil rute") }
    if (status.isNotEmpty()) Text(status)
}
