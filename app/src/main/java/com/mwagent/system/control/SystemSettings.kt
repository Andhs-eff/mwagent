package com.mwagent.system.control

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

enum class SystemSetting(
    val key: String,
    val label: String,
    val intentAction: String,
    val appMode: AppTargetMode = AppTargetMode.NONE,
    val fallbackAction: String? = null,
) {
    SETTINGS("settings", "Settings", Settings.ACTION_SETTINGS),
    WIFI("wifi", "Wi-Fi", Settings.ACTION_WIFI_SETTINGS),
    BLUETOOTH("bluetooth", "Bluetooth", Settings.ACTION_BLUETOOTH_SETTINGS),
    CONNECTED_DEVICES("connected_devices", "Connected devices", "android.settings.BLUETOOTH_PAIRING_SETTINGS", fallbackAction = Settings.ACTION_BLUETOOTH_SETTINGS),
    NETWORK("network", "Network & internet", Settings.ACTION_WIRELESS_SETTINGS),
    DATA_ROAMING("data_roaming", "Mobile network", Settings.ACTION_DATA_ROAMING_SETTINGS, fallbackAction = Settings.ACTION_WIRELESS_SETTINGS),
    AIRPLANE_MODE("airplane_mode", "Airplane mode", Settings.ACTION_AIRPLANE_MODE_SETTINGS, fallbackAction = Settings.ACTION_WIRELESS_SETTINGS),
    HOTSPOT("hotspot", "Hotspot & tethering", "android.settings.TETHER_SETTINGS", fallbackAction = Settings.ACTION_WIRELESS_SETTINGS),
    VPN("vpn", "VPN", Settings.ACTION_VPN_SETTINGS),
    NFC("nfc", "NFC", Settings.ACTION_NFC_SETTINGS, fallbackAction = Settings.ACTION_WIRELESS_SETTINGS),
    CAST("cast", "Cast", Settings.ACTION_CAST_SETTINGS, fallbackAction = Settings.ACTION_BLUETOOTH_SETTINGS),
    LOCATION("location", "Location", Settings.ACTION_LOCATION_SOURCE_SETTINGS),
    DISPLAY("display", "Display", Settings.ACTION_DISPLAY_SETTINGS),
    NIGHT_DISPLAY("night_display", "Night Light", Settings.ACTION_NIGHT_DISPLAY_SETTINGS, fallbackAction = Settings.ACTION_DISPLAY_SETTINGS),
    SOUND("sound", "Sound & vibration", Settings.ACTION_SOUND_SETTINGS),
    ZEN_MODE("do_not_disturb", "Do Not Disturb", Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS, fallbackAction = Settings.ACTION_SOUND_SETTINGS),
    NOTIFICATIONS("notifications", "Notifications", "android.settings.ALL_APPS_NOTIFICATION_SETTINGS", fallbackAction = Settings.ACTION_SETTINGS),
    NOTIFICATION_ACCESS("notification_access", "Notification access", Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
    APPS("apps", "Apps", Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS),
    DEFAULT_APPS("default_apps", "Default apps", Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
    APP_DETAILS("app_details", "App info", Settings.ACTION_APPLICATION_DETAILS_SETTINGS, appMode = AppTargetMode.PACKAGE_URI_REQUIRED),
    APP_NOTIFICATIONS("app_notifications", "App notifications", Settings.ACTION_APP_NOTIFICATION_SETTINGS, appMode = AppTargetMode.EXTRA_PACKAGE_REQUIRED),
    BATTERY("battery", "Battery", Intent.ACTION_POWER_USAGE_SUMMARY, fallbackAction = Settings.ACTION_BATTERY_SAVER_SETTINGS),
    BATTERY_SAVER("battery_saver", "Battery Saver", Settings.ACTION_BATTERY_SAVER_SETTINGS),
    BATTERY_OPTIMIZATION("battery_optimization", "Battery optimization", Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
    STORAGE("storage", "Storage", Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
    SECURITY("security", "Security", Settings.ACTION_SECURITY_SETTINGS),
    BIOMETRICS("biometrics", "Biometrics", "android.settings.BIOMETRIC_ENROLL", fallbackAction = Settings.ACTION_SECURITY_SETTINGS),
    PRIVACY("privacy", "Privacy", Settings.ACTION_PRIVACY_SETTINGS, fallbackAction = Settings.ACTION_SECURITY_SETTINGS),
    ACCESSIBILITY("accessibility", "Accessibility", Settings.ACTION_ACCESSIBILITY_SETTINGS),
    DEVELOPER_OPTIONS("developer_options", "Developer options", Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, fallbackAction = Settings.ACTION_DEVICE_INFO_SETTINGS),
    DEVICE_INFO("about_phone", "About phone", Settings.ACTION_DEVICE_INFO_SETTINGS),
    DATE_TIME("date_time", "Date & time", Settings.ACTION_DATE_SETTINGS),
    LANGUAGE("language", "Languages", Settings.ACTION_LOCALE_SETTINGS),
    KEYBOARD("keyboard", "On-screen keyboard", Settings.ACTION_INPUT_METHOD_SETTINGS),
    OVERLAY_PERMISSION("overlay_permission", "Display over other apps", Settings.ACTION_MANAGE_OVERLAY_PERMISSION, appMode = AppTargetMode.OPTIONAL_PACKAGE_URI),
    MODIFY_SYSTEM_SETTINGS("modify_system_settings", "Modify system settings", Settings.ACTION_MANAGE_WRITE_SETTINGS, appMode = AppTargetMode.OPTIONAL_PACKAGE_URI),
    UNKNOWN_SOURCES("unknown_sources", "Install unknown apps", Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, appMode = AppTargetMode.OPTIONAL_PACKAGE_URI),
    ALL_FILES_ACCESS("all_files_access", "All files access", "android.settings.MANAGE_ALL_FILES_ACCESS_PERMISSION", appMode = AppTargetMode.OPTIONAL_ALL_FILES_URI, fallbackAction = Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
    ;

    val requiresApp: Boolean
        get() = appMode == AppTargetMode.PACKAGE_URI_REQUIRED || appMode == AppTargetMode.EXTRA_PACKAGE_REQUIRED

    val acceptsApp: Boolean get() = appMode != AppTargetMode.NONE

    fun buildIntents(packageName: String?): List<Intent> {
        val primary = when (appMode) {
            AppTargetMode.NONE -> Intent(intentAction)
            AppTargetMode.PACKAGE_URI_REQUIRED -> Intent(intentAction, packageUri(requireNotNull(packageName)))
            AppTargetMode.EXTRA_PACKAGE_REQUIRED -> Intent(intentAction).putExtra(Settings.EXTRA_APP_PACKAGE, requireNotNull(packageName))
            AppTargetMode.OPTIONAL_PACKAGE_URI -> if (packageName != null) Intent(intentAction, packageUri(packageName)) else Intent(intentAction)
            AppTargetMode.OPTIONAL_ALL_FILES_URI -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && packageName != null) {
                    Intent(ACTION_APP_ALL_FILES_COMPAT, packageUri(packageName))
                } else {
                    Intent(intentAction)
                }
            }
        }
        val candidates = buildList {
            add(primary)
            if (packageName != null && appMode == AppTargetMode.OPTIONAL_ALL_FILES_URI) {
                add(Intent(intentAction))
            }
            fallbackAction?.let { add(Intent(it)) }
        }
        return candidates.map { it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    }

    enum class AppTargetMode {
        NONE,
        PACKAGE_URI_REQUIRED,
        EXTRA_PACKAGE_REQUIRED,
        OPTIONAL_PACKAGE_URI,
        OPTIONAL_ALL_FILES_URI,
    }

    companion object {
        private const val ACTION_APP_ALL_FILES_COMPAT = "android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION"

        fun of(key: String?): SystemSetting? = entries.firstOrNull { it.key == key }

        private fun packageUri(packageName: String): Uri = Uri.fromParts("package", packageName, null)
    }
}
