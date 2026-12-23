/*
 * Written in 2026 by Nikomaru <nikomaru@nikomaru.dev>
 *
 * To the extent possible under law, the author(s) have dedicated all copyright and related and neighboring rights to this software to the public domain worldwide.This software is distributed without any warranty.
 *
 * You should have received a copy of the CC0 Public Domain Dedication along with this software.
 * If not, see <http://creativecommons.org/publicdomain/zero/1.0/>.
 */

plugins {
    java
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.shadow)
    alias(libs.plugins.run.paper)
    alias(libs.plugins.resource.factory)
}

group = "party.morino"
version = project.version.toString()

dependencies {
    implementation(project(":common"))
    implementation(project(":api"))
    compileOnly(libs.paper.api)

    implementation(libs.bundles.commands.paper)
    // cloud-kotlin-coroutines が推移的に持ち込む kotlin-reflect は古い版 (2.0.x) になるため、stdlib と同じ版にそろえる
    implementation(libs.kotlin.reflect)

    implementation(libs.kotlinx.serialization.json)
    // config.conf (HOCON) の読み込み
    implementation(libs.kotlinx.serialization.hocon)
    // サーバー間で動物を受け渡すデータベース
    implementation(libs.bundles.database)
    implementation(libs.bundles.coroutines.bukkit)
    // 以前のもりぱボールの中身の読み込み。Paper の Adventure には含まれていない
    implementation(libs.adventure.nbt)

    // JARにバンドル
    implementation(libs.koin.core)

    // テスト依存関係
    testImplementation(libs.paper.api)
    testImplementation(libs.bundles.junit.jupiter)
    testImplementation(libs.bundles.koin.test)
    testImplementation(libs.mockk)
    testImplementation(libs.mock.bukkit)
}

// JAR に同梱する依存。これ以外の runtimeClasspath の外部依存は TazunaLoader が実行時に Paper に取得させる
fun isBundled(
    group: String,
    version: String,
): Boolean =
    // common / api モジュール
    group == "party.morino" ||
        // スナップショット版は Paper が参照する Maven Central のミラーにない (cloud はリリース版を使い、実行時に取得させる)
        version.endsWith("-SNAPSHOT")

// 実行時に使わない依存 (コンパイル時だけ使うアノテーション) は取得させない
fun isCompileOnlyAnnotation(
    group: String,
    module: String,
): Boolean = group == "org.jetbrains" && module == "annotations"

// runtimeClasspath のうち同梱しない外部依存 (KMP は解決済みの -jvm アーティファクトになる)
val runtimeLibraries =
    configurations.runtimeClasspath.map { configuration ->
        configuration.incoming.artifacts.artifacts
            .mapNotNull { it.id.componentIdentifier as? ModuleComponentIdentifier }
            .filterNot { isBundled(it.group, it.version) || isCompileOnlyAnnotation(it.group, it.module) }
            .map { "${it.group}:${it.module}:${it.version}" }
            .distinct()
    }

// TazunaLoader が読み込むライブラリ一覧をリソースとして生成する
val generatePaperLibraries by tasks.registering {
    val libraries = runtimeLibraries
    val outputDirectory = layout.buildDirectory.dir("generated/paper-libraries")
    // 依存が変わったときだけ再生成されるようにする
    inputs.property("libraries", libraries)
    outputs.dir(outputDirectory)
    doLast {
        outputDirectory.get().file("paper-libraries.txt").asFile.writeText(libraries.get().joinToString("\n"))
    }
}

sourceSets.main {
    resources.srcDir(generatePaperLibraries)
}

tasks {
    build {
        dependsOn("shadowJar")
    }
    shadowJar {
        // Paper が実行時に取得するので同梱しない
        dependencies {
            exclude { !isBundled(it.moduleGroup, it.moduleVersion) }
        }
    }
    test {
        useJUnitPlatform()
        testLogging {
            showStandardStreams = true
            events("passed", "skipped", "failed")
            exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        }
    }
    runServer {
        minecraftVersion("26.3")
    }
}

// 実際のサーバーとクライアントで動かすテスト。時間がかかるため build / check には含めず、`:paper:gameTest` で実行する
testing.suites.register<JvmTestSuite>("gameTest") {
    useJUnitJupiter(libs.versions.junit)
    dependencies {
        implementation(libs.fukurou)
        // サーバー上で実行するコードが Bukkit API を使う
        implementation(libs.paper.api)
        // 預けられた動物の数を数えるために、テストからもデータベースに接続する
        runtimeOnly(libs.postgresql)
    }
    targets.configureEach {
        testTask.configure {
            // サーバーに入れるのは、配布するものと同じ JAR
            val pluginJar = tasks.shadowJar.flatMap { it.archiveFile }
            inputs.file(pluginJar).withPropertyName("pluginUnderTest")
            jvmArgumentProviders.add(
                CommandLineArgumentProvider { listOf("-Dfukurou.plugin.tazuna=${pluginJar.get().asFile.absolutePath}") },
            )
            // -Pfukurou.acceptEula=true などの設定をテストの JVM に渡す
            val settings = providers.gradlePropertiesPrefixedBy("fukurou.")
            jvmArgumentProviders.add(CommandLineArgumentProvider { settings.get().map { (key, value) -> "-D$key=$value" } })
            // サーバーを共有するため、1 つの JVM で必ず毎回実行する
            maxParallelForks = 1
            outputs.upToDateWhen { false }
            outputs.cacheIf { false }
        }
    }
}

sourceSets.main {
    resourceFactory {
        paperPluginYaml {
            name = rootProject.name
            version = project.version.toString()
            website = "https://github.com/morinoparty/tazuna"
            main = "$group.tazuna.paper.Tazuna"
            bootstrapper = "$group.tazuna.paper.TazunaBootstrap"
            loader = "$group.tazuna.paper.TazunaLoader"
            apiVersion = "26.3"
        }
    }
}
