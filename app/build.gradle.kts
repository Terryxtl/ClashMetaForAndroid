import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption

plugins {
    kotlin("android")
    kotlin("kapt")
    id("com.android.application")
}

dependencies {
    implementation(project(":core"))
    implementation(project(":service"))
    implementation(project(":design"))
    implementation(project(":common"))

    implementation(libs.kotlin.coroutine)
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.appcompat)
    implementation(libs.google.material)
    implementation(libs.quickie.bundled)
}

val geoFilesDownloadDir = file("src/main/assets")
val downloadGeoFiles = tasks.register("downloadGeoFiles") {
    val base = "https://github.com/MetaCubeX/meta-rules-dat/releases/download/latest"
    val assets = mapOf(
        "geoip.metadb" to "geoip.metadb",
        "geosite.dat" to "geosite.dat",
        "GeoLite2-ASN.mmdb" to "ASN.mmdb",
        "BundleMRS.7z" to "BundleMRS.7z",
    )

    doLast {
        geoFilesDownloadDir.mkdirs()
        assets.forEach { (name, outputFileName) ->
            val outputPath = geoFilesDownloadDir.resolve(outputFileName)
            URI.create("$base/$name").toURL().openStream().use { input ->
                Files.copy(input, outputPath.toPath(), StandardCopyOption.REPLACE_EXISTING)
                println("$outputFileName downloaded to $outputPath")
            }
        }
    }
}

tasks.configureEach {
    if (name.startsWith("assemble")) dependsOn(downloadGeoFiles)
}

tasks.getByName("clean", type = Delete::class) {
    delete(file("release"), geoFilesDownloadDir)
}
