package org.telegram.ui;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.R;

public class LauncherIconController {
    private static final String[] RETIRED_ICON_ALIASES = {
            "BlueprintIcon", "RedIcon", "NyaIcon", "AyuIcon", "QuackIcon",
            "GoIcon", "HandIcon", "MonoIcon", "NothingIcon", "PlusIcon"
    };

    public static synchronized void tryFixLauncherIconIfNeeded() {
        Context context = ApplicationLoader.applicationContext;
        for (LauncherIcon icon : LauncherIcon.values()) {
            if (isEnabled(icon)) {
                disableRetiredIcons(context);
                return;
            }
        }
        setIcon(LauncherIcon.DEFAULT);
    }

    private static int getEnabledState(LauncherIcon icon) {
        Context context = ApplicationLoader.applicationContext;
        return context.getPackageManager().getComponentEnabledSetting(icon.getComponentName(context));
    }

    public static boolean isEnabled(LauncherIcon icon) {
        int state = getEnabledState(icon);
        return state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                || state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && icon == LauncherIcon.DEFAULT;
    }

    public static LauncherIcon current() {
        for (LauncherIcon icon : LauncherIcon.values()) {
            if (getEnabledState(icon) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                return icon;
            }
        }
        return LauncherIcon.DEFAULT;
    }

    public static synchronized void setIcon(LauncherIcon icon) {
        Context context = ApplicationLoader.applicationContext;
        PackageManager manager = context.getPackageManager();
        manager.setComponentEnabledSetting(icon.getComponentName(context),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
        for (LauncherIcon other : LauncherIcon.values()) {
            if (other != icon && isEnabled(other)) {
                manager.setComponentEnabledSetting(other.getComponentName(context),
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
            }
        }
        disableRetiredIcons(context);
    }

    private static void disableRetiredIcons(Context context) {
        PackageManager manager = context.getPackageManager();
        for (String alias : RETIRED_ICON_ALIASES) {
            ComponentName name = new ComponentName(context.getPackageName(), "org.telegram.messenger." + alias);
            if (manager.getComponentEnabledSetting(name) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                manager.setComponentEnabledSetting(name, PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP);
            }
        }
    }

    public enum LauncherIcon {
        DEFAULT("DefaultIcon", R.drawable.linkigram_icon_background,
                R.mipmap.linkigram_icon_foreground, R.string.AppName),
        GRAPHITE("LinkiGraphiteIcon", R.drawable.linki_icon_graphite_background,
                R.drawable.linki_icon_graphite_foreground, R.string.LinkiIconGraphite),
        PRISM("LinkiPrismIcon", R.drawable.linki_icon_prism_background,
                R.drawable.linki_icon_prism_foreground, R.string.LinkiIconPrism),
        SIGNAL("LinkiSignalIcon", R.drawable.linki_icon_signal_background,
                R.drawable.linki_icon_signal_foreground, R.string.LinkiIconSignal),
        PORCELAIN("LinkiPorcelainIcon", R.drawable.linki_icon_porcelain_background,
                R.drawable.linki_icon_porcelain_foreground, R.string.LinkiIconPorcelain),
        TELEGRAM("TelegramIcon", R.drawable.icon_background_sa, R.mipmap.icon_foreground_sa, R.string.AppIconTelegramOriginal),
        VINTAGE("VintageIcon", R.drawable.icon_6_background_sa, R.mipmap.icon_6_foreground_sa, R.string.AppIconVintage),
        AQUA("AquaIcon", R.drawable.icon_4_background_sa, R.mipmap.icon_foreground_sa, R.string.AppIconAqua),
        PREMIUM("PremiumIcon", R.drawable.icon_3_background_sa, R.mipmap.icon_3_foreground_sa, R.string.AppIconPremium),
        TURBO("TurboIcon", R.drawable.icon_5_background_sa, R.mipmap.icon_5_foreground_sa, R.string.AppIconTurbo),
        NOX("NoxIcon", R.mipmap.icon_2_background_sa, R.mipmap.linkigram_icon_foreground, R.string.AppIconNox),

        LG_AURORA("LinkiAuroraIcon", R.drawable.icon_lg_aurora_bg, R.mipmap.linkigram_icon_foreground, R.string.NM_AppIcon_Aurora),
        LG_SUNSET("LinkiSunsetIcon", R.drawable.icon_lg_sunset_bg, R.mipmap.linkigram_icon_foreground, R.string.NM_AppIcon_Sunset),
        LG_MINT("LinkiMintIcon", R.drawable.icon_lg_mint_bg, R.mipmap.linkigram_icon_foreground, R.string.NM_AppIcon_Mint),
        LG_NEON("LinkiNeonIcon", R.drawable.icon_lg_neon_bg, R.mipmap.linkigram_icon_foreground, R.string.NM_AppIcon_Neon),
        LG_GOLD("LinkiGoldIcon", R.drawable.icon_lg_gold_bg, R.mipmap.linkigram_icon_foreground, R.string.NM_AppIcon_Gold),
        LG_MIDNIGHT("LinkiMidnightIcon", R.drawable.icon_lg_midnight_bg, R.mipmap.linkigram_icon_foreground, R.string.NM_AppIcon_Midnight),


        CUSTOM_01("CustomIcon01", R.drawable.icon_custom_bg_01, R.mipmap.linkigram_icon_foreground, 0, 0xFFE53935),
        CUSTOM_02("CustomIcon02", R.drawable.icon_custom_bg_02, R.mipmap.linkigram_icon_foreground, 0, 0xFFFB8C00),
        CUSTOM_03("CustomIcon03", R.drawable.icon_custom_bg_03, R.mipmap.linkigram_icon_foreground, 0, 0xFFFDD835),
        CUSTOM_04("CustomIcon04", R.drawable.icon_custom_bg_04, R.mipmap.linkigram_icon_foreground, 0, 0xFF43A047),
        CUSTOM_05("CustomIcon05", R.drawable.icon_custom_bg_05, R.mipmap.linkigram_icon_foreground, 0, 0xFF00ACC1),
        CUSTOM_06("CustomIcon06", R.drawable.icon_custom_bg_06, R.mipmap.linkigram_icon_foreground, 0, 0xFF1E88E5),
        CUSTOM_07("CustomIcon07", R.drawable.icon_custom_bg_07, R.mipmap.linkigram_icon_foreground, 0, 0xFF3949AB),
        CUSTOM_08("CustomIcon08", R.drawable.icon_custom_bg_08, R.mipmap.linkigram_icon_foreground, 0, 0xFF8E24AA),
        CUSTOM_09("CustomIcon09", R.drawable.icon_custom_bg_09, R.mipmap.linkigram_icon_foreground, 0, 0xFFD81B60),
        CUSTOM_10("CustomIcon10", R.drawable.icon_custom_bg_10, R.mipmap.linkigram_icon_foreground, 0, 0xFF6D4C41),
        CUSTOM_11("CustomIcon11", R.drawable.icon_custom_bg_11, R.mipmap.linkigram_icon_foreground, 0, 0xFF546E7A),
        CUSTOM_12("CustomIcon12", R.drawable.icon_custom_bg_12, R.mipmap.linkigram_icon_foreground, 0, 0xFF00897B),
        CUSTOM_13("CustomIcon13", R.drawable.icon_custom_bg_13, R.mipmap.linkigram_icon_foreground, 0, 0xFFF4511E),
        CUSTOM_14("CustomIcon14", R.drawable.icon_custom_bg_14, R.mipmap.linkigram_icon_foreground, 0, 0xFFC0CA33),
        CUSTOM_15("CustomIcon15", R.drawable.icon_custom_bg_15, R.mipmap.linkigram_icon_foreground, 0, 0xFF5E35B1),
        CUSTOM_16("CustomIcon16", R.drawable.icon_custom_bg_16, R.mipmap.linkigram_icon_foreground, 0, 0xFF455A64);

        public final String key;
        public final int background;
        public final int foreground;
        public final int title;
        public final boolean premium;
        public final int colorArgb;

        private ComponentName componentName;

        public ComponentName getComponentName(Context ctx) {
            if (componentName == null) {
                componentName = new ComponentName(ctx.getPackageName(), "org.telegram.messenger." + key);
            }
            return componentName;
        }

        LauncherIcon(String key, int background, int foreground, int title) {
            this(key, background, foreground, title, false);
        }

        LauncherIcon(String key, int background, int foreground, int title, boolean premium) {
            this.key = key;
            this.background = background;
            this.foreground = foreground;
            this.title = title;
            this.premium = premium;
            this.colorArgb = 0;
        }

        LauncherIcon(String key, int background, int foreground, int title, int colorArgb) {
            this.key = key;
            this.background = background;
            this.foreground = foreground;
            this.title = title;
            this.premium = false;
            this.colorArgb = colorArgb;
        }

        public String customColorLabel() {
            return String.format(java.util.Locale.ROOT, "#%06X", colorArgb & 0xFFFFFF);
        }

        public boolean isFeatured() {
            return switch (this) {
                case DEFAULT, GRAPHITE, PRISM, SIGNAL, PORCELAIN, NOX, LG_AURORA, LG_MIDNIGHT -> true;
                default -> false;
            };
        }

        public static LauncherIcon nearestCustom(int rgb) {
            LauncherIcon best = null;
            int bestDistance = Integer.MAX_VALUE;
            for (LauncherIcon icon : values()) {
                if (icon.colorArgb == 0) continue;
                int red = ((rgb >> 16) & 255) - ((icon.colorArgb >> 16) & 255);
                int green = ((rgb >> 8) & 255) - ((icon.colorArgb >> 8) & 255);
                int blue = (rgb & 255) - (icon.colorArgb & 255);
                int distance = 2 * red * red + 4 * green * green + blue * blue;
                if (distance < bestDistance) {
                    best = icon;
                    bestDistance = distance;
                }
            }
            return best;
        }

    }
}
