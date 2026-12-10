package app.exteraless.backup;

import static org.telegram.messenger.LocaleController.getString;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.LaunchActivity;

import java.io.File;
import java.io.FileInputStream;

import tw.nekomimi.nekogram.helpers.AppRestartHelper;
import tw.nekomimi.nekogram.utils.FileUtil;
import tw.nekomimi.nekogram.utils.ShareUtil;

public final class LinkiSettingsBackupUi {
    private static final String FILE_PREFIX = "linkigram-settings-";

    private LinkiSettingsBackupUi() {}

    public static void export(BaseFragment fragment) {
        final Activity activity = fragment.getParentActivity();
        if (activity == null) return;
        final Context context = activity.getApplicationContext();
        Utilities.globalQueue.postRunnable(() -> {
            try {
                final File file = File.createTempFile(FILE_PREFIX, ".json", AndroidUtilities.getCacheDir());
                FileUtil.writeUtf8String(LinkiSettingsBackup.export(context), file);
                AndroidUtilities.runOnUIThread(() -> {
                    final Activity parent = fragment.getParentActivity();
                    if (parent != null) ShareUtil.shareFile(parent, file);
                });
            } catch (Exception e) {
                FileLog.e("Could not export portable LinkiGram settings");
                AndroidUtilities.runOnUIThread(() -> showError(fragment));
            }
        });
    }

    /** Returns true after claiming a portable LinkiGram file, including an invalid one named by the exporter. */
    public static boolean confirmImport(BaseFragment fragment, File file, String displayName) {
        final Activity activity = fragment.getParentActivity();
        if (activity == null) return false;
        final boolean namedLinkiBackup = displayName != null
                && (displayName.equals("nimarkogram_config.json") || displayName.startsWith(FILE_PREFIX));
        if (file.length() > LinkiSettingsBackup.MAX_BYTES) {
            if (namedLinkiBackup) showError(fragment);
            return namedLinkiBackup;
        }
        final LinkiSettingsBackup.Plan plan;
        try (FileInputStream input = new FileInputStream(file)) {
            plan = LinkiSettingsBackup.parse(LinkiSettingsBackup.read(input));
        } catch (LinkiSettingsBackup.InvalidBackupException error) {
            showError(fragment);
            return true;
        } catch (Exception error) {
            if (namedLinkiBackup) showError(fragment);
            return namedLinkiBackup;
        }
        if (plan == null) {
            if (namedLinkiBackup) showError(fragment);
            return namedLinkiBackup;
        }
        if (plan.size() == 0) {
            BulletinFactory.of(fragment).createErrorBulletin(getString(R.string.LinkiPortableBackupEmpty)).show();
            return true;
        }

        fragment.showDialog(new AlertDialog.Builder(activity, fragment.getResourceProvider())
                .setTitle(getString(R.string.LinkiPortableBackup))
                .setMessage(LocaleController.formatString(R.string.LinkiPortableBackupConfirm, plan.size()))
                .setPositiveButton(getString(R.string.Import), (dialog, which) -> apply(fragment, plan))
                .setNegativeButton(getString(R.string.Cancel), null)
                .create());
        return true;
    }

    private static void apply(BaseFragment fragment, LinkiSettingsBackup.Plan plan) {
        final Activity activity = fragment.getParentActivity();
        if (activity == null) return;
        final Context context = activity.getApplicationContext();
        Utilities.globalQueue.postRunnable(() -> {
            try {
                LinkiSettingsBackup.apply(context, plan);
                AndroidUtilities.runOnUIThread(() -> showRestart(fragment));
            } catch (Exception e) {
                FileLog.e("Could not restore portable LinkiGram settings");
                AndroidUtilities.runOnUIThread(() -> showError(fragment));
            }
        });
    }

    private static void showRestart(BaseFragment fragment) {
        final Activity activity = fragment.getParentActivity();
        if (activity == null) return;
        fragment.showDialog(new AlertDialog.Builder(activity, fragment.getResourceProvider())
                .setTitle(getString(R.string.LinkiPortableBackup))
                .setMessage(getString(R.string.RestartAppToTakeEffect))
                .setPositiveButton(getString(R.string.RestartApp), (dialog, which) ->
                        AppRestartHelper.triggerRebirth(activity, new Intent(activity, LaunchActivity.class)))
                .setNegativeButton(getString(R.string.Cancel), null)
                .create());
    }

    private static void showError(BaseFragment fragment) {
        if (fragment.getParentActivity() != null) {
            BulletinFactory.of(fragment).createErrorBulletin(getString(R.string.LinkiPortableBackupError)).show();
        }
    }
}
