plugins {
    id("com.android.application")
}

// The official release build from Mozilla, changed only in its own pull request.
val engineVersion = "162.0.20261218144139"

val revision = providers.exec { commandLine("git", "rev-parse", "--short=10", "HEAD"); isIgnoreExitValue = true }
    .standardOutput.asText.map { it.trim().ifEmpty { "unknown" } }

android {
    namespace = "com.goreecloud.browser"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "com.goreecloud.browser"
        minSdk = 28
        targetSdk = 36
        versionCode = 1
        versionName = "0.0.1-dev.1"
        buildConfigField("String", "REVISION", "\"${revision.get()}\"")
        buildConfigField("String", "ENGINE", "\"$engineVersion\"")
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildTypes {
        release { isMinifyEnabled = true; isShrinkResources = true; proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard.pro") }
        // Release code plus the test controls in src/proof, under its own package name.
        // Never the package that people keep.
        create("proof") {
            initWith(getByName("release"))
            applicationIdSuffix = ".proof"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }
    splits { abi { isEnable = true; reset(); include("arm64-v8a", "x86_64"); isUniversalApk = false } }
    buildFeatures { buildConfig = true }
    lint { abortOnError = true }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    implementation("org.mozilla.geckoview:geckoview:$engineVersion")
    implementation("androidx.annotation:annotation-experimental:1.6.0")
    testImplementation("junit:junit:4.13.2")
}
