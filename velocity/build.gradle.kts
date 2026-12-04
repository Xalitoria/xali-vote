import mc.xalitoria.gradle.sibling

plugins {
    kotlin("plugin.serialization")
    alias(libs.plugins.shadow)
}

// Declared with api, so the proxy downloads the libraries when the plugin loads (Velocity has none of them) and the
// plugin gets a loader class; nothing declared with api is shaded.
dependencies {
    implementation(sibling("common"))

    api(kotlin("stdlib"))
    api(libs.kotlinx.coroutines)
    api(libs.kotlinx.serialization)
    api(libs.kaml)
    api(libs.bundles.exposed)
    api(libs.xalicraft.database)
    api(libs.xalicraft.util.velocity)
    api(libs.xalicraft.link)

    compileOnly(libs.velocity.api)
    compileOnly(libs.nuvotifier.velocity)
    compileOnly(libs.xali.staff.api)

    testImplementation(libs.velocity.api)
    testImplementation(libs.xali.staff.api)
}

tasks {
    jar { enabled = false }
    test { useJUnitPlatform() }
    shadowJar {
        minimize()
    }
    build {
        dependsOn(shadowJar)
    }
}
