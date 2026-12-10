package app.nimarkogram.messenger.local;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.UserConfig;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Device-local order, scoped to a Telegram account and backend. */
public final class LocalChatPins {
    private static final String KEY_PREFIX = "linki_local_pins_";
    private static final Order EMPTY = new Order(null, Collections.emptyMap());
    private static final Order[] orders = new Order[UserConfig.MAX_ACCOUNT_COUNT];

    private LocalChatPins() {
    }

    private static SharedPreferences preferences() {
        return ApplicationLoader.applicationContext.getSharedPreferences("mainconfig", Context.MODE_PRIVATE);
    }

    public static final class Order {
        private final String scope;
        private final Map<Long, Long> ranks;

        private Order(String scope, Map<Long, Long> ranks) {
            this.scope = scope;
            this.ranks = ranks;
        }

        public boolean contains(long dialogId) {
            return ranks.containsKey(dialogId);
        }

        public int compare(long first, long second) {
            if (ranks.isEmpty()) return 0;
            return Long.compare(ranks.getOrDefault(second, 0L), ranks.getOrDefault(first, 0L));
        }
    }

    public static synchronized Order order(int account) {
        String scope = LocalAccountSettings.scope(account);
        if (scope == null) return EMPTY;
        Order current = orders[account];
        if (current != null && scope.equals(current.scope)) return current;
        for (Order cached : orders) {
            if (cached != null && scope.equals(cached.scope)) {
                orders[account] = cached;
                return cached;
            }
        }

        Map<Long, Long> ranks = new LinkedHashMap<>();
        try {
            JSONArray ids = new JSONArray(preferences().getString(KEY_PREFIX + scope, "[]"));
            for (int i = 0; i < ids.length(); i++) {
                Object stored = ids.opt(i);
                if (!(stored instanceof String || stored instanceof Long || stored instanceof Integer)) continue;
                try {
                    long id = Long.parseLong(stored.toString());
                    if (id != 0 && !ranks.containsKey(id)) {
                        ranks.put(id, (long) ranks.size() + 1);
                    }
                } catch (NumberFormatException ignored) {
                    // Ignore a malformed entry while retaining the other pins.
                }
            }
        } catch (JSONException | ClassCastException e) {
            FileLog.e("Cannot read local chat pins");
        }
        Order loaded = new Order(scope, ranks);
        orders[account] = loaded;
        return loaded;
    }

    public static synchronized boolean setPinned(int account, Collection<Long> dialogIds, boolean pinned) {
        Order current = order(account);
        if (current == EMPTY || dialogIds.isEmpty()) return false;
        Map<Long, Long> ranks = new LinkedHashMap<>(current.ranks);
        boolean changed = false;
        long lastRank = 0;
        if (pinned) {
            for (long rank : ranks.values()) lastRank = rank;
        }
        for (long id : dialogIds) {
            if (id == 0) continue;
            if (pinned) {
                if (!ranks.containsKey(id)) {
                    ranks.put(id, ++lastRank);
                    changed = true;
                }
            } else {
                changed |= ranks.remove(id) != null;
            }
        }
        if (!changed) return false;

        JSONArray ids = new JSONArray();
        for (long id : ranks.keySet()) ids.put(Long.toString(id));
        preferences().edit().putString(KEY_PREFIX + current.scope, ids.toString()).apply();
        Order updated = new Order(current.scope, ranks);
        for (int i = 0; i < orders.length; i++) {
            if (orders[i] == current) orders[i] = updated;
        }
        return true;
    }
}
