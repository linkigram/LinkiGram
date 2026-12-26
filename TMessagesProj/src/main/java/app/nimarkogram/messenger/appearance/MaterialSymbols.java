package app.nimarkogram.messenger.appearance;

import android.util.SparseIntArray;

import org.telegram.messenger.R;

/** Rounded variants of common commands. Animated and branded drawables keep their original resources. */
public final class MaterialSymbols {
    private static final SparseIntArray ICONS = new SparseIntArray();

    static {
        ICONS.put(R.drawable.ic_ab_back, R.drawable.you_arrow_back);
        ICONS.put(R.drawable.ic_ab_other, R.drawable.you_more_vert);
        ICONS.put(R.drawable.msg_add, R.drawable.you_add);
        ICONS.put(R.drawable.msg_addcontact, R.drawable.you_person_add);
        ICONS.put(R.drawable.msg_archive, R.drawable.you_archive);
        ICONS.put(R.drawable.msg_arrowright, R.drawable.you_chevron_right);
        ICONS.put(R.drawable.msg_block, R.drawable.you_block);
        ICONS.put(R.drawable.msg_calendar, R.drawable.you_calendar_month);
        ICONS.put(R.drawable.msg_calls, R.drawable.you_call);
        ICONS.put(R.drawable.msg_camera, R.drawable.you_photo_camera);
        ICONS.put(R.drawable.msg_close, R.drawable.you_close);
        ICONS.put(R.drawable.msg_contacts, R.drawable.you_contacts);
        ICONS.put(R.drawable.msg_copy, R.drawable.you_content_copy);
        ICONS.put(R.drawable.msg_delete, R.drawable.you_delete);
        ICONS.put(R.drawable.msg_discussion, R.drawable.you_forum);
        ICONS.put(R.drawable.msg_download, R.drawable.you_download);
        ICONS.put(R.drawable.msg_edit, R.drawable.you_edit);
        ICONS.put(R.drawable.msg_fave, R.drawable.you_favorite);
        ICONS.put(R.drawable.msg_gallery, R.drawable.you_photo_library);
        ICONS.put(R.drawable.msg_groups, R.drawable.you_group);
        ICONS.put(R.drawable.msg_help, R.drawable.you_help);
        ICONS.put(R.drawable.msg_info, R.drawable.you_info);
        ICONS.put(R.drawable.msg_leave, R.drawable.you_logout);
        ICONS.put(R.drawable.msg_link2, R.drawable.you_link);
        ICONS.put(R.drawable.msg_location, R.drawable.you_location_on);
        ICONS.put(R.drawable.msg_media, R.drawable.you_photo_library);
        ICONS.put(R.drawable.msg_mute, R.drawable.you_notifications_off);
        ICONS.put(R.drawable.msg_notifications, R.drawable.you_notifications);
        ICONS.put(R.drawable.msg_openin, R.drawable.you_open_in_new);
        ICONS.put(R.drawable.msg_pin, R.drawable.you_keep);
        ICONS.put(R.drawable.msg_plugins, R.drawable.you_extension);
        ICONS.put(R.drawable.msg_report, R.drawable.you_flag);
        ICONS.put(R.drawable.msg_retry, R.drawable.you_restart_alt);
        ICONS.put(R.drawable.msg_saved, R.drawable.you_bookmark);
        ICONS.put(R.drawable.msg_search, R.drawable.you_search);
        ICONS.put(R.drawable.msg_search_solar, R.drawable.you_search);
        ICONS.put(R.drawable.msg_send, R.drawable.you_send);
        ICONS.put(R.drawable.msg_settings, R.drawable.you_settings);
        ICONS.put(R.drawable.msg_settings_old, R.drawable.you_settings);
        ICONS.put(R.drawable.msg_share, R.drawable.you_share);
        ICONS.put(R.drawable.msg_shareout, R.drawable.you_backup);
        ICONS.put(R.drawable.msg_theme, R.drawable.you_palette);
        ICONS.put(R.drawable.msg_video, R.drawable.you_videocam);
        ICONS.put(R.drawable.outline_header_qr_24, R.drawable.you_qr_code_scanner);
        ICONS.put(R.drawable.outline_header_search, R.drawable.you_search);
        ICONS.put(R.drawable.proxy_on_solar, R.drawable.you_vpn_lock);
        ICONS.put(R.drawable.settings_account, R.drawable.you_account_circle);
        ICONS.put(R.drawable.settings_ask, R.drawable.you_help);
        ICONS.put(R.drawable.settings_business, R.drawable.you_business_center);
        ICONS.put(R.drawable.settings_chat, R.drawable.you_chat);
        ICONS.put(R.drawable.settings_data, R.drawable.you_database);
        ICONS.put(R.drawable.settings_devices, R.drawable.you_devices);
        ICONS.put(R.drawable.settings_faq, R.drawable.you_quiz);
        ICONS.put(R.drawable.settings_features, R.drawable.you_tips_and_updates);
        ICONS.put(R.drawable.settings_folders, R.drawable.you_folder);
        ICONS.put(R.drawable.settings_gift, R.drawable.you_featured_seasonal_and_gifts);
        ICONS.put(R.drawable.settings_language, R.drawable.you_language);
        ICONS.put(R.drawable.settings_policy, R.drawable.you_policy);
        ICONS.put(R.drawable.settings_power, R.drawable.you_battery_saver);
        ICONS.put(R.drawable.settings_premium, R.drawable.you_workspace_premium);
        ICONS.put(R.drawable.settings_privacy, R.drawable.you_lock);
        ICONS.put(R.drawable.settings_sounds, R.drawable.you_notifications);
        ICONS.put(R.drawable.settings_stars, R.drawable.you_stars);
        ICONS.put(R.drawable.settings_wallet, R.drawable.you_account_balance_wallet);
        ICONS.put(R.drawable.settings_wallet_dark, R.drawable.you_account_balance_wallet);
    }

    private MaterialSymbols() {}

    public static int resolve(int icon) {
        return MaterialYou.enabled() ? ICONS.get(icon, icon) : icon;
    }
}
