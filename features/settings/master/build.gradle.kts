plugins {
    id("proton.android.authenticator.plugins.libraries.feature")
}

android {
    namespace = "proton.android.authenticator.features.settings.master"
}

androidComponents {
    beforeVariants { variant ->
        variant.enableAndroidTest = false
    }
}

dependencies {
    implementation(projects.business.anonymousData)
    implementation(projects.business.appLock)
    implementation(projects.business.biometrics)
    implementation(projects.business.entries)
    implementation(projects.business.protonApps)
    implementation(projects.business.settings)
    implementation(projects.business.users)

    implementation(libs.core.account)
    implementation(libs.core.auth)
    implementation(libs.core.domain)
}
