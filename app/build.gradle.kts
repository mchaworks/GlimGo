plugins { id("com.android.application"); id("org.jetbrains.kotlin.plugin.compose") }
// Ambil font Fredoka (lisensi OFL) sekali saja dari repo Google Fonts
val font = file("src/main/res/font/fredoka.ttf")
if (!font.exists()) {
    font.parentFile.mkdirs()
    val temp = File.createTempFile("fredoka", ".ttf")
    uri("https://raw.githubusercontent.com/google/fonts/main/ofl/fredoka/Fredoka%5Bwdth%2Cwght%5D.ttf")
        .toURL().openStream().use { i -> temp.outputStream().use { i.copyTo(it) } }
    temp.copyTo(font)
}

// changelogs.txt ikut ke APK untuk popup "Yang baru" setelah update
val log = rootProject.file("changelogs.txt")
if (log.exists()) log.copyTo(file("src/main/assets/changelogs.txt"), overwrite = true)

// versi diisi gopush.sh
val ver = rootProject.file("version.txt").readText().trim().removePrefix("v")
val part = ver.split(".").map { it.toInt() }

android {
    namespace = "glim.toursport.app"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig { applicationId = "glim.toursport.app"; minSdk = 26; targetSdk = 36; versionCode = part[0] * 10000 + part[1] * 100 + part[2]; versionName = ver
        manifestPlaceholders["repo"] = System.getenv("GITHUB_REPOSITORY") ?: "" }
    signingConfigs { getByName("debug") { storeFile = file("debug.keystore"); storePassword = "android"; keyAlias = "androiddebugkey"; keyPassword = "android" } }
    buildTypes { getByName("release") { isMinifyEnabled = true; signingConfig = signingConfigs.getByName("debug")
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt")) } }
    lint { checkReleaseBuilds = false }
    buildFeatures { compose = true }
}
kotlin { compilerOptions { optIn.addAll(
    "androidx.compose.material3.ExperimentalMaterial3Api",
    "androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
    "androidx.compose.animation.ExperimentalSharedTransitionApi") } }
dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.11.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.graphics:graphics-shapes:1.0.1")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("org.osmdroid:osmdroid-android:6.1.20")
    implementation("org.maplibre.gl:android-sdk-opengl:13.8.0")
    implementation("androidx.core:core:1.13.1")
    implementation("androidx.health.connect:connect-client:1.1.0")
    testImplementation("org.json:json:20240303")
    testImplementation("junit:junit:4.13.2")
}
