package app.exteraless.backup;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.google.gson.Strictness;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Portable settings only. Account stores, credentials and plugin permissions have no import rules. */
public final class LinkiSettingsBackup {
    private static final Gson JSON = new GsonBuilder().setStrictness(Strictness.STRICT).setPrettyPrinting().create();
    private static final String MAGIC = "linkigram-settings";
    private static final String LEGACY_MAGIC = "nimarkoconfig";
    private static final String LINKI = "nimarkoconfig";
    private static final String NEKO = "nkmrcfg";
    private static final String UPDATER = "nimarko_update";
    public static final int MAX_BYTES = 2 * 1024 * 1024;

    private record Rule(String store, String key, String type, String legacyKey) {}

    private static final Rule[] RULES = {
            new Rule(LINKI, "settingsIconColorMode", "mode", "settingsIconColorMode"),
            new Rule(LINKI, "settingsIconCustomColor", "rgb", "settingsIconCustomColor"),
            new Rule(LINKI, "drawSnowEverywhere", "b", "drawSnowEverywhere"),
            new Rule(LINKI, "holidayStyleEnabled", "b", "holidayStyleEnabled"),
            new Rule(LINKI, "linkigramYouEnabled", "b", "linkigramYouEnabled"),
            new Rule(LINKI, "colorOs17ThemeEnabled", "b", "colorOs17ThemeEnabled"),
            new Rule(LINKI, "colorOs17PreviousYouTheme", "b", "colorOs17PreviousYouTheme"),
            new Rule(LINKI, "margy_monet", "b", "margy_monet"),
            new Rule(LINKI, "linkigramYouSeedColor", "themeColor", "linkigramYouSeedColor"),
            new Rule(LINKI, "linkigramYouRadius_bubble", "themeRadius", "linkigramYouRadius_bubble"),
            new Rule(LINKI, "linkigramYouRadius_popup", "themeRadius", "linkigramYouRadius_popup"),
            new Rule(LINKI, "linkigramYouRadius_dialog", "themeRadius", "linkigramYouRadius_dialog"),
            new Rule(LINKI, "linkigramYouRadius_section", "themeRadius", "linkigramYouRadius_section"),
            new Rule(LINKI, "linkigramYouRole_1_light", "themeColor", "linkigramYouRole_1_light"),
            new Rule(LINKI, "linkigramYouRole_1_dark", "themeColor", "linkigramYouRole_1_dark"),
            new Rule(LINKI, "linkigramYouRole_2_light", "themeColor", "linkigramYouRole_2_light"),
            new Rule(LINKI, "linkigramYouRole_2_dark", "themeColor", "linkigramYouRole_2_dark"),
            new Rule(LINKI, "linkigramYouRole_3_light", "themeColor", "linkigramYouRole_3_light"),
            new Rule(LINKI, "linkigramYouRole_3_dark", "themeColor", "linkigramYouRole_3_dark"),
            new Rule(LINKI, "linkigramYouRole_4_light", "themeColor", "linkigramYouRole_4_light"),
            new Rule(LINKI, "linkigramYouRole_4_dark", "themeColor", "linkigramYouRole_4_dark"),
            new Rule(LINKI, "linkigramYouRole_5_light", "themeColor", "linkigramYouRole_5_light"),
            new Rule(LINKI, "linkigramYouRole_5_dark", "themeColor", "linkigramYouRole_5_dark"),
            new Rule(LINKI, "linkigramYouRole_6_light", "themeColor", "linkigramYouRole_6_light"),
            new Rule(LINKI, "linkigramYouRole_6_dark", "themeColor", "linkigramYouRole_6_dark"),
            new Rule(LINKI, "linkigramYouRole_8_light", "themeColor", "linkigramYouRole_8_light"),
            new Rule(LINKI, "linkigramYouRole_8_dark", "themeColor", "linkigramYouRole_8_dark"),
            new Rule(LINKI, "linkigramYouRole_10_light", "themeColor", "linkigramYouRole_10_light"),
            new Rule(LINKI, "linkigramYouRole_10_dark", "themeColor", "linkigramYouRole_10_dark"),
            new Rule(LINKI, "linkigramYouRole_100_light", "themeColor", "linkigramYouRole_100_light"),
            new Rule(LINKI, "linkigramYouRole_100_dark", "themeColor", "linkigramYouRole_100_dark"),
            new Rule(LINKI, "linkigramYouRole_101_light", "themeColor", "linkigramYouRole_101_light"),
            new Rule(LINKI, "linkigramYouRole_101_dark", "themeColor", "linkigramYouRole_101_dark"),
            new Rule(LINKI, "extras_localTranslate", "b", "extras_localTranslate"),
            new Rule(LINKI, "dialogsMenuOrder", "order", "dialogsMenuOrder"),
            new Rule(LINKI, "readAllInMenu", "b", "readAllInMenu"),
            new Rule(LINKI, "dialogsMenuShowTheme", "b", "dialogsMenuShowTheme"),
            new Rule(LINKI, "dialogsMenuShowReadAll", "b", "dialogsMenuShowReadAll"),
            new Rule(LINKI, "dialogsMenuShowNewGroup", "b", "dialogsMenuShowNewGroup"),
            new Rule(LINKI, "dialogsMenuShowSaved", "b", "dialogsMenuShowSaved"),
            new Rule(LINKI, "dialogsMenuShowSmartCenter", "b", "dialogsMenuShowSmartCenter"),
            new Rule(LINKI, "dialogsMenuShowSettings", "b", "dialogsMenuShowSettings"),
            new Rule(UPDATER, "autoOTA", "b", "autoOTA"),
            new Rule(NEKO, "TypefaceUseDefault", "b", "systemFonts"),
            new Rule(NEKO, "showSeconds", "b", "showSeconds"),
            new Rule(NEKO, "OEGeneralDownloadSpeedBoost", "downloadSpeed", "downloadSpeedBoost"),
            new Rule(NEKO, "ConfirmAVMessage", "b", "extras_confirmRecording"),
            new Rule(NEKO, "AskBeforeCalling", "b", "extras_confirmCall"),
            new Rule(NEKO, "OEChatsInlineMathCalculator", "b", "extras_inlineMath"),
            new Rule(NEKO, "OEChatsStripTrackingOnOpen", "b", "extras_cleanOpen"),
            new Rule(NEKO, "OEChatsStripTrackingOnPaste", "b", "extras_cleanPaste"),
            new Rule(NEKO, "OEChatsAlwaysSendInHD", "b", "extras_hdPhotos"),
            new Rule(NEKO, "LinkiArticleEditorDrafts", "b", "richArticle"),
            new Rule(NEKO, "OEVoskLanguage", "language", "OEVoskLanguage"),
            new Rule(NEKO, "EnableSaveDeletedMessages", "b", "saveDeletedMessages"),
            new Rule(NEKO, "EnableSaveEditsHistory", "b", "enableSaveEditsHistory"),
            new Rule(NEKO, "SaveInArchivedChats", "b", "saveInArchivedChats"),
            new Rule(NEKO, "MessageSavingSaveMedia", "b", "saveMediaFiles"),
            new Rule(NEKO, "SaveLocalLastSeen", "b", "saveLocalLastSeen"),
            new Rule(NEKO, "OEAyuSaveReadDate", "b", "saveReadDate"),
            new Rule(NEKO, "SaveDeletedInPrivateChats", "b", "saveDeletedInPrivateChats"),
            new Rule(NEKO, "SaveDeletedInGroups", "b", "saveDeletedInGroups"),
            new Rule(NEKO, "SaveDeletedInChannels", "b", "saveDeletedInChannels"),
            new Rule(NEKO, "SaveDeletedMessageForBotUser", "b", "saveDeletedMessageForBotUser"),
            new Rule(NEKO, "SaveDeletedMessageForBot", "b", "saveDeletedMessageForBot"),
            new Rule(NEKO, "SaveMediaInPrivateChats", "b", "saveMediaInPrivateChats"),
            new Rule(NEKO, "SaveMediaInPublicChannels", "b", "saveMediaInPublicChannels"),
            new Rule(NEKO, "SaveMediaInPrivateChannels", "b", "saveMediaInPrivateChannels"),
            new Rule(NEKO, "SaveMediaInPublicGroups", "b", "saveMediaInPublicGroups"),
            new Rule(NEKO, "SaveMediaInPrivateGroups", "b", "saveMediaInPrivateGroups"),
            new Rule(NEKO, "TranslucentDeletedMessages", "b", "translucentDeletedMessages"),
            new Rule(NEKO, "sendReadMessagePackets", "inverse", "ghostReadReceipts"),
            new Rule(NEKO, "sendOnlinePackets", "inverse", "ghostOnline"),
            new Rule(NEKO, "sendUploadProgress", "inverse", "ghostTyping"),
            new Rule(NEKO, "sendRecordingStatus", "inverse", "ghostRecording"),
            new Rule(NEKO, "sendReadStoriesPackets", "inverse", "ghostStories"),
            new Rule(NEKO, "sendOfflinePacketAfterOnline", "b", "ghostOfflineAfterSend"),
            new Rule(NEKO, "markReadAfterSend", "b", "ghostReadAfterSend"),
    };

    private LinkiSettingsBackup() {}

    public static final class Plan {
        private final Map<String, Map<String, Object>> values = new LinkedHashMap<>();

        private void add(String store, String key, Object value) {
            values.computeIfAbsent(store, ignored -> new LinkedHashMap<>()).put(key, value);
        }

        public int size() {
            return values.values().stream().mapToInt(Map::size).sum();
        }
    }

    public static String read(InputStream input) throws IOException {
        final ByteArrayOutputStream content = new ByteArrayOutputStream();
        final byte[] block = new byte[8192];
        int length;
        while ((length = input.read(block)) != -1) {
            if (length > MAX_BYTES - content.size()) throw new IOException("Settings backup too large");
            content.write(block, 0, length);
        }
        return new String(content.toByteArray(), StandardCharsets.UTF_8);
    }

    public static Plan parse(String content) {
        final JsonObject root = JSON.fromJson(content, JsonObject.class);
        if (root == null) return null;
        final JsonElement magic = root.get("magic");
        final boolean legacy = new JsonPrimitive(LEGACY_MAGIC).equals(magic);
        if (!legacy && !new JsonPrimitive(MAGIC).equals(magic)) return null;
        try {
            return parseNamespaces(root, legacy);
        } catch (RuntimeException error) {
            throw new InvalidBackupException(error);
        }
    }

    public static final class InvalidBackupException extends IllegalArgumentException {
        private InvalidBackupException(RuntimeException cause) {
            super("Invalid LinkiGram settings backup", cause);
        }
    }

    private static Plan parseNamespaces(JsonObject root, boolean legacy) {
        final int version = integer(root.get("version"));
        if (version < 1 || version > (legacy ? 4 : 1)) throw new IllegalArgumentException("Unsupported settings version");
        final JsonObject sections = legacy && version == 1 ? new JsonObject() : object(root.get("namespaces"));
        if (legacy && version == 1) sections.add(LINKI, object(root.get("data")));
        final Plan result = new Plan();
        for (Rule rule : RULES) {
            final String sourceStore = legacy && !UPDATER.equals(rule.store) ? LINKI : rule.store;
            final String key = legacy ? rule.legacyKey : rule.key;
            final JsonElement section = sections.get(sourceStore);
            if (section == null) continue;
            JsonElement value = object(section).get(key);
            if (legacy) {
                value = legacyValue(object(section), key, rule.type);
            }
            if (value == null) continue;
            Object decoded = decode(value, rule.type);
            if (legacy && "inverse".equals(rule.type)) decoded = !(Boolean) decoded;
            result.add(rule.store, rule.key, decoded);
        }
        return result;
    }

    private static JsonElement legacyValue(JsonObject section, String key, String type) {
        JsonElement value = tagged(section, key, legacyType(type));
        if ("ghostRecording".equals(key) && value == null) return tagged(section, "ghostTyping", "b");
        if ("ghostStories".equals(key)) {
            JsonElement hidden = tagged(section, "hideStoryViews", "b");
            if (value != null || hidden != null) {
                final boolean ghostStories = enabled(value);
                final boolean hideStoryViews = enabled(hidden);
                return new JsonPrimitive(ghostStories || hideStoryViews);
            }
        }
        if ("ghostReadAfterSend".equals(key) && value != null) {
            final boolean optedIn = enabled(tagged(section, "ghostReadAfterSendOptInV2", "b"));
            final boolean readAfterSend = enabled(value);
            return new JsonPrimitive(optedIn && readAfterSend);
        }
        return value;
    }

    private static boolean enabled(JsonElement value) {
        return value != null && (boolean) decode(value, "b");
    }

    private static String legacyType(String type) {
        return switch (type) {
            case "inverse" -> "b";
            case "mode", "rgb", "downloadSpeed", "themeColor", "themeRadius" -> "i";
            case "language", "order" -> "s";
            default -> type;
        };
    }

    private static JsonElement tagged(JsonObject section, String key, String type) {
        final JsonElement item = section.get(key);
        if (item == null) return null;
        final JsonObject tag = object(item);
        if (!new JsonPrimitive(type).equals(tag.get("t")) || !tag.has("v")) {
            throw new IllegalArgumentException("Invalid preference type");
        }
        return tag.get("v");
    }

    private static JsonObject object(JsonElement value) {
        if (value == null || !value.isJsonObject()) throw new IllegalArgumentException("Invalid settings section");
        return value.getAsJsonObject();
    }

    private static int integer(JsonElement value) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("Expected integer");
        }
        final BigDecimal decimal = value.getAsBigDecimal();
        return decimal.intValueExact();
    }

    private static Object decode(JsonElement value, String type) {
        if ("b".equals(type) || "inverse".equals(type)) {
            if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
                throw new IllegalArgumentException("Expected boolean");
            }
            return value.getAsBoolean();
        }
        if ("rgb".equals(type)) return integer(value) | 0xFF000000;
        if ("themeColor".equals(type)) {
            int color = integer(value);
            return color == 0 ? 0 : color | 0xFF000000;
        }
        if ("themeRadius".equals(type)) {
            int radius = integer(value);
            if (radius < 4 || radius > 32) throw new IllegalArgumentException("Invalid theme radius");
            return radius;
        }
        if ("downloadSpeed".equals(type)) {
            int speed = integer(value);
            if (speed < 0 || speed > 2) throw new IllegalArgumentException("Invalid download speed");
            return speed;
        }
        if ("mode".equals(type)) {
            final int mode = integer(value);
            if (mode < 0 || mode > 3) throw new IllegalArgumentException("Unknown icon palette");
            return mode;
        }
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("Expected string");
        }
        final String text = value.getAsString();
        if ("language".equals(type) && text.matches("[a-z]{2,3}(-[a-z]{2,4})?")) return text;
        if ("order".equals(type) && text.length() <= 64) {
            final JsonArray items = JSON.fromJson(text, JsonArray.class);
            if (items == null || items.size() > 4) throw new IllegalArgumentException("Invalid menu order");
            int slots = 0;
            for (JsonElement entry : items) {
                final int slot = integer(entry);
                if (slot < 1 || slot > 4 || (slots & (1 << slot)) != 0) throw new IllegalArgumentException("Invalid menu slot");
                slots |= 1 << slot;
            }
            return items.toString();
        }
        throw new IllegalArgumentException("Invalid preference value");
    }

    public static synchronized String export(Context context) {
        final JsonObject result = new JsonObject();
        final JsonObject namespaces = new JsonObject();
        result.addProperty("magic", MAGIC);
        result.addProperty("version", 1);
        result.add("namespaces", namespaces);
        Map<String, Map<String, ?>> snapshots = new LinkedHashMap<>();
        for (Rule rule : RULES) {
            Object value = snapshots.computeIfAbsent(rule.store, store -> preferences(context, store).getAll()).get(rule.key);
            if (!(value instanceof Boolean || value instanceof Integer || value instanceof String)) continue;
            try {
                value = decode(JSON.toJsonTree(value), rule.type);
            } catch (IllegalArgumentException | ArithmeticException ignored) {
                continue;
            }
            JsonObject section = namespaces.getAsJsonObject(rule.store);
            if (section == null) {
                section = new JsonObject();
                namespaces.add(rule.store, section);
            }
            section.add(rule.key, JSON.toJsonTree(value));
        }
        return JSON.toJson(result);
    }

    public static synchronized void apply(Context context, Plan plan) throws IOException {
        final Map<String, Map<String, Object>> previous = new LinkedHashMap<>();
        try {
            for (Map.Entry<String, Map<String, Object>> entry : plan.values.entrySet()) {
                final String store = entry.getKey();
                final SharedPreferences preferences = preferences(context, store);
                final Map<String, ?> before = preferences.getAll();
                final Map<String, Object> snapshot = new LinkedHashMap<>();
                final SharedPreferences.Editor editor = preferences.edit();
                for (Map.Entry<String, Object> value : entry.getValue().entrySet()) {
                    snapshot.put(value.getKey(), before.get(value.getKey()));
                    put(editor, value.getKey(), value.getValue());
                }
                previous.put(store, snapshot);
                if (!editor.commit()) throw new IOException("Could not save settings");
            }
        } catch (IOException | RuntimeException error) {
            for (Map.Entry<String, Map<String, Object>> entry : previous.entrySet()) {
                try {
                    final SharedPreferences.Editor editor = preferences(context, entry.getKey()).edit();
                    for (Map.Entry<String, Object> value : entry.getValue().entrySet()) {
                        put(editor, value.getKey(), value.getValue());
                    }
                    if (!editor.commit()) error.addSuppressed(new IOException("Could not restore previous settings"));
                } catch (RuntimeException rollbackError) {
                    error.addSuppressed(rollbackError);
                }
            }
            throw error;
        }
    }

    private static SharedPreferences preferences(Context context, String store) {
        return context.getSharedPreferences(store, Context.MODE_PRIVATE);
    }

    @SuppressWarnings("unchecked")
    private static void put(SharedPreferences.Editor editor, String key, Object value) {
        if (value == null) editor.remove(key);
        else if (value instanceof Boolean item) editor.putBoolean(key, item);
        else if (value instanceof Integer item) editor.putInt(key, item);
        else if (value instanceof Long item) editor.putLong(key, item);
        else if (value instanceof Float item) editor.putFloat(key, item);
        else if (value instanceof String item) editor.putString(key, item);
        else if (value instanceof Set<?>) editor.putStringSet(key, (Set<String>) value);
    }
}
