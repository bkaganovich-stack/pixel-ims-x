# Compatibility matrix for known carriers

This documents describes compatibility status of supported devices per local carriers.

## Disclaimer

This chart DOES NOT GUARANTEE actual operation. Ability to make things work can change anytime by updates from Google or your carrier.
Carrier not being listed on the table does not mean that this patch won't work for your carrier. If you made it work from unlisted carriers, please create a new discussion at Discussions -> Carrier-specific Experiences section or request an update to this table by creating new Pull Request.

| Continent     | Country (MCC)           | Carrier (MNC)       | VoLTE Compatibility | Wi-Fi Calling (or VoWiFi) Compatibility | Notes                                                                                                                                                                                            |
| ------------- | ----------------------- | ------------------- | ------------------- | --------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Asia          | Bangladeshi (470)       | Grameenphone (01)   | O                   | ?                                       | [Reference](https://github.com/kyujin-cho/pixel-volte-patch/discussions/1#discussioncomment-4940003)                                                                                             |
| Asia          | Hong Kong (454)       | China Mobile (13/12/30)   | O                   | o                                       | [Reference](https://lihkg.com/thread/3420520/page/1?ref=sharer&post=2)                                                                                             |
| Asia          | Hong Kong (454)       | SmarTone (06/15/17)   | O                   | o                                       | [Reference](https://lihkg.com/thread/3420520/page/1?ref=sharer&post=2)                                                                                             |
| Asia          | Bangladeshi (470)       | Grameenphone (01)   | O                   | ?                                       | [Reference](https://github.com/kyujin-cho/pixel-volte-patch/discussions/1#discussioncomment-4940003)                                                                                             |
| Asia          | Pakistan (410)       | Jazz (01)   | O                   | 0                                       | [Reference](https://github.com/kyujin-cho/pixel-volte-patch/issues/171#issuecomment-1668451206)                                                                                             |
| Asia          | Republic of Korea (450) | SKT (05)            | △                   | Not operational                         | OMD Registration with `OMD 기타LTE핸드셋_VOLTE` or `OMD Default5G` Code, IMS might be Enabled, but could be Unstable                                                                             |
| Asia          | Republic of Korea (450) | LG U+ (06)          | O                   | Not operational                         | OMD Registration must be Disabled                                                                                                                                                                |
| Asia          | Republic of Korea (450) | KT (08)             | △                   | Not operational                         | For only Pixel 6 / 6 Pro / 6A, OMD Registration with `PTA_VOLTE` Code, Incoming Call is Fullt Working. For Outgoing Call, to KT or Landline is Available, but to SKT or LG U+ has Noise Problem. |
| Asia          | Israel                  | Hot Mobile (03)     | ?                   | O                                       | Tested on Pixel 7, [Reference](https://github.com/kyujin-cho/pixel-volte-patch/pull/76/)                                                                                                         |
| Asia          | Israel (972)            | 012                 | O                   | O                                       | Tested on Pixel 6, [Reference](https://github.com/kyujin-cho/pixel-volte-patch/pull/89/)                                                                                                         |
| Asia          | Nepal (429)             | NTC (01)            | O                   | Not operational                         | [Reference](https://github.com/kyujin-cho/pixel-volte-patch/discussions/99)                                                                                                                      |
| Asia          | Nepal (429)             | Ncell (02)          | O                   | Not operational                         | [Reference](https://github.com/kyujin-cho/pixel-volte-patch/discussions/99)                                                                                                                      |
| Asia          | Malaysia (502)             | unifi mobile (153)          | O                   | O                    | Might need to add `ims` APN[Reference](https://github.com/kyujin-cho/pixel-volte-patch/discussions/1#discussioncomment-7738009)
| Asia          | Sri Lanka (413)         | Dialog Axiata (02)  | O                   | ?                                       | Testet on Pixel 6 Pro , 7 Phisiacl sim & E sim |
| North America | Mexico (334)            | Movistar (03)       | O                   | ?                                       | [Reference](https://github.com/kyujin-cho/pixel-volte-patch/discussions/1#discussioncomment-5014817)                                                                                             |
| North America | Mexico (334)            | Newww (140)         | O                   | ?                                       | Need to register device to the carrier. [Reference](https://github.com/kyujin-cho/pixel-volte-patch/discussions/1#discussioncomment-4988569)                                                     |
| South America | Chile (730)             | Entel (05)          | O                   | ?                                       | Tested on my own Pixel 8 Pro, VoLTE but VoWiFi is not tested [Reference](https://github.com/kyujin-cho/pixel-volte-patch/pull/240)                                                               |
| South America | Chile (730)             | Movistar (01)       | O                   | ?                                       | Tested on my own Pixel 8 Pro, VoLTE but VoWiFi is not tested [Reference](https://github.com/kyujin-cho/pixel-volte-patch/pull/240)                                                               |
| South America | Peru (716)              | Claro (10)          | O                   | X                                       | [Reference](https://github.com/kyujin-cho/pixel-volte-patch/discussions/93)                                                                                                                      |
| Europe        | Austria (232)          | XOXO (1)         | ✓                   | O                         | Tested on my own Pixel 8 (non-pro), VoLTE works, VoWiFi appears to not work (no notification about WiFi calling active)      

| Europe        | Bulgaria (284)          | Yettel (05)         | O                   | Not operational                         | [Reference](https://github.com/kyujin-cho/pixel-volte-patch/discussions/1#discussioncomment-5012767)                                                                                             |
| Europe        | Czech Republic (230)    | O2 (02)             | O                   | O                                       | Tested on my own Pixel 6a, both VoLTE & VoWiFi work [Reference](https://github.com/kyujin-cho/pixel-volte-patch/pull/130) |
| Europe        | France (208)   | Bouygues (20, 21)             | O                   | O                                       | [Reference](https://github.com/kyujin-cho/pixel-volte-patch/issues/175) |
| Europe        | Various countries       | Elisa               | O                   | O                                       | [Reference](https://github.com/kyujin-cho/pixel-volte-patch/issues/125#issue-1698533656)                                                                                                         |
| Europe        | Various countries       | Saunalahti          | O                   | O                                       | [Reference](https://github.com/kyujin-cho/pixel-volte-patch/issues/125#issue-1698533656)                                                                                                         |
| Europe        | Switzerland (228)       | Salt (03)           | O                   | O                                       | [Reference](https://github.com/kyujin-cho/pixel-volte-patch/issues/125#issuecomment-1546696568)                                                                                                  |
| Europe        | Poland (260)            | Orange PL (03)      | O                   | O                                       | [Reference](https://github.com/kyujin-cho/pixel-volte-patch/issues/17). If Vo-Wifi isn't working, you may need to add the `ims` APN [Reference](https://github.com/kyujin-cho/pixel-volte-patch/issues/136#issuecomment-1565598716)                                                                                                                          |
| Europe        | Poland (260)            | Plus (01)           | O                   | O                                       | [Reference](https://github.com/kyujin-cho/pixel-volte-patch/issues/17)                                                                                                                           |
| Europe        | Poland (260)            | Play (06)           | O                   | O                                       | Need to set APN as `ims`. [Reference](https://github.com/kyujin-cho/pixel-volte-patch/issues/17)                                                                                                 |
| Europe        | Romania (226)           | Vodafone (01)       | O                   | O                                       | [Reference](https://github.com/kyujin-cho/pixel-volte-patch/discussions/6)                                                                                                                       |
| Europe        | Romania (226)           | Digi Romania (05)   | O                   | O                                       | [Reference](https://github.com/kyujin-cho/pixel-volte-patch/discussions/71)                                                                                                                      |
| Europe        | Romania (226)           | Orange RO (10)      | O                   | O                                       | [Reference](https://github.com/kyujin-cho/pixel-volte-patch/discussions/6)                                                                                                                       |
| Europe        | Russia (250)            | Beeline Russia (28) | O                   | X                                       | [Reference](https://github.com/kyujin-cho/pixel-volte-patch/discussions/97)                                                                                                                      |
| Europe        | Spain (214)             | Orange (03)         | O                   | O                                       | MVNO: spn: JAZZTEL. [Reference](https://github.com/kyujin-cho/pixel-volte-patch/discussions/1#discussioncomment-6869373)                                                                                                                      |
| Europe        | Turkey (286)            | Turkcell (01)       | O                   | O                                       | May need to register to carrier from other device and `ims` APN. [Reference](https://github.com/kyujin-cho/pixel-volte-patch/discussions/1#discussioncomment-6261820)                                                                                                                      |
| South America | Paraguay (744) | Claro (05) | O | X | [Reference](https://github.com/kyujin-cho/pixel-volte-patch/discussions/1#discussioncomment-5081642)
| Oceania       | New Zealand (530)       | Spark NZ (05)       | O                   | O                                       | [Reference](https://github.com/kyujin-cho/pixel-volte-patch/discussions/1#discussioncomment-4940003)                                                                                             |
| Oceania      | Australia (505)          | Telstra (01)        | O                   | O                                       | Backup Calling doesn't seem to work (could be a handset issue) [Reference](https://github.com/kyujin-cho/pixel-volte-patch/pull/238)
| Oceania       | New Zealand (530)       | 2degrees NZ (24)    | O                   | X                                       | VoWiFi doesn't seem to work regardless of whether 'ims' APN is present or not. Post June 2023 Security Patch, VoLTE and 5G (NR) seem to be natively enabled now. [Reference](https://github.com/kyujin-cho/pixel-volte-patch/discussions/1#discussioncomment-5644517)              |
| Europe       | Hungary (216)       | Vodafone (70)    | Yes                   | ?                                       | VoLTE works              |
| Europe       | Italy (222)       | Ho. Mobile (10)    | Yes                   | X                                       | VoLTE works, VoWiFi Not              |
| Europe       | Italy (222)       | Spusu (88)    | X                   | X                                       | No VoLTE, No VoWiFi              |

## Pixel IMS X 2.1.x features by model

Results of the on-device checks for USSD over IMS, SMS over IMS and the default Wi-Fi calling mode. `?` means not checked yet. Please report results with the model, carrier and Android build.

| Model                         | IMS stack       | USSD over IMS | SMS over IMS | Wi-Fi calling preferred by default | Notes |
| ----------------------------- | --------------- | ------------- | ------------ | ---------------------------------- | ----- |
| Pixel 6 / 6 Pro / 6a          | Shannon         | ?             | ?            | ?                                  |       |
| Pixel 7 / 7 Pro / 7a          | Shannon         | ?             | ?            | ?                                  |       |
| Pixel 8 / 8 Pro / 8a          | Shannon         | ?             | ?            | ?                                  |       |
| Pixel Fold                    | Shannon         | ?             | ?            | ?                                  |       |
| Pixel 9 / 9 Pro / 9 Pro XL / 9 Pro Fold / 9a | Shannon | ?   | ?            | ?                                  |       |
| Pixel 10 / 10 Pro / 10 Pro XL / 10 Pro Fold  | Shannon | ?   | ?            | ?                                  |       |
| Pixel 11 / 11 Pro / 11 Pro XL | AOSP ImsStack   | O             | O            | O                                  | Pixel 11 Pro XL, `CP4A.261105.040.D1`. USSD: the answer arrives. SMS: sent over IMS, and the CS retry fires (on the test SIM the network rejected the SMS with RP cause 21 on both IMS and CS). Wi-Fi calling: "Wi-Fi preferred" is written, and a mode picked by hand in the SIM settings is kept. |

## Pixel IMS X 2.2.0 features by model

SIM binding, write verification and auto-apply notifications do not depend on the IMS stack, but SIM binding needs the ICCID to be readable through Shizuku; if it is not, the log says `NoIdentity` and the app falls back to the 2.1.x behaviour. `?` means not checked yet.

| Model                         | IMS stack       | ICCID readable (SIM binding) | eSIM ICCID readable | Notes |
| ----------------------------- | --------------- | ---------------------------- | ------------------- | ----- |
| Pixel 6 – 10 (all variants)   | Shannon         | ?                            | ?                   |       |
| Pixel 11 / 11 Pro / 11 Pro XL | AOSP ImsStack   | Yes                          | Yes                 | Pixel 11 Pro XL, `CP4A.261105.040.D1`, 2026-12-04: physical SIM (Partner IL) and eSIM (MTS RU), recognised across reboots. |

### Video calling (ViLTE) codec table

Checked on 2026-12-04 with `adb shell dumpsys carrier_config` on a Pixel 11 Pro XL (`CP4A.261105.040.D1`, AOSP ImsStack) with two SIMs (Partner IL and MTS), video calling on for both: the platform defaults already contain a video payload table (`imsvt.video_codec_capability_payload_types_bundle` = `{imsvt.h264_payload_type_int_array=[99, 100]}`), and neither carrier profile overrides it. A check for a missing table would therefore never fire on these carriers, so 2.2.0 ships none. Whether the IMS stack reads these keys at all was not checked (that needs a video call with a log).

## Pixel IMS X 2.2.1: IMS reset rate limit by model

On AOSP ImsStack, two IMS resets of one slot less than about a second apart break SMS over IMS until a reboot (`ImsSmsImpl.sendSms failed: mSmsTL is null`). Since 2.2.1 every reset waits until 2.2 s have passed since the previous one. A request made while a reset is waiting joins it. Columns: whether resets stayed at least 2.2 s apart (the `CarrierModer` log shows `waited` and `joined pending`), whether IMS re-registered afterwards, and whether `mSmsTL` stayed out of logcat. `?` means not checked yet. Please report results, ideally after sending an SMS.

| Model                         | IMS stack       | Resets ≥ 2.2 s apart | IMS re-registers | No `mSmsTL` | Notes |
| ----------------------------- | --------------- | -------------------- | ---------------- | ----------- | ----- |
| Pixel 6 – 10 (all variants)   | Shannon         | ?                    | ?                | ?           | The SMS fault was only seen on ImsStack; here, check that switches still apply and that the reset after a tap comes within about 2.5 s. |
| Pixel 11 / 11 Pro / 11 Pro XL | AOSP ImsStack   | Yes                  | Yes              | Yes         | Pixel 11 Pro XL, `CP4A.261205.008.B2`, 2026-12-04, eSIM (MTS RU) registered over Wi-Fi. VoLTE then VoNR 0.5 s later gave one reset. A switch followed by Restart IMS was spaced to 2.2 s (`waited 1173 ms`). Three quick Restart IMS taps gave two resets (`waited 2067 ms`, `joined pending`). Auto-apply after a reboot applied both SIMs, and MTS re-registered after 8 s. Not checked: sending SMS, the QS tiles, *Reset all settings*. |

## Pixel IMS X 2.3.0: R8 build and system colors by model

2.3.0 changes no telephony behaviour, but its release build is the first one shrunk with R8. Problems from that show up only at run time, on the paths that call the system by name: Shizuku, applying with write verification, the QS tiles and auto-apply after a reboot. **Use system colors** (Home → Appearance) needs Android 12+, so every supported Pixel has it. `?` means not checked yet. Please report results with the model and Android build.

| Model                         | IMS stack       | Apply and verify | QS tiles | Auto-apply after reboot | System colors switch | Notes |
| ----------------------------- | --------------- | ---------------- | -------- | ----------------------- | -------------------- | ----- |
| Pixel 6 – 10 (all variants)   | Shannon         | ?                | ?        | ?                       | ?                    |       |
| Pixel 11 / 11 Pro / 11 Pro XL | AOSP ImsStack   | Yes              | Yes      | Yes                     | Yes                  | Pixel 11 Pro XL, `CP4A.261205.008.B2`, 2026-12-05, R8 build installed over 2.2.1: Shizuku, the SIM, config dump and Expert mode screens, export and import, the update check and the boot log also work. The color switch was checked on a pre-release build with the same theme code. |

## Pixel IMS X 2.3.2: AGP 9 build by model

2.3.2 changes no app code. It is built with Gradle 9.9 and Android Gradle Plugin 9.5, whose R8 shrinks code and resources differently from 2.3.x before it, so the run-time paths of the 2.3.0 table are checked again. The release also passed the automated release check on an Android 16 emulator: signature, forced bytecode verification and launch. `?` means not checked yet. Please report results with the model and Android build.

| Model                         | IMS stack       | Apply and verify | QS tiles | Auto-apply after reboot | Notes |
| ----------------------------- | --------------- | ---------------- | -------- | ----------------------- | ----- |
| Pixel 6 – 10 (all variants)   | Shannon         | ?                | ?        | ?                       |       |
| Pixel 11 / 11 Pro / 11 Pro XL | AOSP ImsStack   | Yes              | Yes      | Yes                     | Pixel 11 Pro XL, `CP4A.261205.008.B2`, 2026-12-07. Installed over 2.3.1. Forced bytecode verification reports no errors, and launch takes 123 ms. Shizuku, the SIM, config dump and Expert mode screens also work. |

## Pixel IMS X 2.3.3: Russian interface by model

2.3.3 adds a Russian translation and changes no other app code. The release passed the automated release check on an Android 16 emulator: signature, forced bytecode verification and launch. `?` means not checked yet. Please report results with the model and Android build.

| Model                         | IMS stack       | Apply and verify | QS tiles | Auto-apply after reboot | Notes |
| ----------------------------- | --------------- | ---------------- | -------- | ----------------------- | ----- |
| Pixel 6 – 10 (all variants)   | Shannon         | ?                | ?        | ?                       |       |
| Pixel 11 / 11 Pro / 11 Pro XL | AOSP ImsStack   | Yes              | Yes      | Yes                     | Pixel 11 Pro XL, `CP4A.261205.008.B2`, 2026-12-09. Installed over 2.3.2. Forced bytecode verification reports no errors. The interface in Russian, Shizuku and the SIM screens also work. |

### 2.3.4

2.3.4 only completes the Japanese and Chinese translations, so the 2.3.3 table above still applies. Pixel 11 Pro XL, `CP4A.261205.008.B2`, 2026-12-09: installed over 2.3.3, forced bytecode verification reports no errors, and Shizuku, the SIM screens, applying settings and the QS tiles work. The release passed the automated release check on an Android 16 emulator.

## Pixel IMS X 2.4.0: advanced VoLTE, crash reports, SIM swap by model

| Model                         | IMS stack       | Installs over 2.3.4 | Carrier config unchanged | Notes |
| ----------------------------- | --------------- | ------------------- | ------------------------ | ----- |
| Pixel 6 – 10 (all variants)   | Shannon         | ?                   | ?                        |       |
| Pixel 11 / 11 Pro / 11 Pro XL | AOSP ImsStack   | Yes                 | Yes                      | Pixel 11 Pro XL, `CP4A.261205.008.B2`, 2026-12-10, two SIMs (physical and eSIM). Forced bytecode verification reports no errors. `dumpsys carrier_config` overrides of both slots are identical before and after the update. The advanced VoLTE settings (7 taps on the version), the crash report card and the QS tiles work. Clearing another card's overrides after a SIM swap is not checked on a device yet. |

## Pixel IMS X 2.4.1: Quick Settings tiles by model

| Model                         | IMS stack       | Installs over 2.4.0 | Carrier config unchanged | Notes |
| ----------------------------- | --------------- | ------------------- | ------------------------ | ----- |
| Pixel 6 – 10 (all variants)   | Shannon         | ?                   | ?                        |       |
| Pixel 11 / 11 Pro / 11 Pro XL | AOSP ImsStack   | Yes                 | Yes                      | Pixel 11 Pro XL, `CP4A.261205.008.B2`, 2026-12-10, two SIMs (physical and eSIM). Forced bytecode verification reports no errors. `dumpsys carrier_config` overrides of both slots are identical before and after the update. All four tiles show the live state, also with the phone locked. VoLTE tile: off and on, the value is saved to the card's settings. IMS tile: a restart with the shade closed ends on the live state. Not checked: a reboot after a switch from the tile, the "Open the app" case. |

## Pixel IMS X 2.4.2: no changes during a call, Backup calling by model

| Model                         | IMS stack     | VoLTE call with auto-apply due | Wi-Fi call with auto-apply due | Backup calling flag after opening the SIM settings | Notes |
| ----------------------------- | ------------- | ------------------------------ | ------------------------------ | -------------------------------------------------- | ----- |
| Pixel 10 Pro XL               | Shannon       | Kept, auto-apply waits         | ?                              | Stays on (one SIM)                                 | `CP4A.261205.008.B3`, Android 17, 2026-12-15, one SIM. Test build over 2.3.4: `dumpsys carrier_config` overrides are identical before and after. The config already matched, so nothing had to be written after the call. |
| Pixel 11 / 11 Pro / 11 Pro XL | AOSP ImsStack | Kept, applied after the call   | Kept, applied after the call   | Turned off with automatic data switching off, stays on with it on (two SIMs) | Pixel 11 Pro XL, `CP4A.261205.008.B2`, Android 17, 2026-12-15, two SIMs (physical and eSIM). Nothing is written and IMS is not restarted during the call. After it IMS registers again in 6 s and SMS is sent. The hint and its button work, and the hint goes away with the switching on. The signed 2.4.2 installs over 2.4.1 with identical `dumpsys carrier_config` overrides; export, reset, import and the VoLTE tile work. Emergency callback mode is not checked on a device. |

### 2.4.3

2.4.3 only changes the update check (pre-releases are no longer offered), so the 2.4.2 table above still applies.

### 2.4.4

2.4.4 changes auto-apply after a reboot and the VoLTE status on **Home**. `?` means not checked yet. Please report results with the model and Android build.

| Model                         | IMS stack     | Late Shizuku start           | Both SIMs after a reboot | VoLTE status on Home | Notes |
| ----------------------------- | ------------- | ---------------------------- | ------------------------ | -------------------- | ----- |
| Pixel 6 – 10 (other)   | Shannon       | ?                            | ?                        | ?                    | Also not checked: VoLTE calls after a reboot with only **Keep VoLTE on after reboot**. |
| Pixel 10 Pro XL               | Shannon       | ?                            | One SIM: applied about 12 s after Shizuku started | ? | `CP4A.261205.008.B3`, Android 17, 2026-12-31, one SIM (beeline RU). Installed over 2.4.3, and the `dumpsys carrier_config` overrides are identical before and after the update and after a reboot. IMS registered over LTE with voice available about 20 s after boot, before Shizuku started and before the settings were applied. Auto-apply then restarted IMS, and it was back over LTE in 12 s. Not checked: a call, and whether **Keep VoLTE on after reboot** was on. |
| Pixel 11 / 11 Pro / 11 Pro XL | AOSP ImsStack | Applied within 3 s, 43 s before the next retry | Within 4 s of each other (31 s before) | Yes, over Wi-Fi and unregistered | Pixel 11 Pro XL, `CP4A.261205.008.B2`, Android 17, 2026-12-31, two SIMs, test build of the same code. The signed 2.4.4 installs over it with identical `dumpsys carrier_config` overrides. On MTS, `carrier_volte_available_bool` alone is enough for VoLTE calls. Not checked: revoking and granting the Shizuku permission again, restoring the original opt-in. |
