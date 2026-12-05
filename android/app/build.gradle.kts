plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

fun booleanOption(name: String): Boolean {
    val value = providers.gradleProperty(name).orElse("false").get()
    require(value == "true" || value == "false") { "$name must be true or false" }
    return value == "true"
}

val displayMode = providers.gradleProperty("displayMode").orElse("webview").get()
require(displayMode == "webview" || displayMode == "chrome") {
    "displayMode must be webview or chrome"
}
val cameraEnabled = booleanOption("enableCamera")
val microphoneEnabled = booleanOption("enableMicrophone")
val locationEnabled = booleanOption("enableLocation")

val generatedManifest = layout.buildDirectory.file("generated/webtoapk/AndroidManifest.xml")
val generateWebToApkManifest by tasks.registering {
    val template = layout.projectDirectory.file("src/main/AndroidManifest.xml")
    inputs.file(template)
    inputs.property("camera", cameraEnabled)
    inputs.property("microphone", microphoneEnabled)
    inputs.property("location", locationEnabled)
    outputs.file(generatedManifest)
    doLast {
        fun declarations(enabled: Boolean, permissions: List<String>, features: List<String>): String {
            val node = if (enabled) "" else """ tools:node="remove""""
            return (permissions.map { """    <uses-permission android:name="$it"$node />""" } +
                features.map { """    <uses-feature android:name="$it" android:required="false"$node />""" })
                .joinToString("\n")
        }
        val optionalFeatures = listOf(
            declarations(cameraEnabled, listOf("android.permission.CAMERA"),
                listOf("android.hardware.camera", "android.hardware.camera.autofocus")),
            declarations(microphoneEnabled, listOf("android.permission.RECORD_AUDIO"),
                listOf("android.hardware.microphone")),
            declarations(locationEnabled,
                listOf("android.permission.ACCESS_COARSE_LOCATION", "android.permission.ACCESS_FINE_LOCATION"),
                listOf("android.hardware.location", "android.hardware.location.gps"))
        ).joinToString("\n")
        val text = template.asFile.readText()
        val marker = "<!-- WEBTOAPK_OPTIONAL_FEATURES -->"
        check(text.contains(marker)) { "Optional feature marker is missing from AndroidManifest.xml" }
        val output = generatedManifest.get().asFile
        output.parentFile.mkdirs()
        output.writeText(text.replace(marker, optionalFeatures.trimStart()))
    }
}

android {
    namespace = "com.template.webviewapp"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.webviewapp"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        resValue("string", "app_name", "WebApp")
        buildConfigField("String", "TARGET_URL", "\"https://example.com\"")
        buildConfigField("boolean", "IS_FULLSCREEN", "true")
        buildConfigField("boolean", "INCLUDE_CHROME", (displayMode == "chrome").toString())
        buildConfigField("boolean", "ENABLE_CAMERA", cameraEnabled.toString())
        buildConfigField("boolean", "ENABLE_MICROPHONE", microphoneEnabled.toString())
        buildConfigField("boolean", "ENABLE_LOCATION", locationEnabled.toString())
    }

    buildTypes {
        create("optimized") {
            initWith(getByName("debug"))
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            matchingFallbacks += "debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    sourceSets.getByName("main").apply {
        manifest.srcFile(generatedManifest)
        java.srcDir("src/$displayMode/java")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

tasks.named("preBuild").configure {
    dependsOn(generateWebToApkManifest)
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.webkit:webkit:1.14.0")
    implementation("androidx.credentials:credentials:1.6.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.6.0")
    implementation("androidx.activity:activity-ktx:1.9.1")
    if (displayMode == "chrome") {
        implementation("androidx.browser:browser:1.8.0")
    }
    implementation("com.google.android.material:material:1.12.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}
