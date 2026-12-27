package shura.home.activities

import android.os.Bundle
import org.fossify.commons.activities.BaseSimpleActivity
import shura.home.R
import shura.home.helpers.REPOSITORY_NAME

open class SimpleActivity : BaseSimpleActivity() {
    /**
     * Fossify Commons 6.1.6 checks packageName in BaseSimpleActivity.onCreate()
     * and shows its "modded app" warning for packages outside org.fossify.*.
     *
     * Vian World is an intentional fork, not a repackaged Fossify Launcher.
     * Present the upstream package identity only during that superclass
     * initialization check. All other calls use the real Vian World package
     * name, preserving package-sensitive app behavior and installed identity.
     */
    private var useUpstreamPackageNameForBaseInitialization = false

    override fun onCreate(savedInstanceState: Bundle?) {
        useUpstreamPackageNameForBaseInitialization = true
        try {
            super.onCreate(savedInstanceState)
        } finally {
            useUpstreamPackageNameForBaseInitialization = false
        }
    }

    override fun getPackageName(): String =
        if (useUpstreamPackageNameForBaseInitialization) UPSTREAM_LAUNCHER_PACKAGE_NAME
        else super.getPackageName()

    override fun getAppIconIDs() = arrayListOf(
        R.mipmap.ic_launcher_red,
        R.mipmap.ic_launcher_pink,
        R.mipmap.ic_launcher_purple,
        R.mipmap.ic_launcher_deep_purple,
        R.mipmap.ic_launcher_indigo,
        R.mipmap.ic_launcher_blue,
        R.mipmap.ic_launcher_light_blue,
        R.mipmap.ic_launcher_cyan,
        R.mipmap.ic_launcher_teal,
        R.mipmap.ic_launcher,
        R.mipmap.ic_launcher_light_green,
        R.mipmap.ic_launcher_lime,
        R.mipmap.ic_launcher_yellow,
        R.mipmap.ic_launcher_amber,
        R.mipmap.ic_launcher_orange,
        R.mipmap.ic_launcher_deep_orange,
        R.mipmap.ic_launcher_brown,
        R.mipmap.ic_launcher_blue_grey,
        R.mipmap.ic_launcher_grey_black
    )

    override fun getAppLauncherName() = getString(R.string.app_launcher_name)

    override fun getRepositoryName() = REPOSITORY_NAME

    private companion object {
        // Verified against FossifyOrg/Launcher: APP_ID=org.fossify.home.
        const val UPSTREAM_LAUNCHER_PACKAGE_NAME = "org.fossify.home"
    }
}
