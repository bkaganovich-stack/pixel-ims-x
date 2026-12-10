# Troubleshooting

## VoLTE does not work after (various situations)

Resetting network related configurations might help resoving the issue.

1. Reset Mobile Network Settings
   1. Open Settings app. Navigate to System -> Reset options.
   2. Click "Reset Mobile Network Settings" to reset Mobile Network Settings. **Do not check Erase eSIMs** if you have active eSIM subscription on your cellphone, otherwise you will lose whole access to your cell subscription.
2. Reset Carrier Services
   1. Open Settings app. Navigate to Apps page.
   2. Click `See all <> apps` section.
   3. Find `Carrier Services` app and click it.
   4. Click `Force Stop` to stop app first.
   5. Click `Storage & cache` page, and then clear all files by clicking `Clear storage` button.
3. Reboot your phone.
4. Start Pixel IMS app. Navigate to desired SIM card page and click "Reset all settings".
5. Try enabling VoLTE again as usual.

## Setting APN as `ims`

Some carriers (e.g. Polish Play) require IMS APN to be set as `ims`. Check [here](https://github.com/kyujin-cho/pixel-volte-patch/issues/136#issuecomment-1565598716) for more informations.

## Carrier system apps sabotage IMS registration

This issue is usually the final problem if all solution applied but your Pixel can't successfully register with your carrier's IMS service.

To determine if your phone falls into this category (assuming you've attempted all the suggested solutions), perform an IMEI check on the [Pixel repair check](https://store.google.com/us/repair?hl=en-US) page.

If you see "Unlocked" text below your phone's name, proceed to the next step. Otherwise (usually Fi) ignore this whole section.

1. Removing the Original Carrier System Apps
   1. Connect your phone to one of your computer with ADB as usual, open `adb shell`.
   2. List the carrier system apps: `pm list packages | grep verizon`. This command will generate a list similar to the following:
      ```
      package:com.verizon.mips.services
      package:com.verizon.services
      package:com.verizon.llkagent
      ```
      Note: This tutorial assumes the original carrier is Verizon, If that's not the case, try using Sprint (`sprint`), T-Mobile (`tmobile`), etc. or manually browse through the list by `pm list packages`.
   3. Disable those apps in the system user space: `pm uninstall -k --user 0 <package id after 'package:'>`. For example:
      ```
      pm uninstall -k --user 0 com.verizon.mips.services
      pm uninstall -k --user 0 com.verizon.services
      pm uninstall -k --user 0 com.verizon.llkagent
      ```
   4. (Optional) You can try rebooting your phone now to see if it works immediately, but it usually doesn't.
2. Restart the IMS registration
   1. Start Pixel IMS app. Navigate to desired SIM card page and click "Reset all settings".
   2. Enable VoLTE (and any other desired features) as usual.
   3. If possible, go to your SIM account on your carrier's website or mobile app and re-register for the VoLTE service.
   4. Reboot until it works (typically twice should be sufficient).
  
### Explanation (the boring part)

There is a possibility that your phone was carrier-locked, especially if it was originally purchased in the United States. Those can be unlocked after about two years, depending on the terms of the contract between the original owner and the carrier.

Although after your Pixel is unlocked, and you can use your SIM from different carrier (especially in countries where Pixels are not officially available), those preloaded apps from the original carrier are still persist and manipulate the system to register some special services like VoLTE, VoWifi and 5G data to the original carrier configurations. This can lead to difficulties in registering these services on your Pixel.

You may need to follow these steps again if you ever perform a factory reset on your phone. It's worth noting that some Android 14 QPR1 Beta users have reported that Pixel IMS is no longer needed. This is however possibly removed in the beta ROM for the sake of platform compability, not because Google decided to open their hands.

## Notification "New SIM in slot N is not configured" (2.2.0+)

The settings saved for that slot belong to another SIM card, so auto-apply left the new one alone. Open the SIM's tab (or tap the notification) and choose **Apply them to this SIM** to reuse the settings, or **Start fresh** to delete them and set the card up again. Swapping cards between slots does not trigger this: each card keeps its own settings.

## "key(s) did not take" in the log (2.2.0+)

After applying, Pixel IMS X reads the configuration back. A key listed here was rewritten by the system or a carrier app; the rest of the settings are in place, and the write is not retried in a loop. Try **Reset all settings** on the SIM tab, restart the phone and turn the features on again. If a key is never accepted, report the log line with your phone model and carrier.

## VoLTE is on but never works with my carrier: advanced VoLTE settings (2.4.0+)

Some carriers require VoLTE to be provisioned separately, and the phone keeps it off until the carrier confirms it. Tap the version number on the **Home** tab 7 times: **Advanced VoLTE settings** then appear at the bottom of each SIM tab, under **Miscellaneous**. Try **Mark VoLTE as provisioned** and **Skip the VoLTE provisioning check**, then restart the phone. Until you tap a switch, the carrier's value applies; **Reset all settings** returns every setting to the carrier's values. Most phones do not need these settings.

## Card "The app stopped unexpectedly" on the Home tab (2.4.0+)

Pixel IMS X crashed or stopped responding since you last dismissed the card (Android 11+). **Share report** opens the share sheet with a text report: app and Android versions, phone model, the error and the end of the app log, with phone numbers, ICCID, IMSI and e-mail addresses masked. Nothing is sent until you pick an app. Attach the report to an issue on GitHub; **Dismiss** hides the card until the next crash.

## Another SIM inserted without a reboot (2.4.0+)

Android keeps carrier config overrides per SIM slot, not per card, and does not clear them when a card is removed. So a card inserted without a reboot, or another eSIM profile, would run with the settings made for the previous card. From 2.4.0, if the new card has no settings of its own, auto-apply clears the slot and restarts IMS; the log says "found the overrides written for SIM …, clearing them". This needs **Auto-apply** on. If another tool's overrides are on the slot, nothing is cleared; restart the phone instead.

## Quick Settings tiles (2.4.1+)

Each SIM has a **VoLTE · SIM N** tile (a switch) and an **IMS · SIM N** tile (registration status; a tap restarts IMS). The icon shows the state: a handset or an antenna with waves for on, a slashed handset or an antenna with a cross for off, a question mark for unknown (no Shizuku, no SIM) and while IMS restarts.

The tiles are refreshed by the app, not by the system: when the carrier config changes, after auto-apply, when the **Home** tab reads the IMS status and after a tap. If IMS drops or comes back by itself, for example when the network is lost, the IMS tile may show the old state until one of these happens; open the app to refresh it. A VoLTE tile showing *Open the app* means the slot still holds another card's settings: choose what to do with them on the SIM tab first.
