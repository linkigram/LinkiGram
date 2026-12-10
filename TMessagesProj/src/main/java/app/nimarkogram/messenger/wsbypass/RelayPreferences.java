package app.nimarkogram.messenger.wsbypass;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.UserConfig;

import java.util.UUID;

public final class RelayPreferences {
    private RelayPreferences() {}

    private static SharedPreferences configuration() {
        return ApplicationLoader.applicationContext.getSharedPreferences("nimarkoconfig", Context.MODE_PRIVATE);
    }

    public static synchronized String ensureWsInstallId() {
        SharedPreferences preferences = configuration();
        String id = preferences.getString("wsInstallId", "");
        if (id.isEmpty()) {
            id = UUID.randomUUID().toString().replace("-", "");
            preferences.edit().putString("wsInstallId", id).apply();
        }
        return id;
    }

    private static synchronized String loadToken(String key, long uid) {
        SharedPreferences preferences = configuration();
        String scoped = key + "_" + uid;
        long selected = UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
        if (uid != 0 && uid == selected && !preferences.contains(scoped) && preferences.contains(key)) {
            String token = preferences.getString(key, "");
            preferences.edit().putString(scoped, token).remove(key).apply();
            return token;
        }
        return preferences.getString(scoped, "");
    }

    public static String getWsRelayTokenForUid(long uid) {
        return loadToken("wsRelayAuthToken", uid);
    }

    public static void setWsRelayTokenForUid(long uid, String token) {
        configuration().edit().putString("wsRelayAuthToken_" + uid, token == null ? "" : token).apply();
    }

    public static String getVoipRelayTokenForUid(long uid) {
        return loadToken("voipRelayAuthToken", uid);
    }

    public static void setVoipRelayTokenForUid(long uid, String token) {
        configuration().edit().putString("voipRelayAuthToken_" + uid, token == null ? "" : token).apply();
    }

    private static String accessKey(int account, long uid) {
        return "auth_token_account_" + account + "_uid_" + uid;
    }

    public static String getAuthToken(int account, long uid) {
        if (uid == 0) {
            return "";
        }
        String key = accessKey(account, uid);
        SharedPreferences configuration = NimarkoWsBypassConfig.prefs();
        if (configuration.contains(key)) {
            return configuration.getString(key, "");
        }
        // Earlier versions stored relay access under the same account-scoped key.
        SharedPreferences legacy = ApplicationLoader.applicationContext
                .getSharedPreferences("nimarko_banners", Context.MODE_PRIVATE);
        return legacy.getString(key, "");
    }

    public static void setAuthToken(int account, long uid, String token) {
        if (uid != 0) {
            NimarkoWsBypassConfig.editor().putString(accessKey(account, uid), token == null ? "" : token).apply();
        }
    }
}
