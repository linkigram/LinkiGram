package app.exteraless.backup;

import android.content.Context;
import android.content.SharedPreferences;
import com.google.gson.*;
import java.util.*;

final class SyncSettings {
    private record Field(String group, String store, String key, String type) {}
    private static final List<Field> fields = new ArrayList<>();
    static {
        for (var rule : LinkiSettingsBackup.RULES) {
            String key = rule.key();
            String group = key.matches("settingsIcon.*|linkigramYou.*|colorOs.*|margy_monet|drawSnowEverywhere|holidayStyleEnabled")
                    ? "appearance" : key.matches("Save.*|EnableSave.*|TranslucentDeletedMessages") ? "ghost" : "preferences";
            fields.add(new Field(group, rule.store(), key, rule.type()));
        }
        add("ghost", "account", "linkiPresenceMode:0:2 linkiHideTyping linkiHideReads linkiHideStories");
        add("ghost", "nkmrcfg", "LinkiArchiveIncoming");
        add("appearance", "nkmrcfg", "LinkiGlassTransparency:0:100 OEAppearanceGlassMessageMenu OEAppearanceGlassOutlineStyle:0:2 OEAppearanceIosNavigationBarStyle OEAppearanceProfileMusicCard");
        add("motion", "linkimotion", "ENABLE:0:1 PROFILE:0:3 SPEED:50:180 FORCE:180:950 DAMP:60:98 STRETCH:0:160 SHAPE:0:13 MODE:0:4 PERIOD:3:30");
        for (String key : "NAV SHARED PLAYER GLASS MICRO ADAPT SYSTEM MASK REVERSE PHOTO LIST CHAT PERSONAL".split(" "))
            add("motion", "linkimotion", key + ":0:1");
        add("motion", "nkmrcfg", "LinkiMotionEnabled LinkiMotionWifi LinkiMotionSavePower LinkiMotionSource:0:2 LinkiMotionQuality:0:2 LinkiMotionLimit:1:1024");
        add("player", "nkmrcfg", "OEAppearanceMd3Player OEAppearanceMd3MiniPlayer OEPlayerLrclibAllowed");
        for (String key : ("CoverStyle:0:3 CoverSize:60:100 CoverRadius:0:48 DiscSpin CoverSwipe TitleAlign:0:1 TitleSize:0:2 TitleAbove Order:blocks "
                + "ShowActions ShowModes ShowLike ShowSource Wavy ControlsSize:0:2 ActionsStyle:0:1 Colors:0:1 Background:0:2 CoverExtend "
                + "MiniCover:0:2 MiniShape:0:2 MiniProgress:0:3 MiniColors:0:1 MiniCompact MiniArtist MiniPrevious MiniNext MiniClose MiniTop").split(" "))
            add("player", "nkmrcfg", "OEPlayer" + key);
    }

    private static void add(String group, String store, String spec) {
        for (String value : spec.split(" ")) {
            String[] parts = value.split(":", 2);
            fields.add(new Field(group, store, parts[0], parts.length == 1 ? "b" : parts[1]));
        }
    }

    static boolean allowed(String store, String key) {
        for (Field f : fields) if (f.store.equals(store) && f.key.equals(key)) return true;
        return false;
    }

    private static Object decode(Field field, JsonElement value) {
        if (field.type.equals("blocks")) {
            if (value.getAsJsonPrimitive().isString() && value.getAsString().matches("|0,1,2|0,2,1|1,0,2|1,2,0|2,0,1|2,1,0"))
                return value.getAsString();
            throw new IllegalArgumentException();
        }
        if (!field.type.contains(":")) return LinkiSettingsBackup.decode(value, field.type);
        String[] limits = field.type.split(":");
        int number = LinkiSettingsBackup.integer(value);
        if (number < Integer.parseInt(limits[0]) || number > Integer.parseInt(limits[1])) throw new IllegalArgumentException();
        return number;
    }

    static Map<String, JsonObject> snapshot(Context context, String account, Set<String> selected) {
        Map<String, JsonObject> groups = new TreeMap<>();
        Map<String, Map<String, ?>> stores = new HashMap<>();
        Gson gson = new Gson();
        for (Field f : fields) {
            if (!selected.contains(f.group)) continue;
            JsonObject group = groups.computeIfAbsent(f.group, ignored -> new JsonObject());
            Object raw;
            if (f.store.equals("account")) {
                SharedPreferences prefs = context.getSharedPreferences(account, 0);
                if (f.type.equals("b")) raw = prefs.getBoolean(f.key, false);
                else raw = prefs.getInt(f.key, 0);
            } else {
                raw = stores.computeIfAbsent(f.store, k -> context.getSharedPreferences(k, 0).getAll()).get(f.key);
            }
            if (raw == null) continue;
            // Legacy stores can contain obsolete types and out-of-range values.
            // Skip just that local field. Imported fields are still strictly validated in plan().
            if (!(raw instanceof Boolean || raw instanceof Integer || raw instanceof String)) continue;
            JsonElement encoded;
            try {
                encoded = gson.toJsonTree(decode(f, gson.toJsonTree(raw)));
            } catch (IllegalArgumentException | ArithmeticException | JsonParseException | IllegalStateException invalid) {
                continue;
            }
            if (!group.has(f.store)) group.add(f.store, new JsonObject());
            group.getAsJsonObject(f.store).add(f.key, encoded);
        }
        return groups;
    }

    static LinkiSettingsBackup.Plan plan(Map<String, JsonObject> groups, String account, Set<String> selected) {
        var plan = new LinkiSettingsBackup.Plan();
        for (Field f : fields) {
            JsonObject group = groups.get(f.group);
            if (group == null || !group.has(f.store)) continue;
            JsonElement value = group.getAsJsonObject(f.store).get(f.key);
            if (value == null) continue;
            Object decoded = decode(f, value);
            if (selected.contains(f.group)) plan.add(f.store.equals("account") ? account : f.store, f.key, decoded);
        }
        return plan;
    }
}
