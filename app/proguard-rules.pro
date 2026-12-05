# R8 for the release build: shrink and optimize, but keep every name.
#
# Not renaming costs a little size and buys a lot of safety here. The app reaches hidden
# framework APIs by name (Utils.stopDelegateShellPermissionIdentityCompat,
# ImsRegistrationCheck, SubscriptionModer.allSubscriptions), starts its instrumentations by
# class name (BrokerInstrumentation in our process, LegacyExportInstrumentation inside the
# old Pixel IMS app), keeps WorkManager work by worker class name across updates, and
# writes exception class names and stack traces to the boot log. With original names all
# of that reads and works as in a debug build. The code is open source, so renaming hides
# nothing.
-dontobfuscate

# Readable stack traces in the boot log and in bug reports.
-keepattributes SourceFile,LineNumberTable

# Started by name through IActivityManager.startInstrumentation, not only from the
# manifest: keep them whole, including the result keys the other side reads.
-keep class dev.bluehouse.enablevolte.BrokerInstrumentation { *; }
-keep class dev.bluehouse.enablevolte.migration.LegacyExportInstrumentation { *; }

# Looked up with Class.forName in pages/Config.kt (quick settings tile shortcuts).
-keep class dev.bluehouse.enablevolte.SIM*QSTileService
