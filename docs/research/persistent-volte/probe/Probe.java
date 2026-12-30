package dev.pims.probe;

import android.app.Instrumentation;
import android.app.UiAutomation;
import android.os.Binder;
import android.os.Build;
import android.os.Bundle;
import android.os.PersistableBundle;
import android.os.Process;
import android.telephony.CarrierConfigManager;

/**
 * Research only: writes or reads the single key carrier_volte_available_bool for one
 * subscription, with the shell's permissions delegated to this app's own uid. That is the
 * identity BrokerInstrumentation has when it writes through Shizuku.
 *
 * adb shell am instrument -w --no-hidden-api-checks -e sub N -e op read|temp|persist dev.pims.probe/.Probe
 *
 * It never clears anything: overrideConfig(sub, null, ...) would drop every override of the SIM.
 */
public class Probe extends Instrumentation {
    private Bundle args;

    @Override
    public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        args = arguments;
        start();
    }

    @Override
    public void onStart() {
        Bundle out = new Bundle();
        out.putString("identity", "uid=" + Process.myUid() + " build=" + Build.TYPE);
        UiAutomation ui = getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
        try {
            int sub = Integer.parseInt(args.getString("sub"));
            String op = args.getString("op", "read");
            ui.adoptShellPermissionIdentity("android.permission.MODIFY_PHONE_STATE", "android.permission.READ_PHONE_STATE",
                    "android.permission.READ_PRIVILEGED_PHONE_STATE");
            CarrierConfigManager ccm = getContext().getSystemService(CarrierConfigManager.class);
            out.putString("before", read(ccm, sub));
            if (op.equals("temp") || op.equals("persist")) {
                PersistableBundle b = new PersistableBundle();
                b.putBoolean(CarrierConfigManager.KEY_CARRIER_VOLTE_AVAILABLE_BOOL, true);
                try {
                    CarrierConfigManager.class
                            .getMethod("overrideConfig", int.class, PersistableBundle.class, boolean.class)
                            .invoke(ccm, sub, b, op.equals("persist"));
                    out.putString("write", op + ": accepted");
                } catch (java.lang.reflect.InvocationTargetException e) {
                    out.putString("write", op + ": REFUSED " + e.getCause());
                }
                Thread.sleep(1500);
                out.putString("after", read(ccm, sub));
            }
        } catch (Throwable t) {
            out.putString("error", t.toString());
        } finally {
            ui.dropShellPermissionIdentity();
        }
        finish(0, out);
    }

    private static String read(CarrierConfigManager ccm, int sub) {
        String k = CarrierConfigManager.KEY_CARRIER_VOLTE_AVAILABLE_BOOL;
        return k + "=" + ccm.getConfigForSubId(sub, k).get(k);
    }
}
