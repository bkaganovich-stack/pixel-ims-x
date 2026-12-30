<p align="right"><a href="README.md">Русский</a> | <b>English</b></p>

[![Android](https://img.shields.io/badge/Android-14%E2%80%9317-3DDC84?logo=android&logoColor=white)](#) [![Devices](https://img.shields.io/badge/Google%20Pixel-6%E2%80%9311%20Series-4285F4?logo=google&logoColor=white)](#) [![Shizuku](https://img.shields.io/badge/Powered%20by-Shizuku--Next-FF6F00)](#) [![Release](https://img.shields.io/github/v/release/bkaganovich-stack/pixel-ims-x?color=blue)](https://github.com/bkaganovich-stack/pixel-ims-x/releases) [![awesome-shizuku](https://img.shields.io/badge/awesome--shizuku-listed-fc60a8?logo=awesomelists&logoColor=white)](https://github.com/timschneeb/awesome-shizuku#google-pixel)

# Enabling VoLTE and VoWiFi on Google Pixel phones without root or an unlocked bootloader

---

**Pixel IMS X** enables voice calls over LTE (VoLTE) and over Wi-Fi (VoWiFi) on Google Pixel phones on carriers for which Google has restricted these features in software.

> [!IMPORTANT]
> **Moving from Pixel IMS 1.3.x.** Since 2.0.0 the app is called **Pixel IMS X** and installs as a separate app next to the old one. Install Pixel IMS X, allow it Shizuku access and tap **Copy settings and remove Pixel IMS** on the home screen. Your settings are copied and the old app removes itself. This works automatically from 1.3.10 and 1.3.11. With 1.3.9 or older, export the settings to a file in the old app first, then import the file in Pixel IMS X.

The app works through the standard system API `CarrierConfigManager`, using the privileges of **Shizuku-Next** (an adapted fork of Shizuku with full support for Android 16–17):
* **Safe for the system:** the bootloader stays locked and the warranty stays intact.
* **Full compatibility:** Google Wallet, banking apps and government services keep working normally.
* **Automatic recovery:** a background service restores the settings after the phone restarts.

---

## Contents
1. [Step 1. Download and install the apps](#-step-1-download-and-install-the-apps)
2. [Step 2. Enable Developer options](#️-step-2-enable-developer-options)
3. [Step 3. Pair and start Shizuku-Next](#-step-3-pair-and-start-shizuku-next)
4. [Step 4. Turn on VoLTE and VoWiFi](#-step-4-turn-on-volte-and-vowifi)
5. [Step 5. Check that it works](#-step-5-check-that-it-works)
6. [Keeping the settings after a restart](#-keeping-the-settings-after-a-restart)
7. [Troubleshooting (FAQ)](#-troubleshooting-faq)
8. [What this fork adds and building from source](#-what-this-fork-adds-and-building-from-source)
9. [License and credits](#-license-and-credits)

> [!NOTE]
> The screenshots below were taken on a phone with the interface in Russian. The menu names in the text are given as they appear in English.

---

## 📥 Step 1. Download and install the apps

1. Go to the [**Shizuku-Next**](https://github.com/rushiranpise/Shizuku-Next/releases) releases page, expand **Assets** under the latest version, download the `.apk` file and install it.
2. Go to the [**Pixel IMS X**](https://github.com/bkaganovich-stack/pixel-ims-x/releases) releases page, open **Assets** the same way, download the `.apk` and install the app on your phone.

<p align="center">
  <a href="https://github.com/bkaganovich-stack/pixel-ims-x/releases/latest"><img src="https://raw.githubusercontent.com/Kunzisoft/Github-badge/main/get-it-on-github.png" height="80" alt="Get it on GitHub" /></a>
  <a href="https://shizustore.com/apps/io-github-bkaganovich-stack-pixelimsx"><img src="https://raw.githubusercontent.com/timschneeb/ShizuStore/refs/heads/master/artwork/get-it-on-shizustore.png" height="80" alt="Get it on ShizuStore" /></a>
</p>

> [!TIP]
> If you already have [ShizuStore](https://github.com/timschneeb/ShizuStore), you can install Pixel IMS X from there: the store installs apps through Shizuku and keeps them up to date. The app is listed in [awesome-shizuku](https://github.com/timschneeb/awesome-shizuku#google-pixel), the catalog ShizuStore builds its list from.

<p align="center">
  <img src="docs/screenshots/01_github_assets.png" width="260" alt="Downloading the APK from Assets" />
  <img src="docs/screenshots/02_apps_installed.png" width="260" alt="Installed app icons" />
</p>

---

## ⚙️ Step 2. Enable Developer options

To pass configuration values to the modem, you need to turn on Android's built-in debugging interface.

1. Open the phone's **Settings** → scroll to the bottom and select **About phone**.
2. Scroll to the very bottom of the screen, to **Build number**.
3. Tap **Build number** 7 times in quick succession.
4. Confirm with your usual screen lock PIN or pattern — the message *"You are now a developer!"* appears at the bottom.

<p align="center">
  <img src="docs/screenshots/03_about_phone.png" width="260" alt="About phone" />
  <img src="docs/screenshots/04_build_number.png" width="260" alt="Tapping Build number" />
</p>

---

## 🔗 Step 3. Pair and start Shizuku-Next

> [!IMPORTANT]
> During the initial pairing the phone must be connected to a Wi-Fi network (a home router or a hotspot from another phone). Once setup is complete, you can turn Wi-Fi off.

1. Open the **Shizuku** app (Shizuku-Next).
2. In the **Start via Wireless debugging** section, tap **Pairing**. Allow the app to send notifications when the system asks.
3. Tap **Developer options** — the system settings menu opens.
4. Scroll down to the "Debugging" section and turn on three options:
   * Turn on **USB debugging**.
   * Turn on **Wireless debugging** (check *"Always allow on this network"* and tap **Allow**).
   * A little further down, turn on **Disable adb authorization timeout** (keeps the authorization from being revoked while the device is idle).
5. Tap **the text of the "Wireless debugging" row itself** (to the left of the switch) to open the wireless debugging settings.
6. Select **Pair device with pairing code** — a six-digit code appears on the screen.
7. Without closing the code window, pull down the notification shade. In the Shizuku notification *"Pairing service found"*, tap **Enter pairing code**, type the 6 digits from the screen and tap the send button.
8. Go back to the **Shizuku-Next** main screen and tap **Start**. After 3–5 seconds the status changes to **"Shizuku is running"**.

<p align="center">
  <img src="docs/screenshots/05_shizuku_pairing.jpg" width="260" alt="Pairing button in Shizuku-Next" />
  <img src="docs/screenshots/06_wireless_debugging.png" width="260" alt="Turning on Wireless debugging" />
  <img src="docs/screenshots/07_pairing_code_input.jpg" width="260" alt="Entering the 6-digit code in the notification shade" />
  <br><sub>First and third screenshots (classic Shizuku): <a href="https://nekolands.com/games/shizuku-gajd-po-nastrojke-i-polucheniju-dostupa-k-papke-data-obb/">nekolands.com — Shizuku setup guide</a></sub>
</p>

---

## 🚀 Step 4. Turn on VoLTE and VoWiFi

1. Open **Pixel IMS X**.
2. In the Shizuku dialog that appears, select **Allow all the time**.
3. Select the SIM card you need (if you use a physical SIM together with an eSIM, apply the patch to each card in turn).
4. Turn on the **VoLTE** and **VoWiFi** switches, then tap the button that applies the patch.
5. The phone's modem restarts its network registration (the signal indicator in the status bar disappears and comes back after 2–3 seconds).

> [!TIP]
> After applying the patch, go to the system **Settings → Network & internet → SIMs → [your carrier]** and make sure the standard **4G calling (VoLTE)** and **Wi-Fi calling** switches that now appear are turned on.

<p align="center">
  <img src="docs/screenshots/08_shizuku_permission.png" width="260" alt="Granting the Shizuku permission" />
  <img src="docs/screenshots/09_patch_applied.png" width="260" alt="Pixel IMS X interface" />
  <br><sub>First screenshot: <a href="https://github.com/kyujin-cho/pixel-volte-patch">kyujin-cho/pixel-volte-patch</a> (README, GPL-3.0)</sub>
</p>

---

## ✅ Step 5. Check that it works

### Method 1. A test call
1. Turn off Wi-Fi so that the **LTE** or **4G** mobile data icon is shown in the top right corner of the screen.
2. Make an outgoing call to any number.
3. If the **LTE / 4G** indicator stays in the status bar while the call rings and during the conversation (without switching to `H+`, `3G` or `E`), and the call connects within 1–2 seconds, voice over LTE is working.

### Method 2. Checking the IMS status in the Pixel service menu
1. Open the standard **Phone** app and enter this code on the keypad:
   ```text
   *#*#4636#*#*
   ```
2. In the menu that opens, select **Phone information** (`Phone 0` is the first SIM card, `Phone 1` is the second).
3. Tap the **three-dot icon (⋮)** in the top right corner and open **IMS Service Status**.
4. Check the current values:
   * **IMS Registration:** `Registered`
   * **Voice over LTE:** `Available`
   * **Voice over WiFi:** `Available` (when Wi-Fi is connected and the carrier supports it)

<p align="center">
  <img src="docs/screenshots/10_testing_menu.png" width="260" alt="Service menu *#*#4636#*#*" />
  <img src="docs/screenshots/11_ims_status.png" width="260" alt="IMS Service Status window" />
</p>

---

## 🔄 Keeping the settings after a restart

Android's security architecture resets `CarrierConfig` overrides when the phone is fully restarted or a monthly OTA update is installed. To have VoLTE restored automatically in the background, do two things:

1. **Turn off battery optimization for both apps:**
   * Open **Settings → Apps → See all apps**.
   * Select **Shizuku**, go to **App battery usage**, tap the text of the *"Allow background usage"* row itself and select **Unrestricted**.
   * Repeat the same steps for **Pixel IMS X**.
1. **Turn on autostart in Shizuku-Next:**
   * In the Shizuku-Next settings, turn on **Start on boot** and background monitoring (**Watchdog**). After the phone restarts and connects to a network, the service starts by itself, and **Pixel IMS X** applies the modem configuration automatically.

> **Pixel 11.** Until Shizuku has started and auto-apply has put the settings back, VoLTE does not work and calls go over 2G/3G, even if the VoLTE switch in the SIM settings is on. "Keep VoLTE on after reboot" does not help on this phone, so it cannot be turned on. Start on boot in Shizuku is a must here.

---

## 🛠 Troubleshooting (FAQ)

Below are solutions to the typical problems that come up during the initial setup on Android 16–17. Click a problem to expand the instructions.

<details>
<summary><b>1. The field for entering the Shizuku pairing code does not appear in the notification shade</b></summary>
<br>

On phones with Android 16–17 the system may block the input pop-up if Shizuku notifications have low priority or Do Not Disturb is on.
* Go to **Settings → Apps → Shizuku → Notifications** and make sure all notification categories are turned on.
* In the system **Wireless debugging** menu, remove old entries from the "Paired devices" list, turn the **Wireless debugging** switch off and on again, then tap **Pairing** in Shizuku-Next again.
* If the notification is collapsed, drag it down with two fingers or tap the small arrow in the right corner of the notification.
</details>

<details>
<summary><b>2. Entering the pairing code hangs at "Searching for pairing service..."</b></summary>
<br>

This happens when the local network blocks network discovery (mDNS) or the phone is connected to a guest Wi-Fi network with client isolation.
* Restart Wi-Fi on the phone, or temporarily share a hotspot from another phone and connect to it.
* If a VPN client or a personal DNS filter is running on the phone (for example, AdGuard in local VPN mode), turn it off for 2 minutes while you enter the 6-digit code.
* Make sure that in **Developer options** not only "Wireless debugging" but also the basic **USB debugging** switch is turned on.
</details>

<details>
<summary><b>3. The patch was applied, but the IMS status in *#*#4636#*#* is "Not registered"</b></summary>
<br>

The phone has unlocked the feature in software, but the carrier's network has not yet authorized your SIM card.
* Turn on **Airplane mode** for 10–15 seconds and then turn it off to make the modem register again.
* Check in your carrier's official app whether the free **"VoLTE"** / **"4G calling"** service is enabled for your number. Some carriers disable this option in billing by default if the SIM card has never been used in a phone they certified.
* If the SIM card is more than 5–7 years old, visit a carrier store to replace it with a new USIM for free, or reissue your eSIM profile.
</details>

<details>
<summary><b>4. The "Wireless debugging" switch in Developer options is grayed out</b></summary>
<br>

Wireless debugging in Android only works while the phone is connected to a Wi-Fi network.
* Connect to any Wi-Fi access point — the switch becomes available as soon as the phone gets an IP address.
* Check **Settings → Security & privacy → Advanced Protection** — if **Advanced Protection** is turned on there, turn it off temporarily, because it blocks the ADB interface.
</details>

<details>
<summary><b>5. VoLTE settings are lost after the phone restarts</b></summary>
<br>

This is normal Android behavior after a cold start. To have the settings restored without manual steps:
* Check that **Shizuku-Next** and **Pixel IMS X** both have battery usage set to **Unrestricted** (see [Keeping the settings after a restart](#-keeping-the-settings-after-a-restart)).
* Make sure **Disable adb authorization timeout** is turned on in **Developer options** — without it, the system revokes the debugging keys every 7 days.
</details>

<details>
<summary><b>6. Notification "New SIM in slot N is not configured"</b></summary>
<br>

A different SIM card is in the slot, and the settings saved for that slot were made for the previous card. Pixel IMS X leaves such a card alone, so it does not turn on, say, 5G SA or VoNR meant for another carrier.
* Tap the notification (or open that SIM's tab) and choose **Apply them to this SIM** if it is your new card from the same carrier and the old settings suit it.
* Choose **Start fresh** if it is a card from another carrier: the old settings are deleted and you can set the card up from scratch.
* If you only swapped the cards between slots, there is no notification: each card gets its own settings.
</details>

<details>
<summary><b>7. "key(s) did not take" in the log, or "settings were not accepted by the system"</b></summary>
<br>

The app wrote the settings, but when it checked, some keys read back with another value: the system or a carrier app rewrote them. The write is not retried in a loop, and the other settings work.
* The log on the **Home** tab shows which key, what was written and what was read.
* Tap **Reset all settings** on the SIM tab, restart the phone and turn the features you need on again.
* If a key is never accepted, check the conflicting apps section on the **Home** tab and send the log line together with your phone model and carrier.
</details>

<details>
<summary><b>8. VoLTE is on, but it never starts working with my carrier: advanced VoLTE settings</b></summary>
<br>

Some carriers require VoLTE to be provisioned separately, and the phone keeps it off until the carrier confirms it. For these cases Pixel IMS X has hidden **Advanced VoLTE settings**. Most phones don't need them, so they are not shown by default.
* On the **Home** tab, tap the version number 7 times, the way you turn on Developer options in Android. The section then appears at the bottom of each SIM screen, under **Miscellaneous**.
* **Mark VoLTE as provisioned** and **Skip the VoLTE provisioning check**: only if VoLTE stays unavailable after it is enabled. Also there: **VoLTE while roaming** (Android 13+) and **Wi-Fi calling on by default** (Android 11+, with VoWiFi on).
* Until you tap a switch, the carrier's value applies (labelled "Carrier's value"). **Reset all settings** returns all of them to the carrier's values. **Hide advanced settings** hides the section again, as long as none of them is set by you.
</details>

<details>
<summary><b>9. Backup calling turns itself off</b></summary>
<br>

Since Android 15 the Pixel settings tie Backup calling to automatic switching of mobile data. With two active SIMs and the switching off, Android turns Backup calling off on both cards as soon as you open the list of SIMs or a SIM page in the phone's settings.
* To keep Backup calling on, turn on **Settings → Network & internet → SIMs → Automatic data switching**. The button under the Backup calling switch in Pixel IMS X opens that screen.
* Note that with this setting the phone may use mobile data on the other SIM, charged under that SIM's plan.
* If you don't want automatic switching, auto-apply turns Backup calling back on the next time it runs, until the SIM settings are opened again. The log then says "backup calling flag was reset by system settings". Pixel IMS X never turns automatic switching on by itself.
</details>

---

## 🧩 What this fork adds and building from source

This fork is based on the Android 16 QPR2 Beta 3 fix branch by [tdrkDev](https://github.com/tdrkDev/pixel-volte-patch) and adds the following to the original Pixel IMS:

* **Settings persistence** — every switch change is saved automatically.
* **Automatic re-apply** — the saved configuration is applied again whenever the carrier settings may have been reset: after a restart, after an app update, and when the system reloads the carrier configuration. The job is placed in a persistent background queue (WorkManager) and runs as soon as Shizuku becomes reachable. If the live configuration already matches the saved one, IMS is left alone. Turn it on with the **Auto-apply settings on reboot** switch on the **Home** tab.
* **Export and import** — on the **Home** tab you can save the settings of all SIM cards to a JSON file (**Export settings to file**) and restore them on another device (**Import settings from file**).
* **IMS stack in diagnostics** — the diagnostics screen shows which IMS stack the phone runs: Shannon (Pixel 6–10) or AOSP ImsStack on MediaTek (Pixel 11).
* **Satellite SIM filter** — the satellite eSIM profile (Skylo, Pixel 9 and newer, Android 15+) is never shown or configured: not by hand, not by auto-apply, not by the QS tiles.
* **Wi-Fi calling by default** — with VoWiFi on, the default Wi-Fi calling mode becomes "Wi-Fi preferred" (the **Prefer Wi-Fi calling by default** switch). A mode you picked in the SIM settings is kept.
* **USSD over IMS** — requests such as `*100#` go over IMS on 4G/5G and Wi-Fi, falling back to 3G/2G (Android 12+). Until you touch the switch, the carrier's setting is left alone.
* **SMS over IMS** — SMS are sent over IMS on LTE/NR (and Wi-Fi with VoWiFi on) and retried over CS on failure (Android 12+). On Pixel 6–10 (Shannon) it may have no effect: not verified yet.
* **Settings follow the SIM card** (2.2.0) — saved settings are applied only to the card they were made for, whichever slot it is in: cards can be swapped. Auto-apply leaves a different card (a travel SIM, say) alone, and its SIM screen asks whether to apply the saved settings to it or start fresh. Settings from 2.1.x and earlier are tied to the card found in their slot on the first run. If the card number (ICCID) cannot be read, everything works as in 2.1.x.
* **Write verification** (2.2.0) — after applying, the app reads the configuration back and writes to the log on the **Home** tab which values changed and whether the system accepted all of them ("applied and verified"). Keys the system did not accept show up in the log and in a toast.
* **Auto-apply notifications** (2.2.0) — a silent notification when auto-apply skipped a new SIM, when the system did not accept some settings, or when applying keeps failing (not before the third attempt, and at most once per boot). The notification permission is asked for when you turn auto-apply on; without it everything works, just without notifications.
* **IMS reset at most once per 2.2 s** (2.2.1) — two IMS resets less than a second apart left a Pixel 11 unable to send SMS until reboot. Now every reset (switches, button, tiles, auto-apply) waits until 2.2 s have passed since the last reset of that slot, and a request made while a reset is still queued joins it. The switches on the SIM screen restart IMS once, 2 s after the last tap.
* **System colors or the app's own palette** (2.3.0) — under **Appearance** on the **Home** tab (Android 12+), turning off **Use system colors** replaces the wallpaper colors (Material You) with the app's neutral grey palette. System colors stay the default, as before. Below Android 12 the grey palette is always used.
* **Faster and smaller** (2.3.0) — the carrier config is read once per screen instead of once per key: on a Pixel 11 Pro XL the SIM screen opens in 7 ms instead of ~100, the config dump in 21 ms instead of 3.4 s, Expert mode in 15 ms instead of 2.5 s. System calls on the **Home** tab no longer hold up the interface. The APK shrank from 34 to 5.4 MB.
* **New build tools and a release check** (2.3.2) — the app is built with Gradle 9.9 and Android Gradle Plugin 9.5, and the APK is down to 4.4 MB. Behaviour is unchanged. Before publishing, every release is checked on an Android 16 emulator: its signature, bytecode verification and launch. That way a crash like the one in 2.3.0 does not reach users.
* **Russian interface** (2.3.3) — the app is translated into Russian. Android uses the system language; to set it for this app only, go to *Settings → Apps → Pixel IMS X → Language*, where Japanese is now offered too. From 2.3.3 the release tag and file name carry only the version: `2.3.3`, `PixelIMSX-2.3.3.apk`.
* **Complete Japanese and Chinese** (2.3.4) — the strings that were still in English are translated: auto-apply, the settings file, the boot log and the auto-apply notification.
* **Advanced VoLTE settings, crash reports and leftover overrides after a SIM swap** (2.4.0) — for carriers that require VoLTE to be provisioned separately there are hidden **Advanced VoLTE settings**: tap the version number on the **Home** tab 7 times to show them, see [FAQ, question 8](#-troubleshooting-faq). If the app crashed or stopped responding, the **Home** tab shows a card with **Share report**: you send the report yourself, and phone numbers, ICCID, IMSI and e-mail addresses in it are masked (Android 11+). If you insert another SIM card or switch the eSIM profile without a reboot and the new card has no settings, auto-apply clears the overrides written for the previous card from its slot: the system keeps them per slot, not per card.
* **Clearer Quick Settings tiles** (2.4.1) — the **VoLTE · SIM N** and **IMS · SIM N** tiles have their own icon for on, off and unknown (a slashed handset, an antenna with a cross, a question mark), so the state is visible even on a compact tile. A tap on the VoLTE tile shows the new value with *Applying…* at once, then what the system accepted, and saves it to the card's settings, so auto-apply keeps it after a reboot. A tap on the IMS tile restarts IMS and shows *Restarting…* until registration is back, at most 30 seconds. On Android 17 the tiles used to keep a state drawn long ago; now the app refreshes them whenever the settings change, see [Troubleshooting](docs/troubleshooting.en.md#quick-settings-tiles-241).
* **Auto-apply keeps off a call, a hint about Backup calling** (2.4.2) — if the phone is in a call (VoLTE, Wi-Fi calling or a regular one), auto-apply waits for it to end and only then writes the settings and restarts IMS. The SIM screen writes the settings at once and puts the IMS restart off until the call ends. Emergency callback mode counts as a call. If Android is going to turn **Backup calling** off by itself, a hint with a button to the SIM settings appears under the switch, see [FAQ, question 9](#-troubleshooting-faq).
* **Only stable releases are offered** (2.4.3) — the update check on the **Home** tab no longer offers pre-releases. Versions up to 2.4.2 still do.
* **VoLTE after a reboot: faster and without a false promise** (2.4.4) — auto-apply starts as soon as Shizuku is running and allowed instead of waiting out the pause between retries, and the second SIM no longer waits for the first one to register with IMS (up to 40 seconds). The **Home** tab shows separately whether the carrier config allows VoLTE, what IMS is registered over, and whether calls over LTE are available. On the Pixel 11, **Keep VoLTE on after reboot** can no longer be turned on: it gives no VoLTE calls there.

### Building from source

Building requires a **patched `android.jar`** that exposes the hidden telephony APIs:

```bash
# Replace the standard SDK stub with the patched version
curl -L https://github.com/Reginer/aosp-android-jar/raw/main/android-36/android.jar \
     -o "$ANDROID_HOME/platforms/android-36/android.jar"

# Build (JDK 17+ required; the Java 25 bundled with Android Studio works)
./gradlew assembleRelease
```

---

## 📄 License and credits

* Fork development and maintenance: [@bkaganovich-stack](https://github.com/bkaganovich-stack)
* Original Pixel IMS: [kyujin-cho/pixel-volte-patch](https://github.com/kyujin-cho/pixel-volte-patch/tree/main)
* Android 16 QPR2 Beta 3 fix: [tdrkDev/pixel-volte-patch](https://github.com/tdrkDev/pixel-volte-patch)
* Ideas behind the 2.1.0 features (IMS stack detection, satellite SIMs, Wi-Fi calling by default, USSD and SMS over IMS): [pixel-ims-apn-tuner (@4plashy-disprized)](https://github.com/4plashy-disprized/pixel-ims-apn-tuner)
* Original Shizuku: [RikkaApps/Shizuku](https://github.com/RikkaApps/Shizuku)
* System backend: [Shizuku-Next (@rushiranpise)](https://github.com/rushiranpise/Shizuku-Next)
* Catalogs: [awesome-shizuku](https://github.com/timschneeb/awesome-shizuku) and [ShizuStore](https://github.com/timschneeb/ShizuStore) ([@timschneeb](https://github.com/timschneeb))
* License: [GPL-3.0](LICENSE), the same as the original project.
