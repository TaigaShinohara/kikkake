import java.security.KeyStore
import java.security.MessageDigest
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
// 署名：kikkake 専用鍵（1Password「kikkake / Android署名 / 現役」）。
// 鍵があるときは指紋を照合し、違えばビルドを止める。今までの署名設定はそのまま。
// 鍵が無いとき（CI や確認用の環境）は鍵を作らず、Android の標準デバッグ署名に落とす。
val keyRoot = rootProject.projectDir
val keystoreFile = keyRoot.resolve(".local/kikkake.keystore")
val propsFile = keyRoot.resolve(".local/signing.properties")
val hasSigningKey = keystoreFile.isFile && propsFile.isFile
val signingProps = Properties().apply { if (hasSigningKey) propsFile.inputStream().use { load(it) } }
val expectedCertSha256 = "6f8a01f39c5696c348a2773c6bb00d4fa4e69fb09ce0516c8a1d9a1b0ac08278"
if (hasSigningKey) {
    val actualCertSha256 = KeyStore.getInstance("PKCS12").run {
        keystoreFile.inputStream().use { load(it, signingProps.getProperty("storePassword").toCharArray()) }
        val cert = getCertificate(signingProps.getProperty("keyAlias"))
            ?: throw GradleException("Refusing to build: signing key alias not found.")
        MessageDigest.getInstance("SHA-256").digest(cert.encoded).joinToString("") { "%02x".format(it) }
    }
    if (actualCertSha256 != expectedCertSha256) {
        throw GradleException("Refusing to build: signing certificate is $actualCertSha256, expected $expectedCertSha256.")
    }
}

android {
    namespace = "com.taigashinohara.kikkake"
    compileSdk = 36
    buildToolsVersion = "35.0.0"
    defaultConfig {
        applicationId = "com.taigashinohara.kikkake"
        minSdk = 26
        targetSdk = 36
        versionCode = 62
        versionName = "2.22.1"
    }
    signingConfigs {
        if (hasSigningKey) {
            create("persistent") {
                storeFile = keystoreFile
                storePassword = signingProps.getProperty("storePassword")
                keyAlias = signingProps.getProperty("keyAlias")
                keyPassword = signingProps.getProperty("keyPassword")
            }
        }
    }
    buildTypes {
        debug { if (hasSigningKey) signingConfig = signingConfigs.getByName("persistent") }
        release {
            // 端末AI（ML Kit GenAI）の組み込みガイドの最重要ルール：R8 を明示 OFF。
            // ON だと GenAI のクラスが変換され、実機で生成だけが静かに失敗する（v2.15.1 の ON は誤りだった）
            isMinifyEnabled = false
            isShrinkResources = false
            // 専用鍵があるときは今までどおり。無いときだけ標準のデバッグ署名を使う（鍵ファイルは作らない）
            signingConfig = if (hasSigningKey) signingConfigs.getByName("persistent") else signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
    buildFeatures { compose = true }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
    // 実機なし検証（標準 2026-11-23）：Robolectric がアプリのリソースを読めるようにする
    testOptions { unitTests.isIncludeAndroidResources = true }
}

// 実機なし検証の実行設定：Robolectric／Roborazzi はメモリを使うのでヒープを広げる。
// android-all の取得方法（オフライン種まき）は run-tests.sh 側で指定する
tasks.withType<Test>().configureEach {
    maxHeapSize = "1536m"
    // Robolectric の android-all は、Google が配る Maven Central の公式ミラーから取る。
    // CI の共有IPでは本家に断られ、テストが始まる前に全滅することがある（2026-12-27）
    systemProperty("robolectric.dependency.repo.id", "google-maven-central")
    systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2/")
    // スクショのゴールデン照合／再記録の切り替え。run-tests.sh が -Proborazzi.test.verify=true などで渡す
    listOf("roborazzi.test.verify", "roborazzi.test.record").forEach { key ->
        providers.gradleProperty(key).orNull?.let { systemProperty(key, it) }
    }
}

// このVMでは Gradle の Test タスク自体が結果集計で落ちる（既知）ため、テストは JUnitCore で直接回す。
// その実行用クラスパスを取り出すためのタスク（docs/VERIFICATION.md 参照）
tasks.register("printUnitTestClasspath") {
    // NOTE: Test タスクのクラスパスを inputs.files に配線すると、Gradle が testDebugUnitTest 自体を
    // タスクグラフへ引き込み、このVMでは動かない Gradle Test Executor が走ってしまう。
    // コンパイルタスクへだけ依存し、クラスパスは doLast で遅延読みする（QRいっき読みと同方式）。
    // test_config.properties は、run-tests.sh が設定生成タスクをコマンドラインから明示実行して用意する
    // 本体クラスは runtime_app_classes_jar の classes.jar 経由でクラスパスに入る。その生成タスクは
    // Test タスクの依存にしかおらず、明示しないと jar が古いまま／無いままになり実行時に
    // NoSuchMethodError／NoClassDefFoundError になる（2026-11-24 v2.3.0 で踏んだ）
    dependsOn("compileDebugUnitTestKotlin", "bundleDebugClassesToRuntimeJar")
    val testTask = tasks.named<Test>("testDebugUnitTest")
    val out = layout.buildDirectory.file("unitTestClasspath.txt")
    outputs.file(out)
    doLast {
        out.get().asFile.writeText(testTask.get().classpath.files.joinToString(File.pathSeparator) { it.absolutePath })
        println("Wrote ${out.get().asFile.absolutePath}")
    }
}
dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("androidx.work:work-runtime-ktx:2.9.0")
    implementation("androidx.core:core-ktx:1.15.0")
    // 端末内AI（Gemini Nano）への質問用。対応端末でのみ動く
    implementation("com.google.mlkit:genai-prompt:1.0.0-beta4")
    // 場所きっかけのジオフェンス（端末側で低電力に出入りを見張る）。開発者サービスは ML Kit で既に使っている
    implementation("com.google.android.gms:play-services-location:21.3.0")
    // JavaScript実行用（解釈モードで動かす）
    implementation("org.mozilla:rhino:1.7.15")
    testImplementation("junit:junit:4.13.2")
    // 実機なし検証（標準 2026-11-23）：JVM上で画面の見た目と遷移を交付前に確かめる
    testImplementation(platform("androidx.compose:compose-bom:2024.12.01"))
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.35.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.35.0")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.test.ext:junit:1.2.1")
}
