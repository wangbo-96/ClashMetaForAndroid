import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption

plugins {
    kotlin("android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.android.application")
}

dependencies {
    compileOnly(project(":hideapi"))

    implementation(project(":core"))
    implementation(project(":service"))
    implementation(project(":design"))
    implementation(project(":common"))

    implementation(libs.kotlin.coroutine)
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.fragment)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.coordinator)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.google.material)
    implementation(libs.quickie.bundled)
    implementation(libs.androidx.activity.ktx)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.kyant.backdrop)

    debugImplementation(libs.compose.ui.tooling)
}

tasks.getByName("clean", type = Delete::class) {
    delete(file("release"))
}

val geoFilesDownloadDir = "src/main/assets"

val geoFilesUrls = mapOf(
    "https://github.com/MetaCubeX/meta-rules-dat/releases/download/latest/geoip.metadb" to "geoip.metadb",
    "https://github.com/MetaCubeX/meta-rules-dat/releases/download/latest/geosite.dat" to "geosite.dat",
    // "https://github.com/MetaCubeX/meta-rules-dat/releases/download/latest/country.mmdb" to "country.mmdb",
    "https://github.com/MetaCubeX/meta-rules-dat/releases/download/latest/GeoLite2-ASN.mmdb" to "ASN.mmdb",
    "https://github.com/MetaCubeX/meta-rules-dat/releases/download/latest/BundleMRS.7z" to "BundleMRS.7z",
)

val geoFilesDir = file(geoFilesDownloadDir)
// 默认本地已有完整规则文件时跳过下载；需要刷新规则文件时可传 -PforceDownloadGeoFiles=true
val forceDownloadGeoFiles = (rootProject.findProperty("forceDownloadGeoFiles") as? String)
    ?.equals("true", ignoreCase = true) == true

tasks.register("downloadGeoFiles") {
    val targetDir = geoFilesDir
    val urls = geoFilesUrls.toMap()
    val forceDownload = forceDownloadGeoFiles
    val targetFiles = urls.values.map { File(targetDir, it) }

    // 本地全部规则文件均已存在且非空时直接跳过，避免每次打包重复下载约 31MB
    onlyIf {
        if (forceDownload) {
            return@onlyIf true
        }
        targetFiles.any { !it.exists() || it.length() == 0L }
    }

    doLast {
        targetDir.mkdirs()

        urls.forEach { (downloadUrl, outputFileName) ->
            val outputPath = File(targetDir, outputFileName)
            if (!forceDownload && outputPath.exists() && outputPath.length() > 0L) {
                return@forEach
            }

            // 先下载到临时文件再原子替换，避免网络中断留下不完整的损坏文件
            val tempPath = File(targetDir, "$outputFileName.tmp")
            val url = URL(downloadUrl)
            try {
                url.openStream().use { input ->
                    Files.copy(input, tempPath.toPath(), StandardCopyOption.REPLACE_EXISTING)
                }
                Files.move(
                    tempPath.toPath(),
                    outputPath.toPath(),
                    StandardCopyOption.REPLACE_EXISTING
                )
                println("$outputFileName downloaded to $outputPath")
            } catch (e: Exception) {
                tempPath.delete()
                throw e
            }
        }
    }
}

afterEvaluate {
    val downloadGeoFilesTask = tasks.named("downloadGeoFiles")

    tasks.configureEach {
        if (name.startsWith("assemble")) {
            dependsOn(downloadGeoFilesTask)
        }
        // 确保首次下载（如 clean 后）在合并 assets 前完成，防止漏打包规则文件
        if (name.startsWith("merge") && name.endsWith("Assets")) {
            mustRunAfter(downloadGeoFilesTask)
        }
    }
}

tasks.getByName("clean", type = Delete::class) {
    delete(file(geoFilesDownloadDir))
}