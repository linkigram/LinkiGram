package app.exteraless.speech;

import android.app.Activity;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;

import java.io.File;
import java.util.concurrent.Future;

public final class OfflineVoiceTranscription {
    private OfflineVoiceTranscription() {
    }

    public static boolean canTranscribe(MessageObject message) {
        return message != null && message.isVoice() && !message.isVoiceOnce() && !message.isEphemeral();
    }

    public static void show(BaseFragment fragment, MessageObject message, boolean allowCopy) {
        Activity activity = fragment.getParentActivity();
        if (activity == null || !canTranscribe(message)) return;
        if (!VoskTranscriber.isReady()) {
            AlertDialog.Builder setup = dialog(fragment, activity);
            setup.setMessage(LocaleController.getString(R.string.LX_NoModel));
            setup.setPositiveButton(LocaleController.getString(R.string.Settings),
                    (dialog, which) -> fragment.presentFragment(new VoskSettingsActivity()));
            setup.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
            fragment.showDialog(setup.create());
            return;
        }

        String attachPath = message.messageOwner.attachPath;
        File file = attachPath == null ? null : new File(attachPath);
        if (file == null || !file.isFile()) {
            file = FileLoader.getInstance(message.currentAccount).getPathToMessage(message.messageOwner);
        }
        if (file == null || !file.isFile()) {
            AlertDialog.Builder missing = dialog(fragment, activity);
            missing.setMessage(LocaleController.getString(R.string.LX_VoiceNotDownloaded));
            missing.setPositiveButton(LocaleController.getString(R.string.OK), null);
            fragment.showDialog(missing.create());
            return;
        }

        AlertDialog progress = new AlertDialog(activity, AlertDialog.ALERT_TYPE_SPINNER);
        progress.setMessage(LocaleController.getString(R.string.LX_Transcribing));
        progress.setCanCancel(true);
        boolean[] finished = {false};
        Future<?>[] task = new Future<?>[1];
        if (fragment.showDialog(progress, ignored -> {
            if (!finished[0]) {
                finished[0] = true;
                if (task[0] != null) task[0].cancel(true);
            }
        }) == null) {
            return;
        }
        task[0] = VoskTranscriber.transcribeCancellable(file.getAbsolutePath(), (text, error) ->
                AndroidUtilities.runOnUIThread(() -> {
                    if (finished[0]) return;
                    finished[0] = true;
                    progress.dismiss();
                    Activity current = fragment.getParentActivity();
                    if (current == null || current.isFinishing()) return;

                    AlertDialog.Builder result = dialog(fragment, current);
                    boolean recognized = error == null && text != null && !text.isEmpty();
                    result.setMessage(recognized ? text : LocaleController.getString(error == null
                            ? R.string.VoskNothingRecognized : R.string.LX_RecognitionError));
                    result.setPositiveButton(LocaleController.getString(R.string.OK), null);
                    if (recognized && allowCopy) {
                        result.setNeutralButton(LocaleController.getString(R.string.Copy),
                                (dialog, which) -> AndroidUtilities.addToClipboard(text));
                    }
                    fragment.showDialog(result.create());
                }));
    }

    private static AlertDialog.Builder dialog(BaseFragment fragment, Activity activity) {
        AlertDialog.Builder builder = new AlertDialog.Builder(activity, fragment.getResourceProvider());
        builder.setTitle(LocaleController.getString(R.string.LX_Offline));
        return builder;
    }
}
