# Android TV Wi-Fi Switcher (Device Owner Edition) — Build Specification

This is pop up view

## 1. Project Overview
Build a lightweight, D-pad-friendly **Android TV** application in **Kotlin** using **Jetpack Compose for TV** that allows one-click, silent Wi-Fi network switching on a personal Android TV.

Because Android 10+ restricts standard apps from silently switching Wi-Fi networks, this app is designed to run as a **Device Owner** (`DevicePolicyManager`). It includes:
* One-click silent switching between saved Wi-Fi profiles.
* Live display of the currently connected Wi-Fi SSID and Device Owner status.
* Ability to add and delete saved Wi-Fi networks (SSID + Password) directly on the TV.
* A built-in **"Revoke Device Owner"** escape hatch so the app can be cleanly uninstalled at any time.

---

## 2. Tech Stack & Configuration
* **Language:** Kotlin
* **UI Framework:** Jetpack Compose + Jetpack Compose for TV (`androidx.tv:tv-material`)
* **Build System:** Gradle (Kotlin DSL - `build.gradle.kts`)
* **Package Name:** `com.example.tvwifiswitcher`
* **Min SDK:** 28 (Android 9)
* **Target SDK:** 34 (Android 14)
* **Compile SDK:** 34
* **Storage:** `SharedPreferences` (or `androidx.datastore`) with JSON serialization (`org.json.JSONArray` or `kotlinx.serialization`) to persist saved Wi-Fi profiles locally.

### Required Dependencies (`app/build.gradle.kts`)
```kotlin
dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("androidx.activity:activity-compose:1.9.1")
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    // Jetpack Compose for TV
    implementation("androidx.tv:tv-foundation:1.0.0-alpha11")
    implementation("androidx.tv:tv-material:1.0.0-rc01")
}
```

---

## 3. Project Structure
Create the following file layout inside `app/src/main/`:

```text
app/src/main/
├── AndroidManifest.xml
├── res/
│   └── xml/
│       └── device_admin.xml
└── java/com/example/tvwifiswitcher/
    ├── MainActivity.kt
    ├── admin/
    │   └── MyDeviceAdminReceiver.kt
    ├── data/
    │   ├── WifiProfile.kt
    │   └── WifiProfileRepository.kt
    ├── wifi/
    │   └── WifiSwitcherManager.kt
    └── ui/
        ├── TvWifiApp.kt
        └── AddNetworkDialog.kt
```

---

## 4. Android Manifest & Device Admin Setup

### 4.1 `res/xml/device_admin.xml`
```xml
<?xml version="1.0" encoding="utf-8"?>
<device-admin xmlns:android="http://schemas.android.com/apk/res/android">
    <uses-policies />
</device-admin>
```

### 4.2 `AndroidManifest.xml`
Must include TV Leanback declarations, Wi-Fi/Location permissions, and the `MyDeviceAdminReceiver` registration.

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-permission android:name="android.permission.ACCESS_WIFI_STATE" />
    <uses-permission android:name="android.permission.CHANGE_WIFI_STATE" />
    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
    <uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
    <uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />

    <!-- Android TV Requirements -->
    <uses-feature
        android:name="android.software.leanback"
        android:required="true" />
    <uses-feature
        android:name="android.hardware.touchscreen"
        android:required="false" />

    <application
        android:allowBackup="false"
        android:label="TV Wi-Fi Switcher"
        android:supportsRtl="true"
        android:theme="@android:style/Theme.Material.NoActionBar">

        <activity
            android:name=".MainActivity"
            android:exported="true"
            android:screenOrientation="landscape">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LEANBACK_LAUNCHER" />
            </intent-filter>
        </activity>

        <receiver
            android:name=".admin.MyDeviceAdminReceiver"
            android:exported="true"
            android:permission="android.permission.BIND_DEVICE_ADMIN">
            <meta-data
                android:name="android.app.device_admin"
                android:resource="@xml/device_admin" />
            <intent-filter>
                <action android:name="android.app.action.DEVICE_ADMIN_ENABLED" />
            </intent-filter>
        </receiver>
    </application>
</manifest>
```

### 4.3 `admin/MyDeviceAdminReceiver.kt`
```kotlin
package com.example.tvwifiswitcher.admin

import android.app.admin.DeviceAdminReceiver

class MyDeviceAdminReceiver : DeviceAdminReceiver()
```

---

## 5. Core Logic Specifications

### 5.1 Data Model (`data/WifiProfile.kt`)
```kotlin
package com.example.tvwifiswitcher.data

data class WifiProfile(
    val id: String,
    val label: String, // e.g., "Home 5GHz" or "Phone Hotspot"
    val ssid: String,
    val password: String
)
```

### 5.2 Persistence (`data/WifiProfileRepository.kt`)
* Store and retrieve `List<WifiProfile>` using `SharedPreferences` serialized as a JSON string.
* Provide `getProfiles()`, `addProfile(profile)`, and `deleteProfile(id)`.

### 5.3 Wi-Fi Switching & Device Owner Manager (`wifi/WifiSwitcherManager.kt`)
Implement the following methods:

1. **`isDeviceOwner(): Boolean`**
   * Uses `DevicePolicyManager.isDeviceOwnerApp(context.packageName)`.
2. **`getCurrentSsid(): String`**
   * Reads `wifiManager.connectionInfo.ssid`, strips surrounding quotes, and returns `"Unknown / Not Connected"` if empty or `<unknown ssid>`.
3. **`switchWifi(ssid: String, password: String): Result<String>`**
   * Uses `@Suppress("DEPRECATION")` for `WifiConfiguration`, `addNetwork`, `disconnect`, `enableNetwork`, and `reconnect` (permitted for Device Owner apps).
   * Ensures Wi-Fi is enabled (`wifiManager.isWifiEnabled = true`).
   * Checks `wifiManager.configuredNetworks` for an existing network matching `"\"$ssid\""`. If found, reuses its `networkId`; otherwise creates a new `WifiConfiguration` with `SSID = "\"$ssid\""` and `preSharedKey = "\"$password\""` (or `KeyMgmt.NONE` if password is blank) and calls `wifiManager.addNetwork(config)`.
   * Calls `wifiManager.disconnect()`, `wifiManager.enableNetwork(netId, true)`, and `wifiManager.reconnect()`.
   * Returns `Result.success("Switching to $ssid...")` or `Result.failure(...)`.
4. **`revokeDeviceOwner(): Boolean`**
   * Calls `dpm.clearDeviceOwnerApp(context.packageName)` so the user can uninstall the app normally.

---

## 6. UI / UX Requirements (Android TV / D-Pad)

Design for a 10-foot TV experience (dark background, high contrast, clear focus rings):

1. **Runtime Permission Check (`MainActivity.kt`):**
   * On launch, request `ACCESS_FINE_LOCATION` if not granted (required by Android to read the current Wi-Fi SSID).
2. **Header Bar:**
   * App title: **TV Wi-Fi Switcher**
   * Status indicators:
     * **Current Network:** Displays live SSID (with a "Refresh" button).
     * **Device Owner Status:** Green badge (`Device Owner Active`) or Red warning badge (`Not Device Owner — Run ADB command`).
3. **Saved Networks Grid / List:**
   * Display each `WifiProfile` as a large, D-pad-focusable TV Card (`androidx.tv.material3.Card` or `Surface`).
   * Show the profile `label` and `ssid`.
   * Clicking a card immediately invokes `switchWifi(profile.ssid, profile.password)` and displays a status banner/toast (e.g., *"Switching to Home 5GHz..."*).
   * Include a secondary "Delete" action (or long-press / separate delete button) for each profile.
4. **Action Bar (Bottom or Top-Right):**
   * **+ Add Wi-Fi Network:** Opens `AddNetworkDialog` with D-pad-navigable text fields for Label, SSID, and Password, plus Save/Cancel buttons.
   * **Open System Wi-Fi Settings:** Fallback button launching `Intent(Settings.ACTION_WIFI_SETTINGS)`.
   * **Revoke Device Owner (Uninstall Prep):** Shows a confirmation dialog before calling `revokeDeviceOwner()`.

---

## 7. Build & ADB Provisioning Guide (For the User)

Once the APK is built (`./gradlew assembleDebug`), follow these steps to install and activate Device Owner mode on your personal Android TV:

### Step 1: Enable Debugging on the TV
1. Go to **Settings > System > About**.
2. Click **Android TV OS build** 7 times to enable Developer Options.
3. Go to **Settings > System > Developer options** and turn on **USB debugging** (or **Network debugging**).
4. Note your TV's IP address under **Settings > Network & Internet**.

### Step 2: Temporarily Remove Accounts
Android requires zero accounts on the device when setting a Device Owner:
1. Go to **Settings > Accounts & Sign-In**.
2. Remove all signed-in Google (or other) accounts.

### Step 3: Sideload & Set Device Owner via ADB
Run these commands from your computer:

```bash
# 1. Connect to your Android TV
adb connect <TV_IP_ADDRESS>:5555

# 2. Install the APK
adb install app/build/outputs/apk/debug/app-debug.apk

# 3. Grant Device Owner privileges
adb shell dpm set-device-owner com.example.tvwifiswitcher/.admin.MyDeviceAdminReceiver
```

Expected output:
`Success: Device owner set to package com.example.tvwifiswitcher`

### Step 4: Sign Back In
Go back to **Settings > Accounts & Sign-In** on your TV and sign back into your Google account. Your app will retain Device Owner privileges permanently until you click **Revoke Device Owner** inside the app.