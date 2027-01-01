import java.util.Properties

// 第三方协议常量：优先从本机 local.properties（已 gitignore）注入 BuildConfig；
// 开源构建缺少这些键时为空串，运行时由 ObfuscatedKeys 里的混淆常量兜底，保证功能仍可运行。
val localSecrets = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun localSecret(name: String): String = "\"" +
    (localSecrets.getProperty(name) ?: "").replace("\\", "\\\\").replace("\"", "\\\"") + "\""

// 版本号唯一维护点：versionName/versionCode 与 release 输出文件名都引用这里
val appVersionCode = 20
val appVersionName = "0.0.3"

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.fengshao.school"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.fengshao.school"
        minSdk = 26
        targetSdk = 36
        // 从 0.0.1 起，versionCode 独立自增
        versionCode = appVersionCode
        versionName = appVersionName
        // 脱敏后的第三方协议常量（本机 local.properties 可覆盖；缺省用代码内混淆常量兜底）
        buildConfigField("String", "CHAOXING_AES_KEY", localSecret("chaoxing.aes.key"))
    }

    packaging {
        resources {
            // 闭源 AAR 经 R8 后 kotlin_module 名可能带模块分隔符，屏蔽避免合并报错
            excludes += "META-INF/*.kotlin_module"
        }
    }

    // 签名：正式密钥库放在项目根的 timetable-release.jks，凭据在 keystore.properties。
    // 未提供密钥时生成未签名 release，绝不使用调试签名冒充正式发布。
    signingConfigs {
        create("release") {
            val propsFile = rootProject.file(
                providers.gradleProperty("releaseSigningProperties").getOrElse("keystore.properties")
            )
            val props = Properties()
            if (propsFile.exists()) {
                propsFile.inputStream().use { props.load(it) }
            }
            val sf = props.getProperty("storeFile")?.let { p -> rootProject.file(p) }
            if (sf != null && sf.exists()) {
                storeFile = sf
                storePassword = props.getProperty("storePassword")
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
            } else {
                logger.lifecycle("未找到 release 密钥库，将生成未签名 release 包")
            }
        }
        // 设备上已装包用的是手机端那台机器生成的 debug keystore（CN=Android Debug，
        // 报 INSTALL_FAILED_UPDATE_INCOMPATIBLE。用 -PphoneDebugSigningProperties=…
        // 指定那台机器导出的 keystore 即可覆盖安装，默认行为不变。
        if (providers.gradleProperty("phoneDebugSigningProperties").isPresent) {
            create("phoneDebug") {
                val propsFile = rootProject.file(
                    providers.gradleProperty("phoneDebugSigningProperties").get()
                )
                val props = Properties()
                if (propsFile.exists()) {
                    propsFile.inputStream().use { props.load(it) }
                }
                storeFile = props.getProperty("storeFile")?.let { p -> rootProject.file(p) }
                storePassword = props.getProperty("storePassword")
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            ndk {
                // debug 同时保留 x86_64 供模拟器调试
                abiFilters += listOf("arm64-v8a", "x86_64")
            }
            if (providers.gradleProperty("phoneDebugSigningProperties").isPresent) {
                signingConfig = signingConfigs.getByName("phoneDebug")
            }
        }
        release {
            ndk {
                // release 只保留 arm64-v8a，减小包体
                abiFilters += listOf("arm64-v8a")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            // 私有签名凭据只从本机文件读取；没有密钥库时不挂签名配置，产出未签名 Release 包
            signingConfigs.getByName("release").takeIf { it.storeFile != null }?.let { signingConfig = it }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    // 注：ABI 分包（splits.abi）与 defaultConfig.ndk.abiFilters 互斥，不能并存。
    // 这里走更直接的"按 buildType 选 ABI"路线：debug 双 ABI，release 只 arm64-v8a。
    // 如果日后需要给模拟器出 release，把上面 defaultConfig.ndk 改成 isRelease 时仍含两个 ABI，
    // 并解除这行注释启用 splits + androidComponents 的 versionCode 偏移。

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

// release 包输出文件名引用 appVersionName，避免版本号两处维护
androidComponents {
    onVariants { variant ->
        if (variant.name == "release") {
            variant.outputs.forEach { output ->
                (output as com.android.build.api.variant.impl.VariantOutputImpl)
                    .outputFileName.set("fuxinkoudai-v$appVersionName.apk")
            }
        }
    }
}

// 本适配直连 jw-api.fjpit.com，不再需要内嵌 Python 运行时（Chaquopy）。

// （若启用 splits.abi，需在此处用 androidComponents 区分各 ABI 的 versionCode，
//  避免相同 versionCode 跨 ABI 时包管理器报冲突。当前走"按 buildType 选 ABI"路线，
//  单 ABI 不需要 versionCode 偏移。）

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.appcompat)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)

    // 液态玻璃：SDF 折射 + 色散 + 高光（参考 QWEA0/Liquid-Glass-Android，其 Compose 版为 Kyant0/backdrop）
    implementation(libs.backdrop)
    implementation(libs.kyant.shapes)

    // 闭源协议模块（半开源）：完整开发树编译 :closed 源码；公开快照使用预编译 closed.aar
    if (findProject(":closed") != null) {
        implementation(project(":closed"))
    } else {
        implementation(files("libs/closed.aar"))
    }
    // 网络与序列化
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)

    // 支付宝支付：电费充值走 prepayOrder 返回的 mobile.securitypay.pay 快捷支付串，
    implementation(libs.alipay.sdk)

    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.json.test)
}
