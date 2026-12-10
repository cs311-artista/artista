// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
import com.ncorti.ktfmt.gradle.tasks.KtfmtCheckTask
import com.ncorti.ktfmt.gradle.tasks.KtfmtFormatTask
import java.io.FileInputStream
import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.androidApplication)
  alias(libs.plugins.kotlinCompose)
  alias(libs.plugins.ktfmt)
  alias(libs.plugins.sonar)
  alias(libs.plugins.gms)
  id("jacoco")
}

android {
  namespace = "com.artista.artista"
  compileSdk = 37

  // Load the API key from local.properies
  val localProperties = Properties()
  val localPropertiesFile = rootProject.file("local.properties")
  if (localPropertiesFile.exists()) {
    localProperties.load(FileInputStream(localPropertiesFile))
  }

  // Load Google Maps API key
  val mapsApiKey: String = localProperties.getProperty("MAPS_API_KEY") ?: ""
  val orsApiKey: String = localProperties.getProperty("ORS_API_KEY") ?: ""

  defaultConfig {
    applicationId = "com.artista.artista"
    minSdk = 28
    targetSdk = 34
    versionCode = 1
    versionName = "1.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    vectorDrawables { useSupportLibrary = true }

    // Placeholder GoogleMaps API key for Manifest merger
    manifestPlaceholders["MAPS_API_KEY"] = mapsApiKey
    buildConfigField("String", "ORS_API_KEY", "\"$orsApiKey\"")
  }

  buildTypes {
    release {
      isMinifyEnabled = true // removes unused code from release build by enabling ProGuard.
      isShrinkResources = true // removes unused resource from release build.
      proguardFiles(
          getDefaultProguardFile("proguard-android-optimize.txt"),
          "proguard-rules.pro",
      ) // defines which files should not be shrunk, if any.
      // Google Sign-In (SHA-1 registered in Firebase) keeps working.
      signingConfig = signingConfigs.getByName("debug")
    }

    debug {
      enableUnitTestCoverage = true
      enableAndroidTestCoverage = true
    }
  }

  testCoverage { jacocoVersion = "0.8.11" }

  buildFeatures {
    compose = true
    buildConfig = true
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }

  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      isReturnDefaultValues = true
    }
  }

  // Robolectric needs to be run only in debug. But its tests are placed in the shared source set
  // (test)
  // The next lines transfers the src/test/* from shared to the testDebug one
  //
  // This prevent errors from occurring during unit tests
  sourceSets.getByName("testDebug") {
    val test = sourceSets.getByName("test")

    java.directories.clear()
    java.directories.addAll(test.java.directories)
    kotlin.directories.add("src/sharedTest/java")
    res.directories.clear()
    res.directories.addAll(test.res.directories)
    resources.directories.clear()
    resources.directories.addAll(test.resources.directories)
  }

  sourceSets.getByName("test") {
    java.directories.clear()
    res.directories.clear()
    resources.directories.clear()
  }

  // Test builders shared by the unit and instrumented suites, so each fixture exists only once.
  sourceSets.getByName("androidTest") { kotlin.directories.add("src/sharedTest/java") }
}

// With AGP 9+ the JVM target is set outside the Android block.
kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

// ktfmt only sees the directories a source set had when it was created, so it misses the shared
// test directory added above. These tasks check and format it with the same ktfmt options.
val ktfmtCheckSharedTest by
    tasks.registering(KtfmtCheckTask::class) {
      description = "Run Ktfmt formatter validation for the shared test sources"
      source("src/sharedTest/java")
      include("**/*.kt")
    }

val ktfmtFormatSharedTest by
    tasks.registering(KtfmtFormatTask::class) {
      description = "Run Ktfmt formatter for the shared test sources"
      source("src/sharedTest/java")
      include("**/*.kt")
    }

tasks.named("ktfmtCheck") { dependsOn(ktfmtCheckSharedTest) }

tasks.named("ktfmtFormat") { dependsOn(ktfmtFormatSharedTest) }

tasks.named("check") { dependsOn(ktfmtCheckSharedTest) }

sonar {
  properties {
    property("sonar.projectKey", "cs311-artista_artista")
    property("sonar.projectName", "artista")
    property("sonar.organization", "cs311-artista-2027")
    property("sonar.host.url", "https://sonarcloud.io")
    // Comma-separated paths to the various directories containing the *.xml JUnit report files.
    // Each path may be absolute or relative to the project base directory.
    property(
        "sonar.junit.reportPaths",
        "${project.layout.buildDirectory.get()}/test-results/testDebugunitTest/",
    )
    // Paths to xml files with Android Lint issues. If the main flavor is changed, this file will
    // have to be changed too.
    property(
        "sonar.androidLint.reportPaths",
        "${project.layout.buildDirectory.get()}/reports/lint-results-debug.xml",
    )
    // Paths to JaCoCo XML coverage report files.
    property(
        "sonar.coverage.jacoco.xmlReportPaths",
        "${project.layout.buildDirectory.get()}/reports/jacoco/jacocoTestReport/jacocoTestReport.xml",
    )
  }
}

// When a library is used both by robolectric and connected tests, use this function
fun DependencyHandlerScope.globalTestImplementation(dep: Any) {
  androidTestImplementation(dep)
  testImplementation(dep)
}

dependencies {
  implementation(libs.androidx.compose.ui.text)
  // Core AndroidX and Material
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.appcompat)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.material)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.kotlinx.coroutines.play.services)
  implementation(libs.okhttp)

  // Firebase
  implementation(platform(libs.firebase.bom))
  androidTestImplementation(platform(libs.firebase.bom))
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.auth)

  // Google authentication and Credential Manager
  implementation(libs.play.services.auth)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services.auth)
  implementation(libs.google.id)

  // Jetpack Compose
  implementation(platform(libs.compose.bom))
  testImplementation(platform(libs.compose.bom))
  androidTestImplementation(platform(libs.compose.bom))
  implementation(libs.compose.ui)
  implementation(libs.compose.ui.graphics)
  implementation(libs.compose.material3)
  implementation(libs.compose.material.icons.core)
  implementation(libs.compose.activity)
  implementation(libs.compose.viewmodel)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.compose.preview)
  debugImplementation(libs.compose.tooling)
  implementation(libs.androidx.compose.material.icons.extended)

  // Android and Compose test libraries
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  globalTestImplementation(libs.androidx.junit)
  globalTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.espresso.intents)
  globalTestImplementation(libs.compose.test.junit)
  debugImplementation(libs.compose.test.manifest)

  // ---------------- Google Maps Compose ----------------
  // Compose integration for the Google Maps SDK.
  implementation(libs.maps.compose)
  implementation(libs.play.services.location)

  // ---------------- Coil image loading ----------------
  // Loads artwork images from Wikimedia Commons, reusing OkHttp for the network layer.
  implementation(libs.coil.compose)
  implementation(libs.coil.network.okhttp)
  // The fake engine is used by the Robolectric and the instrumented tests alike, so a screen's
  // picture is tested the same way on a device, without ever reaching the network.
  globalTestImplementation(libs.coil.test)

  // --------- Kaspresso test framework ----------
  globalTestImplementation(libs.kaspresso)
  globalTestImplementation(libs.kaspresso.compose)

  // Robolectric
  testImplementation(libs.robolectric)
  testImplementation(libs.kotlinx.coroutines.test)

  // MockK
  testImplementation(libs.mockk)
}

tasks.withType<Test> {
  systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")

  // Configure Jacoco for each tests
  configure<JacocoTaskExtension> {
    isIncludeNoLocationClasses = true
    excludes = listOf("jdk.internal.*")
  }
}

tasks.register("jacocoTestReport", JacocoReport::class) {
  mustRunAfter("testDebugUnitTest", "connectedDebugAndroidTest")

  reports {
    xml.required = true
    html.required = true
  }

  val fileFilter =
      listOf(
          "**/R.class",
          "**/R$*.class",
          "**/BuildConfig.*",
          "**/Manifest*.*",
          "**/*Test*.*",
          "android/**/*.*",
      )

  val debugTree =
      fileTree(project.layout.buildDirectory) {
        include(
            // AGP 9 compiles Kotlin with its built-in compiler, which writes here
            "intermediates/built_in_kotlinc/debug/compileDebugKotlin/classes/**",
            // Fallback for the AGP 8 layout
            "tmp/kotlin-classes/debug/**",
        )
        exclude(fileFilter)
      }

  val mainSrc = "${project.layout.projectDirectory}/src/main/java"
  sourceDirectories.setFrom(files(mainSrc))
  classDirectories.setFrom(files(debugTree))
  executionData.setFrom(
      fileTree(project.layout.buildDirectory.get()) {
        include("outputs/unit_test_code_coverage/debugUnitTest/testDebugUnitTest.exec")
        include("outputs/code_coverage/debugAndroidTest/connected/*/coverage.ec")
        // E2E coverage copied aside by CI before the second connected run overwrites it
        include("outputs/code_coverage/e2e/*/coverage.ec")
      }
  )
}

configurations.forEach { configuration ->
  configuration.exclude(group = "com.google.protobuf", module = "protobuf-lite")
}
