package com.mwagent.system.control

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemSettingsTest {
    @Test
    fun `the supported settings have unique stable keys and readable labels`() {
        val keys = SystemSetting.entries.map { it.key }

        assertEquals(
            listOf(
                "settings", "wifi", "bluetooth", "connected_devices", "network", "data_roaming",
                "airplane_mode", "hotspot", "vpn", "nfc", "cast", "location", "display",
                "night_display", "sound", "do_not_disturb", "notifications", "notification_access",
                "apps", "default_apps", "app_details", "app_notifications", "battery", "battery_saver",
                "battery_optimization", "storage", "security", "biometrics", "privacy", "accessibility",
                "developer_options", "about_phone", "date_time", "language", "keyboard",
                "overlay_permission", "modify_system_settings", "unknown_sources", "all_files_access",
            ),
            keys,
        )
        assertEquals(keys.size, keys.toSet().size)
        assertTrue(SystemSetting.entries.all { it.label.isNotBlank() && it.intentAction.isNotBlank() })
        assertEquals("Wi-Fi", SystemSetting.WIFI.label)
        assertEquals("App info", SystemSetting.APP_DETAILS.label)
        assertEquals("All files access", SystemSetting.ALL_FILES_ACCESS.label)
    }

    @Test
    fun `setting lookup is exact and rejects missing keys`() {
        SystemSetting.entries.forEach { assertEquals(it, SystemSetting.of(it.key)) }
        assertNull(SystemSetting.of(null))
        assertNull(SystemSetting.of(""))
        assertNull(SystemSetting.of("WiFi"))
        assertNull(SystemSetting.of("wifi "))
    }

    @Test
    fun `app modes distinguish required optional and app-agnostic destinations`() {
        val required = setOf(SystemSetting.APP_DETAILS, SystemSetting.APP_NOTIFICATIONS)
        val optionalUri = setOf(
            SystemSetting.OVERLAY_PERMISSION,
            SystemSetting.MODIFY_SYSTEM_SETTINGS,
            SystemSetting.UNKNOWN_SOURCES,
        )
        val optionalAllFiles = SystemSetting.ALL_FILES_ACCESS

        assertEquals(
            setOf(SystemSetting.AppTargetMode.PACKAGE_URI_REQUIRED, SystemSetting.AppTargetMode.EXTRA_PACKAGE_REQUIRED),
            required.map { it.appMode }.toSet(),
        )
        assertTrue(optionalUri.all { it.appMode == SystemSetting.AppTargetMode.OPTIONAL_PACKAGE_URI })
        assertEquals(SystemSetting.AppTargetMode.OPTIONAL_ALL_FILES_URI, optionalAllFiles.appMode)
        SystemSetting.entries.forEach { setting ->
            assertEquals(setting.key, setting in required, setting.requiresApp)
            assertEquals(setting.key, setting in required || setting in optionalUri || setting == optionalAllFiles, setting.acceptsApp)
            if (!setting.acceptsApp) assertEquals(SystemSetting.AppTargetMode.NONE, setting.appMode)
        }
    }

    @Test
    fun `per-app intent configuration identifies package uri versus package extra`() {
        // Local JVM tests use android.jar stubs: inspect intent configuration rather than constructing Intents.
        assertEquals(SystemSetting.AppTargetMode.PACKAGE_URI_REQUIRED, SystemSetting.APP_DETAILS.appMode)
        assertEquals("android.settings.APPLICATION_DETAILS_SETTINGS", SystemSetting.APP_DETAILS.intentAction)
        assertEquals(SystemSetting.AppTargetMode.EXTRA_PACKAGE_REQUIRED, SystemSetting.APP_NOTIFICATIONS.appMode)
        assertEquals("android.settings.APP_NOTIFICATION_SETTINGS", SystemSetting.APP_NOTIFICATIONS.intentAction)
        assertEquals("android.settings.MANAGE_ALL_FILES_ACCESS_PERMISSION", SystemSetting.ALL_FILES_ACCESS.intentAction)
        assertEquals("android.settings.INTERNAL_STORAGE_SETTINGS", SystemSetting.ALL_FILES_ACCESS.fallbackAction)
        assertEquals("android.settings.WIFI_SETTINGS", SystemSetting.WIFI.intentAction)
        assertEquals("android.settings.BLUETOOTH_SETTINGS", SystemSetting.CONNECTED_DEVICES.fallbackAction)
        assertFalse(SystemSetting.WIFI.acceptsApp)
    }

    @Test
    fun `open_setting titles include app only when supplied`() {
        assertEquals("open_setting wifi", PhoneAction.OpenSetting(SystemSetting.WIFI).title())
        assertEquals(
            "open_setting app_details (com.example.reader)",
            PhoneAction.OpenSetting(SystemSetting.APP_DETAILS, "com.example.reader").title(),
        )
    }
}
