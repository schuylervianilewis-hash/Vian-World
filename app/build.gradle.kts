import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    alias(libs.plugins.android.application)
    id("org.jetbrains.kotlin.plugin.compose")
    alias(libs.plugins.ksp)
}

tasks.withType<KotlinCompile>().configureEach {
    compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
}

android {
    namespace = "com.example"
    compileSdk = 37

    defaultConfig {
        applicationId = "shura.el.viabhronicat"
        minSdk = 26
        targetSdk = 34
        // Resolve the Firewall library's retained github flavor for host variants.
        missingDimensionStrategy("version", "github")
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
    buildFeatures {
        compose = true
    }
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            if (providers.gradleProperty("ciTestEvents").orNull == "true") {
                it.testLogging {
                    events("started", "passed", "skipped", "failed")
                    exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
                }
            }
        }
    }
}

dependencies {
    implementation(project(":launcher"))
    implementation(project(":firewall"))
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation("androidx.compose.material:material-icons-extended")
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.viewpager2:viewpager2:1.1.0")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    implementation("androidx.browser:browser:1.8.0")
    implementation("androidx.documentfile:documentfile:1.0.1")
    // Translation engine intentionally excluded; UI and persisted preferences remain.
    implementation("androidx.camera:camera-camera2:1.3.4")
    implementation("androidx.camera:camera-lifecycle:1.3.4")
    implementation("androidx.camera:camera-view:1.3.4")
    testImplementation(libs.junit)
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation(libs.json)
}

val generateSpeedIcons = tasks.register<Exec>("generateSpeedIcons") {
    description = "Generates pre-rendered 96x96 status-bar speed icons and provider table before build"
    workingDir = rootProject.projectDir
    commandLine = listOf("python3", "tools/generate_speed_icons.py")
}

tasks.named("preBuild").configure {
    dependsOn(generateSpeedIcons)
}

tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    if (providers.gradleProperty("excludeReaderMiniAppTest").orNull == "true") {
        filter {
            excludeTestsMatching("com.example.feature.reader.ReaderMiniAppTest")
        }
    }

    if (providers.gradleProperty("excludeReaderProgressRegressionTest").orNull == "true") {
        filter {
            excludeTestsMatching("com.example.feature.reader.ReaderArchitectureAndBackupTest.testPreventFalseNextProgressShortChapterCompletionAndResumeSeparation")
        }
    }
}
