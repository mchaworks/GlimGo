package glim.toursport.app

import android.content.SharedPreferences
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.json.*

private val KEYS = listOf("name", "bike", "tank", "kmpl", "sports")

/** Hasilnya sepasang aksi: pulihkan, simpan cadangan. */
@Composable fun rememberBackup(p: SharedPreferences, restored: () -> Unit): Pair<() -> Unit, () -> Unit> {
    val c = LocalContext.current
    fun say(s: String) = Toast.makeText(c, s, Toast.LENGTH_LONG).show()
    val save = rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
        if (uri != null) say(runCatching {
            val prof = JSONObject(); KEYS.forEach { k -> p.getString(k, null)?.let { prof.put(k, it) } }
            val all = JSONObject().put("app", "glimgo").put("v", 1).put("profile", prof).put("vehicles", Vehicles.export(c)).put("trips", JSONArray(Store.encode(Store.load(c))))
            c.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(all.toString().toByteArray()) }
            "Cadangan tersimpan"
        }.getOrDefault("Gagal mencadangkan"))
    }
    val open = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) say(restore(c, p, uri).onSuccess { restored() }.getOrDefault("File cadangan tidak bisa dipulihkan"))
    }
    return Pair({ open.launch(arrayOf("application/json", "application/octet-stream")) },
        { save.launch("GlimGo-cadangan-${System.currentTimeMillis()}.json") })
}

@Composable fun DataTools(p: SharedPreferences, debug: Boolean, restored: () -> Unit) {
    val c = LocalContext.current
    fun say(s: String) = Toast.makeText(c, s, Toast.LENGTH_LONG).show()
    val (restoreData, backupData) = rememberBackup(p, restored)
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Sudah pernah pakai GlimGo?", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = restoreData, shapes = ButtonDefaults.shapes()) { Text("Pulihkan data") }
                if (p.contains("name")) OutlinedButton(onClick = backupData, shapes = ButtonDefaults.shapes()) { Text("Simpan cadangan") }
            }
            if (debug) {
                Text("Mode debug")
                Button(onClick = {
                    val now = System.currentTimeMillis()
                    val fake = (0..5).joinToString(",", "[", "]") { i ->
                        """{"d":${now - i * 86_400_000L},"k":${5 + i * 3},"s":${1800 + i * 600},"t":${20 + i * 8},"a":$i,"n":"[debug]","p":[[-6.2,106.8],[-6.21,106.81],[-6.2,106.82]]}"""
                    }
                    say(if (Store.save(c, Store.decode(fake) + Store.load(c))) "6 aktivitas contoh ditambahkan" else "Gagal")
                }) { Text("Isi data contoh") }
                Button(onClick = { say(if (Store.save(c, Store.load(c).filterNot { it.title == "[debug]" })) "Data contoh dihapus" else "Gagal") }) { Text("Hapus data contoh") }
                Button(onClick = { p.edit().putBoolean("intro", false).apply(); say("Intro muncul saat app dibuka ulang") }) { Text("Ulangi intro") }
            }
        }
    }
}

/** Gabungkan isi file cadangan ke data yang ada; hasilnya pesan untuk ditampilkan. */
fun restore(c: android.content.Context, p: SharedPreferences, uri: android.net.Uri): Result<String> = runCatching {
    val all = JSONObject(c.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() })
    require(all.getString("app") == "glimgo" && all.getInt("v") == 1)
    // semua dibaca dulu; file rusak tidak mengubah apa pun. Trip lama tidak dihapus.
    val incoming = Store.decode(all.getJSONArray("trips").toString())
    val prof = all.getJSONObject("profile")
    val old = Store.load(c)
    val merged = (old + incoming).distinctBy { it.date }.sortedByDescending { it.date }
    check(Store.save(c, merged))
    p.edit().apply { KEYS.forEach { k -> if (prof.has(k)) putString(k, prof.getString(k)) } }.apply()
    all.optJSONArray("vehicles")?.let { Vehicles.restore(c, it, p) }
    "Dipulihkan, ${merged.size - old.size} aktivitas ditambahkan"
}
