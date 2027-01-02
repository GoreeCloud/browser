plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The official release build from Mozilla, changed only in its own pull request.
val engineVersion = "162.0.20261218144139"

fun git(vararg words: String) = providers.exec { commandLine("git", *words); isIgnoreExitValue = true }
    .standardOutput.asText.map { it.trim().ifEmpty { "unknown" } }.get()

android {
    namespace = "com.goreecloud.browser"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "com.goreecloud.browser"
        // Android 10 is the first version where an app can save to Downloads without asking to read all files.
        minSdk = 29
        targetSdk = 36
        versionCode = 6
        versionName = "0.1.0-dev.5"
        buildConfigField("String", "REVISION", "\"${git("rev-parse", "--short=10", "HEAD")}\"")
        buildConfigField("String", "REVISION_DATE", "\"${git("show", "-s", "--format=%cs", "HEAD")}\"")
        buildConfigField("String", "ENGINE", "\"$engineVersion\"")
        buildConfigField("String", "CHANNEL", "\"Development\"")
        buildConfigField("boolean", "PROOF_CONTROLS", "false")
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildTypes {
        release { isMinifyEnabled = true; isShrinkResources = true; proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard.pro") }
        // The same code as a release, under its own name, so trying it never touches the real app.
        create("preview") {
            initWith(getByName("release"))
            applicationIdSuffix = ".preview"
            buildConfigField("String", "CHANNEL", "\"Preview\"")
            matchingFallbacks += "release"
        }
        // Release code plus the test controls in src/proof, under its own package name.
        // Never the package that people keep.
        create("proof") {
            initWith(getByName("release"))
            applicationIdSuffix = ".proof"
            buildConfigField("boolean", "PROOF_CONTROLS", "true")
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }
    splits { abi { isEnable = true; reset(); include("arm64-v8a", "x86_64"); isUniversalApk = false } }
    // Share the simulation state only with the proof APK and local JVM tests.
    sourceSets.getByName("proof").kotlin.directories.add("src/proofModel/kotlin")
    sourceSets.getByName("testDebug").kotlin.directories.add("src/proofModel/kotlin")
    buildFeatures { buildConfig = true; compose = true }
    lint { abortOnError = true }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    implementation("org.mozilla.geckoview:geckoview:$engineVersion")
    implementation("androidx.annotation:annotation-experimental:1.6.0")
    implementation(project(":gc-ui-compose"))
    implementation("androidx.activity:activity-compose:1.13.0")
    testImplementation("junit:junit:4.13.2")
    // Android brings its own copy. Tests that run without Android need this one.
    testImplementation("org.json:json:20250517")
}
