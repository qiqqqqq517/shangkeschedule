// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.multiplatform.library) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.koin.compiler) apply false
    alias(libs.plugins.androidx.room3) apply false
    alias(libs.plugins.aboutLibraries) apply false
    alias(libs.plugins.wire) apply false
    alias(libs.plugins.detekt) apply false
}

tasks.register("detektAll") {
    group = "verification"
    description = "运行全部模块的 Detekt 静态代码分析（配合各模块 detekt-baseline.xml）。"
    dependsOn(":shared:detekt", ":androidApp:detekt", ":desktopApp:detekt")
}

tasks.register("detektBaselineAll") {
    group = "verification"
    description = "生成或刷新全部模块的 Detekt 存量基线文件。"
    dependsOn(":shared:detektBaseline", ":androidApp:detektBaseline", ":desktopApp:detektBaseline")
}
