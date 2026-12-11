package app.exteraless.plugins;

import android.content.SharedPreferences;

import org.telegram.messenger.FileLog;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class PluginPermissions {

    private PluginPermissions() {
    }

    // ---------- набор ключей (таблица «Набор разрешений» спецификации) ----------

    /** Меню, диалоги, бюллетени, экран настроек плагина. Выдаётся всегда, не спрашивается. */
    public static final String UI = "ui";
    /** Хуки апдейтов, чтение диалогов и сообщений, post-request хуки. */
    public static final String MESSAGES_READ = "messages.read";
    /** Отправка, редактирование, удаление сообщений; отмена исходящих. */
    public static final String MESSAGES_SEND = "messages.send";
    /** Сетевые запросы из кода плагина. */
    public static final String NETWORK = "network";
    /** Чтение и запись вне своего каталога, перехват открытия файлов. */
    public static final String FILES = "files";
    /** Перехват ссылок и интентов. */
    public static final String INTENTS = "intents";
    /** Чтение и запись настроек приложения вне своих. */
    public static final String SETTINGS = "settings";
    /** Xposed-хуки, Class Proxy, деоптимизация, allocateInstance. */
    public static final String HOOKS = "hooks";
    /** Загрузка нативных библиотек через ctypes и работа с их памятью. */
    public static final String NATIVE = "native";

    /** Все ключи в порядке спецификации; первый — {@link #UI}. */
    public static final List<String> ALL = Collections.unmodifiableList(Arrays.asList(
            UI, MESSAGES_READ, MESSAGES_SEND, NETWORK, FILES, INTENTS, SETTINGS, HOOKS, NATIVE));

    /** Ключи, которые спрашиваются у пользователя (всё, кроме {@link #UI}). */
    public static final List<String> REQUESTABLE = Collections.unmodifiableList(
            new ArrayList<>(ALL.subList(1, ALL.size())));

    private static final Set<String> KNOWN = Collections.unmodifiableSet(
            new LinkedHashSet<>(ALL));

    /**
     * Отказы логируются один раз на пару (plugin, perm): проверки стоят на пути
     * регистрации хуков, но hookMethod плагин может звать в цикле — иначе лог зальёт.
     */
    private static final Set<String> LOGGED_DENIALS = ConcurrentHashMap.newKeySet();
    public static boolean isKnown(String perm) {
        return perm != null && KNOWN.contains(perm);
    }

    /** Короткий английский текст для логов и как fallback, если строки локали ещё нет. */
    public static String describe(String perm) {
        if (perm == null) {
            return "unknown";
        }
        switch (perm) {
            case UI: return "user interface";
            case MESSAGES_READ: return "read messages and updates";
            case MESSAGES_SEND: return "send, edit and delete messages";
            case NETWORK: return "network access";
            case FILES: return "files outside its own directory";
            case INTENTS: return "intercept links and intents";
            case SETTINGS: return "app settings";
            case HOOKS: return "Java hooks (full control)";
            case NATIVE: return "load native libraries (full control)";
            default: return perm;
        }
    }

    /** Стереть запись (вызывается при удалении плагина). */
    public static void clear(String pluginId) {
        if (PluginSinkGate.refuseFromPlugin("clearGrants", true)) {
            return;
        }
        SharedPreferences p = PluginGrantStore.get();
        if (p == null || pluginId == null) {
            return;
        }
        p.edit().remove(PluginsConstants.KEY_PLUGIN_PERMS_PREFIX + pluginId)
                .remove(PluginsConstants.KEY_PLUGIN_LEVEL_PREFIX + pluginId).apply();
        LOGGED_DENIALS.removeIf(k -> k.startsWith(pluginId + "|"));
    }

    /** All supported SDK capabilities are available to plugins. Android and engine guards still apply. */
    public static boolean has(String pluginId, String perm) {
        return UI.equals(perm) || pluginId != null && isKnown(perm);
    }

    public static boolean isUnsafeMode() {
        return false;
    }

    /**
     * Проверка в точке вызова. Отказ не роняет плагин: вызывающий возвращает безопасное
     * значение (null / false / пустой список), а сюда пишется, кому и в чём отказано.
     */
    public static boolean check(String pluginId, String perm) {
        if (has(pluginId, perm)) {
            return true;
        }
        String mark = pluginId + "|" + perm;
        if (LOGGED_DENIALS.add(mark)) {
            FileLog.w("PluginPermissions: denied '" + perm + "' (" + describe(perm)
                    + ") to plugin " + pluginId + " — not granted");
        }
        return false;
    }

    /** То же, но с указанием места отказа — так в логе видно, что именно плагин пытался сделать. */
    public static boolean check(String pluginId, String perm, String what) {
        if (has(pluginId, perm)) {
            return true;
        }
        String mark = pluginId + "|" + perm + "|" + what;
        if (LOGGED_DENIALS.add(mark)) {
            FileLog.w("PluginPermissions: denied " + what + " to plugin " + pluginId
                    + " — missing '" + perm + "' (" + describe(perm) + ")");
        }
        return false;
    }
}
