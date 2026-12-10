package app.exteraless.plugins;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.Strictness;

import org.telegram.messenger.FileLog;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.regex.Pattern;

final class LinkiGramPluginSettingsMigration {
    private static final String IMPORT_DONE = "linkiGramPluginSettingsImported";
    private static final String LEGACY_SETTINGS_FILE = "plugin_settings.json";
    private static final int MAX_FILE_BYTES = 4 * 1024 * 1024;
    private static final Gson JSON = new GsonBuilder().setStrictness(Strictness.STRICT).create();

    private LinkiGramPluginSettingsMigration() {}

    static void importOnce(Context context, File directory, SharedPreferences enginePrefs, Pattern pluginId) {
        if (enginePrefs.getBoolean(IMPORT_DONE, false)) {
            return;
        }
        importDisabledStates(context, enginePrefs, pluginId);
        try {
            File file = new File(directory.getCanonicalFile(), LEGACY_SETTINGS_FILE);
            if (file.exists()) {
                if (!file.equals(file.getCanonicalFile()) || !file.isFile()) {
                    throw new IOException("Invalid legacy plugin settings path");
                }
                JsonObject legacy = JSON.fromJson(readFile(file), JsonObject.class);
                if (legacy == null) {
                    throw new IOException("Missing legacy plugin settings object");
                }
                for (Map.Entry<String, JsonElement> entry : legacy.entrySet()) {
                    String id = entry.getKey();
                    if (!pluginId.matcher(id).matches() || !entry.getValue().isJsonObject()) {
                        continue;
                    }
                    SharedPreferences destination = context.getSharedPreferences(
                            PluginsConstants.SETTINGS_PREFS_PREFIX + id, Context.MODE_PRIVATE);
                    SharedPreferences.Editor editor = destination.edit();
                    for (Map.Entry<String, JsonElement> setting : entry.getValue().getAsJsonObject().entrySet()) {
                        if (!destination.contains(setting.getKey())) {
                            editor.putString(setting.getKey(), setting.getValue().toString());
                        }
                    }
                    if (!editor.commit()) {
                        throw new IOException("Unable to save migrated plugin settings");
                    }
                }
            }

            if (!enginePrefs.edit().putBoolean(IMPORT_DONE, true).commit()) {
                FileLog.w("Unable to record LinkiGram plugin settings migration");
            }
        } catch (IOException | JsonParseException e) {
            FileLog.w("Unable to migrate LinkiGram plugin settings");
        }
    }

    private static void importDisabledStates(Context context, SharedPreferences enginePrefs, Pattern pluginId) {
        final String marker = "linkiGramPluginDisabledStatesImported";
        if (enginePrefs.getBoolean(marker, false)) {
            return;
        }
        // Preserve explicit disables even when the legacy settings file cannot be parsed.
        SharedPreferences.Editor editor = enginePrefs.edit();
        String prefix = PluginsConstants.KEY_PLUGIN_ENABLED_PREFIX;
        SharedPreferences oldEngine = context.getSharedPreferences("plugin_settings", Context.MODE_PRIVATE);
        for (Map.Entry<String, ?> entry : oldEngine.getAll().entrySet()) {
            String key = entry.getKey();
            if (key.startsWith(prefix) && Boolean.FALSE.equals(entry.getValue())
                    && pluginId.matcher(key.substring(prefix.length())).matches()
                    && !enginePrefs.contains(key)) {
                editor.putBoolean(key, false);
            }
        }
        if (!editor.putBoolean(marker, true).commit()) {
            FileLog.w("Unable to record LinkiGram disabled plugin migration");
        }
    }

    private static String readFile(File file) throws IOException {
        try (FileInputStream input = new FileInputStream(file);
                ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (count > MAX_FILE_BYTES - output.size()) {
                    throw new IOException("Legacy plugin settings exceed size limit");
                }
                output.write(buffer, 0, count);
            }
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
