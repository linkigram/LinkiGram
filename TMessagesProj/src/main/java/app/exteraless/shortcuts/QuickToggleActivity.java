package app.exteraless.shortcuts;

import android.app.Activity;
import android.os.Bundle;
import android.widget.Toast;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;

import app.exteraless.plugins.PluginsController;

public class QuickToggleActivity extends Activity {

    public static final String ACTION_GHOST_MODE = "app.exteraless.action.TOGGLE_GHOST_MODE";
    public static final String ACTION_SAFE_MODE = "app.exteraless.action.TOGGLE_SAFE_MODE";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final String action = getIntent() == null ? null : getIntent().getAction();
        CharSequence message = null;
        try {
            ApplicationLoader.postInitApplication();
            if (ACTION_GHOST_MODE.equals(action)) {
                startActivity(new android.content.Intent(this, org.telegram.ui.LaunchActivity.class)
                        .setAction(android.content.Intent.ACTION_VIEW)
                        .setData(android.net.Uri.parse("tg://settings/privacy/last-seen")));
            } else if (ACTION_SAFE_MODE.equals(action)) {
                message = toggleSafeMode();
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        if (message != null) {
            Toast.makeText(getApplicationContext(), message, Toast.LENGTH_SHORT).show();
        }
        finish();
    }

    private CharSequence toggleSafeMode() {
        final PluginsController controller = PluginsController.getInstance();
        final boolean enabled = !controller.isSafeMode();
        controller.restart(enabled);
        return LocaleController.getString(enabled
                ? R.string.PluginsSafeModeEnabledNow
                : R.string.PluginsSafeModeDisabledNow);
    }
}
