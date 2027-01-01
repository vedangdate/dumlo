import java.net.URI
import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// The listening part is sherpa-onnx (Apache 2.0). Its library and small speech model are too big for this repo, so the
// build fetches them from their own releases and checks that they are exactly the files expected.
val speech = layout.buildDirectory.dir("speech")
val fetchSpeech by tasks.registering {
    val out = speech.get().asFile
    outputs.dir(out)
    doLast {
        val from = "https://github.com/k2-fsa/sherpa-onnx/releases/download"
        fun fetch(url: String, sha: String, to: File) {
            fun sum() = MessageDigest.getInstance("SHA-256").digest(to.readBytes()).joinToString("") { "%02x".format(it) }
            if (to.exists() && sum() == sha) return
            to.parentFile.mkdirs(); URI(url).toURL().openStream().use { i -> to.outputStream().use { i.copyTo(it) } }
            check(sum() == sha) { "${to.name} is not the file expected" }
        }
        fetch("$from/v2.0.4/sherpa-onnx-static-link-onnxruntime-2.0.4.aar", "0a8a733aeec4da28f0a22375606ee1c7d8b9c7125babd707a9a0d4e3a3975087", File(out, "sherpa-onnx.aar"))
        val pack = File(out, "model.tar.bz2")
        fetch("$from/kws-models/sherpa-onnx-kws-zipformer-zh-en-3M-2025-12-20.tar.bz2", "68447f4fbc67e70eee3a93961f36e81e98f47aef73ce7e7ca00885c6cd3616a6", pack)
        copy {
            from(tarTree(resources.bzip2(pack))) { include("**/*chunk-16*encoder*", "**/encoder*chunk-16*.int8.onnx", "**/decoder*chunk-16*.onnx", "**/joiner*chunk-16*.int8.onnx", "**/tokens.txt") }
            into(File(out, "assets/ears")); includeEmptyDirs = false
            eachFile { path = if (name == "tokens.txt") name else name.substringBefore("-") + ".onnx" }
        }
    }
}

// The phone page, built with the made-up sample workout, so that a test can open it in a real web view.
val phonePage by tasks.registering(Exec::class) {
    workingDir = rootDir.parentFile
    commandLine("node", "build.js", "web/my-workout.sample.js", layout.buildDirectory.dir("page/assets/page").get().asFile.path)
}

android {
    namespace = "app.dumlo"
    compileSdk = 36
    defaultConfig {
        applicationId = "app.dumlo"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    sourceSets["main"].assets.srcDir(speech.map { it.dir("assets") })
    sourceSets["androidTest"].assets.srcDir(layout.buildDirectory.dir("page/assets"))
    buildTypes {
        // A test build sits beside a released one on the same phone
        debug { applicationIdSuffix = ".test"; versionNameSuffix = "-test" }
        release { isMinifyEnabled = false }
    }
    splits { abi { isEnable = true; reset(); include("arm64-v8a", "armeabi-v7a", "x86_64"); isUniversalApk = false } }
    androidResources { noCompress += listOf("onnx", "txt") }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    packaging { jniLibs.useLegacyPackaging = false }
    // NotificationPermission: the one notification belongs to a media session, which Android lets through without asking
    lint { abortOnError = true; checkDependencies = false; disable += listOf("NotificationPermission", "SetTextI18n", "HardcodedText", "GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi") }
}
kotlin { jvmToolchain(17) }

tasks.named("preBuild") { dependsOn(fetchSpeech) }
tasks.matching { it.name.startsWith("merge") && it.name.contains("AndroidTestAssets") }.configureEach { dependsOn(phonePage) }

dependencies {
    implementation(files(speech.map { it.file("sherpa-onnx.aar") }))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("org.robolectric:robolectric:4.16")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
}
