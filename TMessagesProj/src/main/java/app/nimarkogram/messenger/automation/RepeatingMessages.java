package app.nimarkogram.messenger.automation;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.text.TextUtils;
import android.util.Base64;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;
import org.telegram.messenger.AccountInstance;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessageChatArguments;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import java.util.ArrayList;
import java.util.UUID;

/** Device-local recurring text messages. Negative picker periods never reach Telegram RPCs. */
public final class RepeatingMessages {
    private static final String ACTION = "app.linkigram.REPEAT_MESSAGE";
    private static final long MAX_PERIOD_SECONDS = 31 * 86400;
    private static final long NETWORK_RETRY_MS = 2000;
    private static String cachedSource;
    private static JSONArray cachedJobs = new JSONArray();

    private RepeatingMessages() {}
    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("linki_repeating_messages", Context.MODE_PRIVATE);
    }
    private static JSONArray read() throws JSONException {
        return new JSONArray(prefs().getString("jobs", "[]"));
    }

    private static synchronized JSONArray snapshot() {
        String source = prefs().getString("jobs", "[]");
        if (!source.equals(cachedSource)) {
            try {
                cachedJobs = new JSONArray(source);
            } catch (JSONException e) {
                FileLog.e("Cannot read local repeating messages");
                cachedJobs = new JSONArray();
            }
            cachedSource = source;
        }
        return cachedJobs;
    }

    private static void save(JSONArray jobs, int account, long dialog) {
        if (!prefs().edit().putString("jobs", jobs.toString()).commit()) {
            throw new IllegalStateException("Cannot persist repeating messages");
        }
        if (account >= 0) {
            AndroidUtilities.runOnUIThread(() -> NotificationCenter.getInstance(account)
                    .postNotificationName(NotificationCenter.linkiRepeatsUpdated, dialog));
        }
    }

    private static String encode(TLRPC.Message message) throws Exception {
        if (message == null) return "";
        NativeByteBuffer buffer = new NativeByteBuffer(message.getObjectSize());
        try {
            message.serializeToStream(buffer);
            byte[] bytes = new byte[buffer.length()];
            buffer.position(0); buffer.readBytes(bytes, true);
            return Base64.encodeToString(bytes, Base64.NO_WRAP);
        } finally { buffer.reuse(); }
    }
    private static MessageObject decode(int account, String encoded) throws Exception {
        if (encoded.isEmpty()) return null;
        byte[] bytes = Base64.decode(encoded, Base64.NO_WRAP);
        NativeByteBuffer buffer = new NativeByteBuffer(bytes.length);
        try {
            buffer.writeBytes(bytes); buffer.position(0);
            TLRPC.Message message = TLRPC.Message.TLdeserialize(buffer, buffer.readInt32(true), true);
            return new MessageObject(account, message, false, false);
        } finally { buffer.reuse(); }
    }
    public static synchronized boolean capture(int account, SendMessagesHelper.SendMessageParams params) {
        if (params.scheduleRepeatPeriod >= 0) return false;
        SendMessageChatArguments arguments = params.sendMessageChatArguments;
        if (TextUtils.isEmpty(params.message) || params.photo != null || params.document != null
                || params.location != null || params.user != null || params.poll != null || params.todo != null
                || params.game != null || params.invoice != null || params.richMessage != null
                || params.retryMessageObject != null || params.suggestionParams != null
                || params.replyMarkup != null || params.sendingStory != null || params.replyToStoryItem != null
                || arguments != null && (arguments.welcomeMessageChatId != 0
                || arguments.quickReplyShortcut != null || arguments.quickReplyShortcutId != 0)
                || params.payStars > 0 || params.stars > 0 || params.peer == 0
                || DialogObject.isEncryptedDialog(params.peer)
                || !UserConfig.getInstance(account).isClientActivated()
                || MessagesController.getInstance(account).getSendPaidMessagesStars(params.peer) > 0) {
            reject();
            return true;
        }
        try {
            long seconds = -(long) params.scheduleRepeatPeriod;
            if (seconds < 60 || seconds > MAX_PERIOD_SECONDS || params.scheduleDate <= 0
                    || params.scheduleDate == 0x7FFFFFFE) {
                reject();
                return true;
            }
            TLRPC.TL_message template = new TLRPC.TL_message();
            template.message = params.message;
            template.peer_id = MessagesController.getInstance(account).getPeer(params.peer);
            if (params.entities != null && !params.entities.isEmpty()) {
                template.entities = params.entities;
                template.flags |= 128;
            }
            JSONObject job = new JSONObject();
            job.put("id", UUID.randomUUID().toString());
            job.put("user", UserConfig.getInstance(account).getClientUserId());
            job.put("test", ConnectionsManager.getInstance(account).isTestBackend());
            job.put("dialog", params.peer);
            job.put("period", seconds);
            job.put("next", Math.max(System.currentTimeMillis() + 1000, params.scheduleDate * 1000L));
            job.put("message", encode(template));
            job.put("text", params.message);
            job.put("reply", encode(params.replyToMsg == null ? null : params.replyToMsg.messageOwner));
            job.put("topic", encode(params.replyToTopMsg == null ? null : params.replyToTopMsg.messageOwner));
            job.put("topic_id", params.replyToTopMsg == null ? 0 : params.replyToTopMsg.getId());
            job.put("search_links", params.searchLinks);
            job.put("reply_main", params.replyToMsg != null && params.replyToMsg.isTopicMainMessage);
            job.put("topic_main", params.replyToTopMsg != null && params.replyToTopMsg.isTopicMainMessage);
            job.put("same_target", params.replyToMsg != null && params.replyToMsg == params.replyToTopMsg);
            job.put("notify", params.notify);
            job.put("mono", params.monoForumPeer);
            JSONArray jobs = read();
            jobs.put(job);
            save(jobs, account, params.peer);
            arm(job);
            toast(R.string.LinkiRepeatSaved);
        } catch (Exception e) {
            FileLog.e("Cannot save a local repeating message");
            toast(R.string.LinkiAutomationError);
        }
        return true;
    }
    public static void reject() { toast(R.string.LinkiRepeatTextOnly); }
    private static void toast(int id) {
        AndroidUtilities.runOnUIThread(() -> android.widget.Toast.makeText(ApplicationLoader.applicationContext,
                LocaleController.getString(id), android.widget.Toast.LENGTH_LONG).show());
    }
    private static PendingIntent pending(JSONObject job) {
        Context context = ApplicationLoader.applicationContext;
        Intent intent = new Intent(context, Receiver.class).setAction(ACTION)
                .setData(Uri.parse("linkigram-repeat://job/" + job.optString("id")));
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
    private static void arm(JSONObject job) {
        AlarmManager alarms = (AlarmManager) ApplicationLoader.applicationContext.getSystemService(Context.ALARM_SERVICE);
        long date = Math.max(System.currentTimeMillis() + 1000, job.optLong("next"));
        try {
            if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, date, pending(job)); return;
            }
        } catch (SecurityException ignored) {}
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, date, pending(job));
    }
    public static void restore() {
        AndroidUtilities.runOnUIThread(RepeatingMessages::restoreAlarms);
    }

    private static synchronized void restoreAlarms() {
        JSONArray jobs = snapshot();
        for (int i = 0; i < jobs.length(); i++) {
            JSONObject job = jobs.optJSONObject(i);
            if (job != null && !job.optString("id").isEmpty() && job.optLong("next") > 0) {
                try {
                    arm(job);
                } catch (RuntimeException e) {
                    FileLog.e("Cannot restore an alarm for a local repeating message");
                }
            }
        }
    }

    private static int account(JSONObject job) {
        for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++) {
            if (UserConfig.getInstance(i).isClientActivated()
                    && UserConfig.getInstance(i).getClientUserId() == job.optLong("user")
                    && ConnectionsManager.getInstance(i).isTestBackend() == job.optBoolean("test")) return i;
        }
        return -1;
    }
    static long nextOccurrence(long previous, long now, long seconds) {
        if (seconds < 60 || seconds > MAX_PERIOD_SECONDS || previous <= 0 || now < previous) {
            return 0;
        }
        long period = seconds * 1000;
        return now + period - (now - previous) % period;
    }

    private static synchronized void fire(String id, Runnable complete) {
        try {
            JSONArray jobs = read();
            for (int i = 0; i < jobs.length(); i++) {
                JSONObject job = jobs.optJSONObject(i);
                if (job == null || !id.equals(job.optString("id"))) continue;
                long due = job.optLong("next");
                long now = System.currentTimeMillis();
                if (due > now) {
                    arm(job);
                    break;
                }
                int ownerAccount = account(job);
                long next = nextOccurrence(due, now, job.optLong("period"));
                if (ownerAccount < 0 || next == 0) {
                    remove(id);
                    break;
                }
                job.put("next", next);
                save(jobs, ownerAccount, job.optLong("dialog"));
                arm(job);
                ConnectionsManager.getInstance(ownerAccount).resumeNetworkMaybe();
                deliver(job, ownerAccount, 0, complete);
                return;
            }
        } catch (Exception e) {
            FileLog.e("Cannot dispatch a local repeating message");
        }
        complete.run();
    }

    private static boolean isCurrentOccurrence(JSONObject job, int account) {
        if (account(job) != account) return false;
        JSONArray jobs = snapshot();
        for (int i = 0; i < jobs.length(); i++) {
            JSONObject current = jobs.optJSONObject(i);
            if (current != null && job.optString("id").equals(current.optString("id"))) {
                return job.optLong("next") == current.optLong("next");
            }
        }
        return false;
    }

    private static void deliver(JSONObject job, int account, int attempt, Runnable complete) {
        if (!isCurrentOccurrence(job, account)) {
            complete.run();
            return;
        }
        long dialogId = job.optLong("dialog");
        if (dialogId == 0 || DialogObject.isEncryptedDialog(dialogId)) {
            complete.run();
            return;
        }
        MessagesController controller = MessagesController.getInstance(account);
        boolean peerLoaded = dialogId > 0 ? controller.getUser(dialogId) != null : controller.getChat(-dialogId) != null;
        if (attempt == 0 && !peerLoaded) {
            loadPeer(job, account, dialogId, controller);
        }
        int state = ConnectionsManager.getInstance(account).getConnectionState();
        if (!peerLoaded || state != ConnectionsManager.ConnectionStateConnected
                && state != ConnectionsManager.ConnectionStateUpdating) {
            if (attempt < 2) {
                AndroidUtilities.runOnUIThread(() -> deliver(job, account, attempt + 1, complete), NETWORK_RETRY_MS);
            } else {
                complete.run();
            }
            return;
        }
        try {
            MessageObject template = decode(account, job.getString("message"));
            MessageObject reply = decode(account, job.optString("reply"));
            MessageObject topic = decode(account, job.optString("topic"));
            if (controller.getSendPaidMessagesStars(dialogId) > 0) return;
            TLRPC.Chat chat = dialogId < 0 ? controller.getChat(-dialogId) : null;
            // Old jobs did not persist the forum marker. Do not guess while the chat is unavailable.
            if (topic != null && !job.has("topic_main") && dialogId < 0 && chat == null) return;
            boolean forum = ChatObject.isForum(chat);
            if (topic != null) {
                topic.isTopicMainMessage = forum || job.optBoolean("topic_main");
            }
            if (reply == null && topic != null && topic.isTopicMainMessage) reply = topic;
            if (reply != null) {
                boolean sameMessage = topic != null && reply.getId() == topic.getId()
                        && reply.getDialogId() == topic.getDialogId();
                reply.isTopicMainMessage = job.has("reply_main") ? job.optBoolean("reply_main")
                        : forum && sameMessage;
                if (sameMessage && (job.optBoolean("same_target") || !job.has("same_target"))) reply = topic;
            }
            SendMessagesHelper.SendMessageParams params = SendMessagesHelper.SendMessageParams.of(
                    template.messageOwner.message, dialogId,
                    reply, topic,
                    null, job.optBoolean("search_links", true), template.messageOwner.entities,
                    null, null, job.optBoolean("notify", true), 0, 0, null, false);
            params.monoForumPeer = job.optLong("mono");
            params.canSendGames = false;
            SendMessagesHelper.getInstance(account).sendMessage(params);
        } catch (Exception e) {
            FileLog.e("Cannot send a local repeating message");
        } finally {
            complete.run();
        }
    }

    private static void loadPeer(JSONObject job, int account, long dialogId, MessagesController controller) {
        MessagesStorage storage = AccountInstance.getInstance(account).getMessagesStorage();
        storage.getStorageQueue().postRunnable(() -> {
            TLRPC.User user = dialogId > 0 ? storage.getUser(dialogId) : null;
            TLRPC.Chat chat = dialogId < 0 ? storage.getChat(-dialogId) : null;
            AndroidUtilities.runOnUIThread(() -> {
                if (isCurrentOccurrence(job, account)) {
                    if (user != null) controller.putUser(user, true);
                    if (chat != null) controller.putChat(chat, true);
                }
            });
        });
    }

    private static synchronized void remove(String id) {
        try {
            JSONArray jobs = read();
            for (int i = 0; i < jobs.length(); i++) {
                JSONObject job = jobs.optJSONObject(i);
                if (job != null && id.equals(job.optString("id"))) {
                    jobs.remove(i);
                    save(jobs, account(job), job.optLong("dialog"));
                    AlarmManager alarms = (AlarmManager) ApplicationLoader.applicationContext.getSystemService(Context.ALARM_SERVICE);
                    alarms.cancel(pending(job));
                    return;
                }
            }
        } catch (Exception e) {
            FileLog.e("Cannot cancel a local repeating message");
            toast(R.string.LinkiAutomationError);
        }
    }
    private static boolean matches(JSONObject job, int account, long dialog, long topicId) {
        if (job == null || job.optLong("dialog") != dialog || account(job) != account) return false;
        if (topicId == 0) return true;
        long monoPeer = job.optLong("mono");
        if (monoPeer != 0) return monoPeer == topicId;
        try {
            long savedTopicId = job.optLong("topic_id", -1);
            if (savedTopicId < 0) {
                MessageObject topic = decode(account, job.optString("topic"));
                savedTopicId = topic == null ? 0 : topic.getId();
            }
            if (savedTopicId == 0 && topicId == 1 && dialog < 0
                    && ChatObject.isForum(MessagesController.getInstance(account).getChat(-dialog))) {
                savedTopicId = 1;
            }
            return savedTopicId == topicId;
        } catch (Exception e) {
            FileLog.e("Cannot read the topic of a local repeating message");
            return false;
        }
    }

    private static ArrayList<JSONObject> matching(int account, long dialog, long topicId) {
        ArrayList<JSONObject> selected = new ArrayList<>();
        JSONArray jobs = snapshot();
        for (int i = 0; i < jobs.length(); i++) {
            JSONObject job = jobs.optJSONObject(i);
            if (matches(job, account, dialog, topicId)) {
                selected.add(job);
            }
        }
        selected.sort((a, b) -> Long.compare(a.optLong("next"), b.optLong("next")));
        return selected;
    }

    public static boolean hasJobs(int account, long dialog, long topicId) {
        JSONArray jobs = snapshot();
        for (int i = 0; i < jobs.length(); i++) {
            if (matches(jobs.optJSONObject(i), account, dialog, topicId)) return true;
        }
        return false;
    }

    private static CharSequence label(JSONObject job) {
        String text = job.optString("text");
        return (text.length() > 200 ? text.substring(0, 200) + "…" : text) + "\n"
                + LocaleController.getString(R.string.LinkiRepeatLocalLabel) + " · "
                + LocaleController.formatDateTime(job.optLong("next") / 1000, true)
                + " · " + RepeatPicker.label(job.optInt("period"));
    }
    private static void confirmRemove(BaseFragment fragment, JSONObject job) {
        if (fragment.getParentActivity() == null) return;
        AlertDialog.Builder confirm = new AlertDialog.Builder(fragment.getParentActivity(), fragment.getResourceProvider());
        confirm.setTitle(LocaleController.getString(R.string.LinkiRepeatCancel));
        confirm.setMessage(job.optString("text"));
        confirm.setPositiveButton(LocaleController.getString(R.string.Delete), (d, w) -> remove(job.optString("id")));
        confirm.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        fragment.showDialog(confirm.create());
    }
    public static void bindScheduled(LinearLayout container, BaseFragment fragment, int account, long dialog, long topicId) {
        container.removeAllViews();
        for (JSONObject job : matching(account, dialog, topicId)) {
            TextView row = new TextView(container.getContext());
            row.setText(label(job));
            row.setTextSize(15);
            row.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, fragment.getResourceProvider()));
            row.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12), AndroidUtilities.dp(16), AndroidUtilities.dp(12));
            row.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(16),
                    Theme.getColor(Theme.key_windowBackgroundWhite, fragment.getResourceProvider())));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(AndroidUtilities.dp(12), AndroidUtilities.dp(4), AndroidUtilities.dp(12), AndroidUtilities.dp(4));
            container.addView(row, lp);
            row.setOnClickListener(v -> confirmRemove(fragment, job));
        }
    }
    public static void show(BaseFragment fragment, int account, long dialog, long topicId) {
        ArrayList<JSONObject> selected = matching(account, dialog, topicId);
        ArrayList<CharSequence> labels = new ArrayList<>();
        for (JSONObject job : selected) labels.add(label(job));
        AlertDialog.Builder builder = new AlertDialog.Builder(fragment.getParentActivity());
        builder.setTitle(LocaleController.getString(R.string.LinkiRepeatingMessages));
        if (selected.isEmpty()) builder.setMessage(LocaleController.getString(R.string.LinkiRepeatEmpty));
        else builder.setItems(labels.toArray(new CharSequence[0]), (dialogInterface, which) -> confirmRemove(fragment, selected.get(which)));
        builder.setNegativeButton(LocaleController.getString(R.string.Close), null);
        fragment.showDialog(builder.create());
    }
    public static class Receiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            String action = intent.getAction();
            if (!ACTION.equals(action)) {
                if (Intent.ACTION_BOOT_COMPLETED.equals(action)
                        || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                        || AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED.equals(action)) {
                    restore();
                }
                return;
            }
            Uri data = intent.getData();
            if (data == null || data.getLastPathSegment() == null) return;
            PendingResult result = goAsync();
            AndroidUtilities.runOnUIThread(() -> {
                try {
                    ApplicationLoader.postInitApplication();
                } catch (RuntimeException e) {
                    FileLog.e("Cannot initialize the local repeating message receiver");
                    result.finish();
                    return;
                }
                fire(data.getLastPathSegment(), result::finish);
            });
        }
    }
}
