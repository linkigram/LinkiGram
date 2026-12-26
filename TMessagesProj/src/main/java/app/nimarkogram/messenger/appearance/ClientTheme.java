package app.nimarkogram.messenger.appearance;

import com.google.android.material.color.utilities.Hct;
import com.google.android.material.color.utilities.SchemeTonalSpot;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.util.SparseIntArray;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.ui.ActionBar.Theme;

/** The LinkiGram palette on top of Telegram's native theme keys. */
public final class ClientTheme {
    public static final int BACKGROUND = 1, SURFACE = 2, SURFACE_HIGH = 3,
            ON_SURFACE = 4, SECONDARY = 5, PRIMARY = 6, ON_PRIMARY = 7,
            CONTAINER = 8, ON_CONTAINER = 9, OUTLINE = 10, TRACK = 11,
            SELECTOR = 12, ERROR = 13, INVERSE = 14, ON_INVERSE = 15,
            SURFACE_SELECTED = 16, CONTAINER_SELECTED = 17, DIVIDER = 18,
            SURFACE_CONTAINER = 19, ON_SECONDARY_CONTAINER = 20,
            SECONDARY_ACCENT = 21, ON_SECONDARY = 22, TERTIARY = 23, ON_TERTIARY = 24,
            TERTIARY_CONTAINER = 25, ON_TERTIARY_CONTAINER = 26, ON_ERROR = 27,
            ERROR_CONTAINER = 28, ON_ERROR_CONTAINER = 29, SURFACE_LOWEST = 30,
            SURFACE_BRIGHT = 31, SURFACE_DIM = 32, INVERSE_PRIMARY = 33;

    public enum Mode { STANDARD, YOU, COLOR_OS }

    private static final String YOU_ENABLED = "linkigramYouEnabled";
    private static final String COLOR_OS_ENABLED = "colorOs17ThemeEnabled";
    private static final String PREVIOUS_YOU = "colorOs17PreviousYouTheme";
    private static final SparseIntArray ROLES = new SparseIntArray();
    private static final String PRESET = "linkiMaterialSeed";
    private static final String SPACE = "linkiSpace";
    private static final String SPACE_UNLOCKED = "linkiSpaceUnlocked";
    public static final int SPACE_SEED = 0xff7553ec;
    private static volatile int preset;
    private static volatile boolean space;
    private static volatile Mode selectedMode;
    private static volatile Palette lightPalette;
    private static volatile Palette darkPalette;
    private static volatile Geometry youGeometry;

    private ClientTheme() {}

    static SharedPreferences preferences() {
        return ApplicationLoader.applicationContext.getSharedPreferences("nimarkoconfig", Context.MODE_PRIVATE);
    }

    static boolean readBoolean(String key, boolean fallback) {
        try {
            return ApplicationLoader.applicationContext == null ? fallback : preferences().getBoolean(key, fallback);
        } catch (ClassCastException ignored) {
            return fallback;
        }
    }

    static int readInt(String key, int fallback) {
        try {
            return ApplicationLoader.applicationContext == null ? fallback : preferences().getInt(key, fallback);
        } catch (ClassCastException ignored) {
            return fallback;
        }
    }

    public static Mode mode() {
        Mode mode = selectedMode;
        if (mode != null) return space || preset != 0 ? Mode.YOU : mode;
        if (ApplicationLoader.applicationContext == null) return Mode.STANDARD;
        synchronized (ClientTheme.class) {
            if (selectedMode == null) {
                preset = readInt(PRESET, 0);
                space = readBoolean(SPACE, false);
                selectedMode = readBoolean(COLOR_OS_ENABLED, false) ? Mode.COLOR_OS
                        : readBoolean(YOU_ENABLED, true) ? Mode.YOU : Mode.STANDARD;
            }
            return space || preset != 0 ? Mode.YOU : selectedMode;
        }
    }

    public static boolean isSpace() {
        mode();
        return space;
    }

    public static boolean isSpaceUnlocked() {
        return isSpace() || readBoolean(SPACE_UNLOCKED, false);
    }

    public static int presetSeed() {
        mode();
        return preset;
    }

    // Keep the underlying mode, Monet and both sets of manual overrides intact.
    public static synchronized void selectPreset(int seed) {
        mode();
        var editor = preferences().edit().putInt(PRESET, seed).remove(SPACE);
        // Users who activated space before the gallery existed already unlocked it.
        if (space) editor.putBoolean(SPACE_UNLOCKED, true);
        preset = seed;
        space = false;
        editor.apply();
        invalidatePalette();
    }

    public static synchronized void toggleSpace() {
        space = !isSpace();
        preferences().edit().putBoolean(SPACE, space).putBoolean(SPACE_UNLOCKED, true).apply();
        invalidatePalette();
    }

    public static synchronized void toggleYou() {
        Mode target = mode() == Mode.YOU ? Mode.STANDARD : Mode.YOU;
        selectPreset(0);
        setMode(target);
    }

    public static synchronized void toggleColorOs() {
        boolean overlay = isSpace() || preset != 0;
        selectPreset(0);
        if (overlay && mode() == Mode.COLOR_OS) return;
        Mode mode = mode();
        if (mode == Mode.COLOR_OS) {
            setMode(readBoolean(PREVIOUS_YOU, false) ? Mode.YOU : Mode.STANDARD);
        } else {
            preferences().edit().putBoolean(COLOR_OS_ENABLED, true)
                    .putBoolean(YOU_ENABLED, false).putBoolean(PREVIOUS_YOU, mode == Mode.YOU).apply();
            selectedMode = Mode.COLOR_OS;
            invalidatePalette();
        }
    }

    private static void setMode(Mode mode) {
        preferences().edit().putBoolean(YOU_ENABLED, mode == Mode.YOU)
                .putBoolean(COLOR_OS_ENABLED, mode == Mode.COLOR_OS).remove(PREVIOUS_YOU).apply();
        selectedMode = mode;
        invalidatePalette();
    }

    public static synchronized void invalidatePalette() {
        lightPalette = darkPalette = null;
        youGeometry = null;
    }

    public static int resolveColor(int key, int original) {
        return resolveColor(key, original, Theme.getActiveTheme() != null && Theme.isCurrentThemeDark());
    }

    public static int resolveColor(int key, int original, boolean dark) {
        Mode mode = mode();
        if (mode == Mode.STANDARD) return original;
        if (key == Theme.key_chat_outBubbleGradient1 || key == Theme.key_chat_outBubbleGradient2
                || key == Theme.key_chat_outBubbleGradient3 || key == Theme.key_chat_outBubbleGradientAnimated) {
            return 0;
        }
        return palette(mode, dark).colors.get(key, original);
    }

    public static int dialogRowColor(boolean pinned, boolean dark) {
        Palette palette = palette(Mode.YOU, dark);
        return pinned ? palette.pinnedRow : palette.dialogRow;
    }

    public static int bubbleRadius(int original) {
        return switch (mode()) {
            case COLOR_OS -> 20;
            case YOU -> geometry().bubble;
            case STANDARD -> original;
        };
    }

    public static int popupRadius(int original) {
        return switch (mode()) {
            case COLOR_OS -> 24;
            case YOU -> geometry().popup;
            case STANDARD -> original;
        };
    }

    public static int dialogRadius(int original) {
        return switch (mode()) {
            case COLOR_OS -> 24;
            case YOU -> geometry().dialog;
            case STANDARD -> original;
        };
    }

    public static int sectionRadius(int original) {
        return switch (mode()) {
            case COLOR_OS -> 20;
            case YOU -> geometry().section;
            case STANDARD -> original;
        };
    }

    private record Geometry(int bubble, int popup, int dialog, int section) {}

    private static Geometry geometry() {
        Geometry geometry = youGeometry;
        if (geometry != null) return geometry;
        synchronized (ClientTheme.class) {
            if (youGeometry == null) {
                youGeometry = new Geometry(LinkiGramYouTheme.radius("bubble", 20), LinkiGramYouTheme.radius("popup", 16),
                        LinkiGramYouTheme.radius("dialog", 28), LinkiGramYouTheme.radius("section", 28));
            }
            return youGeometry;
        }
    }

    public static Drawable shapeBackground(Drawable original, boolean popup) {
        if (mode() == Mode.STANDARD) return original;
        Rect padding = new Rect();
        original.getPadding(padding);
        GradientDrawable surface = new GradientDrawable();
        surface.setColor(Color.WHITE);
        surface.setCornerRadius(AndroidUtilities.dp(popup ? popupRadius(16) : dialogRadius(20)));
        return new InsetDrawable(surface, padding.left, padding.top, padding.right, padding.bottom);
    }

    private static Palette palette(Mode mode, boolean dark) {
        Palette cached = dark ? darkPalette : lightPalette;
        if (cached != null && cached.mode == mode) return cached;
        synchronized (ClientTheme.class) {
            cached = dark ? darkPalette : lightPalette;
            if (cached == null || cached.mode != mode) {
                cached = new Palette(mode, dark);
                if (dark) darkPalette = cached;
                else lightPalette = cached;
            }
            return cached;
        }
    }

    /** The same immutable set of tones used by Telegram keys, settings and the player. */
    public static Palette materialPalette(boolean dark) {
        return mode() == Mode.YOU ? palette(Mode.YOU, dark) : null;
    }

    public static boolean hasPreset() {
        mode();
        return space || preset != 0;
    }

    private static int[] materialRoles(int seed, boolean dark) {
        int[] roles = new int[INVERSE_PRIMARY + 1];
        SchemeTonalSpot scheme = new SchemeTonalSpot(Hct.fromInt(seed), dark, 0);
        roles[BACKGROUND] = scheme.getSurface();
        roles[SURFACE] = scheme.getSurfaceContainerLow();
        roles[SURFACE_HIGH] = scheme.getSurfaceContainerHigh();
        roles[ON_SURFACE] = scheme.getOnSurface();
        roles[SECONDARY] = scheme.getOnSurfaceVariant();
        roles[PRIMARY] = scheme.getPrimary();
        roles[ON_PRIMARY] = scheme.getOnPrimary();
        roles[CONTAINER] = scheme.getPrimaryContainer();
        roles[ON_CONTAINER] = scheme.getOnPrimaryContainer();
        roles[OUTLINE] = scheme.getOutline();
        roles[TRACK] = scheme.getSurfaceContainerHighest();
        roles[ERROR] = scheme.getError();
        roles[INVERSE] = scheme.getInverseSurface();
        roles[ON_INVERSE] = scheme.getInverseOnSurface();
        roles[SURFACE_SELECTED] = scheme.getSecondaryContainer();
        roles[CONTAINER_SELECTED] = scheme.getSecondaryContainer();
        roles[DIVIDER] = scheme.getOutlineVariant();
        roles[SURFACE_CONTAINER] = scheme.getSurfaceContainer();
        roles[ON_SECONDARY_CONTAINER] = scheme.getOnSecondaryContainer();
        roles[SECONDARY_ACCENT] = scheme.getSecondary();
        roles[ON_SECONDARY] = scheme.getOnSecondary();
        roles[TERTIARY] = scheme.getTertiary();
        roles[ON_TERTIARY] = scheme.getOnTertiary();
        roles[TERTIARY_CONTAINER] = scheme.getTertiaryContainer();
        roles[ON_TERTIARY_CONTAINER] = scheme.getOnTertiaryContainer();
        roles[ON_ERROR] = scheme.getOnError();
        roles[ERROR_CONTAINER] = scheme.getErrorContainer();
        roles[ON_ERROR_CONTAINER] = scheme.getOnErrorContainer();
        roles[SURFACE_LOWEST] = scheme.getSurfaceContainerLowest();
        roles[SURFACE_BRIGHT] = scheme.getSurfaceBright();
        roles[SURFACE_DIM] = scheme.getSurfaceDim();
        roles[INVERSE_PRIMARY] = scheme.getInversePrimary();
        roles[SELECTOR] = Theme.multAlpha(roles[PRIMARY], .12f);
        return roles;
    }

    static int[] personalRoles(int seed, boolean dark) {
        int[] roles = materialRoles(seed, dark);
        LinkiGramYouTheme.applyPersonalColors(roles, dark);
        roles[SELECTOR] = Theme.multAlpha(roles[PRIMARY], .12f);
        return roles;
    }

    public static final class Palette {
        private final int[] roles;

        public int color(int role) {
            return roles[role];
        }

        final Mode mode;
        final int dialogRow, pinnedRow;
        private final SparseIntArray colors = new SparseIntArray(ROLES.size() + 4);

        private Palette(Mode mode, boolean dark) {
            this.mode = mode;
            int[] messageRoles;
            if (mode == Mode.YOU) {
                boolean personal = !space && preset == 0;
                roles = personal ? personalRoles(LinkiGramYouTheme.paletteSeed(), dark)
                        : materialRoles(space ? SPACE_SEED : preset, dark);
                if (space) {
                    roles[CONTAINER] = dark ? 0xff211c50 : 0xffd9d4ff;
                    roles[ON_CONTAINER] = dark ? 0xfff4efff : 0xff24134a;
                }
                Theme.ThemeInfo activeTheme = Theme.getActiveTheme();
                if (dark && activeTheme != null && (activeTheme.isMonetAmoled() || "AMOLED".equals(activeTheme.name))) {
                    roles[SURFACE_LOWEST] = Color.BLACK;
                    if (!personal || LinkiGramYouTheme.getRoleOverride(BACKGROUND, true) == 0) {
                        roles[BACKGROUND] = Color.BLACK;
                    }
                }
                messageRoles = personal ? LinkiGramYouTheme.messageRoles(roles, dark) : roles;
                dialogRow = roles[SURFACE_CONTAINER];
                pinnedRow = roles[SURFACE_SELECTED];
            } else {
                roles = new int[INVERSE_PRIMARY + 1];
                messageRoles = roles;
                for (int role = BACKGROUND; role <= DIVIDER; role++) roles[role] = colorOs(role, dark);
                dialogRow = pinnedRow = roles[SURFACE];
            }
            for (int index = 0; index < ROLES.size(); index++) {
                int key = ROLES.keyAt(index);
                int color = mode == Mode.YOU ? LinkiGramYouTheme.resolveMessageColor(key, dark, messageRoles) : 0;
                colors.append(key, color != 0 ? color : roles[ROLES.valueAt(index)]);
            }
            if (mode == Mode.YOU) {
                colors.put(Theme.key_chat_messagePanelBackground, dialogRow);
                colors.put(Theme.key_chats_tabletSelectedOverlay, roles[SURFACE_SELECTED]);
                colors.put(Theme.key_chats_unreadCounterMuted, roles[SECONDARY]);
                colors.put(Theme.key_chats_tabUnreadUnactiveBackground, roles[SECONDARY]);
                colors.put(Theme.key_telegram_color_dialogsLogo, roles[PRIMARY]);
                colors.put(Theme.key_actionBarTabLine, roles[PRIMARY]);
                colors.put(Theme.key_actionBarTabActiveText, roles[PRIMARY]);
                colors.put(Theme.key_chat_unreadMessagesStartBackground, roles[CONTAINER]);
                colors.put(Theme.key_chat_unreadMessagesStartText, roles[ON_CONTAINER]);
                colors.put(Theme.key_chat_unreadMessagesStartArrowIcon, roles[ON_CONTAINER]);
                colors.put(Theme.key_glass_tabUnselected, roles[SECONDARY]);
                applyMaterialKeys();
                for (int key : new int[]{Theme.key_chat_inViews, Theme.key_chat_inViewsSelected,
                        Theme.key_chat_outViews, Theme.key_chat_outViewsSelected}) {
                    colors.put(key, LinkiGramYouTheme.resolveMessageColor(key, dark, messageRoles));
                }
            } else {
                colors.put(Theme.key_glass_targetMainTabs, dark ? 0xFF17191D : 0xFFFFFFFF);
                colors.put(Theme.key_glass_tabSelectedText, dark ? 0xFFF1F3F6 : 0xFF1B1D21);
                colors.put(Theme.key_glass_tabUnselected, dark ? 0xFFA6ADB8 : 0xFF656B75);
            }
        }

        private void put(int role, int... keys) {
            for (int key : keys) colors.put(key, roles[role]);
        }

        private void applyMaterialKeys() {
            // Telegram draws white glyphs over these avatars in both modes.
            int saved = LinkiGramYouTheme.ensureContrast(roles[PRIMARY], Color.WHITE, 3f);
            int savedEnd = LinkiGramYouTheme.mix(saved, Color.BLACK, .2f);
            colors.put(Theme.key_avatar_backgroundSaved, saved);
            colors.put(Theme.key_avatar_background2Saved, savedEnd);
            colors.put(Theme.key_avatar_backgroundArchivedHidden, saved);
            colors.put(Theme.key_avatar_backgroundArchived, LinkiGramYouTheme.ensureContrast(roles[OUTLINE], Color.WHITE, 3f));
            put(PRIMARY, Theme.key_chats_actionMessage, Theme.key_chats_attachMessage,
                    Theme.key_chats_sentCheck, Theme.key_chats_sentReadCheck, Theme.key_windowBackgroundWhiteValueText,
                    Theme.key_telegram_color_text, Theme.key_telegram_color);
            put(SURFACE_HIGH, Theme.key_dialogBackground);
            put(SURFACE_CONTAINER, Theme.key_glass_targetMainTabs);
            put(SECONDARY_ACCENT, Theme.key_glass_tabSelectedText);
            put(CONTAINER, Theme.key_chats_actionBackground, Theme.key_profile_actionBackground,
                    Theme.key_dialogFloatingButton, Theme.key_chat_inReactionButtonBackground,
                    Theme.key_chat_outReactionButtonBackground);
            put(ON_CONTAINER, Theme.key_chats_actionIcon, Theme.key_profile_actionIcon, Theme.key_dialogFloatingIcon);
            put(ERROR_CONTAINER, Theme.key_chat_msgIvButtonDangerIn, Theme.key_chat_msgIvButtonDangerOut,
                    Theme.key_chat_msgIvButtonDangerInPressed, Theme.key_chat_msgIvButtonDangerOutPressed);
            put(ON_ERROR_CONTAINER, Theme.key_chat_msgIvButtonDangerInText, Theme.key_chat_msgIvButtonDangerOutText);
            put(ON_ERROR, Theme.key_chats_sentErrorIcon);
            put(INVERSE_PRIMARY, Theme.key_undo_cancelColor);
            put(SURFACE_SELECTED, Theme.key_buttonNeutral, Theme.key_groupcreate_spanBackground);
            put(ON_SECONDARY_CONTAINER, Theme.key_buttonNeutralText, Theme.key_groupcreate_spanText);
            put(BACKGROUND, Theme.key_iv_backgroundGray, Theme.key_chat_compact_background,
                    Theme.key_chat_compact_fadeEdge, Theme.key_chat_wallpaper);
            colors.put(Theme.key_chat_compact_fadeMiddle, Theme.multAlpha(roles[BACKGROUND], .64f));
            put(SURFACE_CONTAINER, Theme.key_chat_compact_actionBackground, Theme.key_chat_compact_reactionBackground);
            put(ON_SURFACE, Theme.key_chat_compact_actionText, Theme.key_chat_compact_actionIcon,
                    Theme.key_chat_compact_topicSeparatorText, Theme.key_chat_compact_reactionText,
                    Theme.key_chat_compact_sideButtonIcon, Theme.key_chat_compact_botButtonText);
            put(PRIMARY, Theme.key_chat_compact_progress, Theme.key_chat_compact_inWaveform,
                    Theme.key_chat_compact_reactionBackgroundSelected, Theme.key_chat_compact_inTranscribeButton);
            put(ON_PRIMARY, Theme.key_chat_compact_reactionTextSelected);
            put(CONTAINER, Theme.key_chat_compact_outBackground);
            put(ON_CONTAINER, Theme.key_chat_compact_outAccent, Theme.key_chat_compact_outCheck,
                    Theme.key_chat_compact_outTimeText, Theme.key_chat_compact_outReplyLine, Theme.key_chat_compact_outReplyText);
            put(SECONDARY, Theme.key_chat_compact_inTimeText, Theme.key_chat_compact_replyText);
            put(SECONDARY, Theme.key_chat_compact_inAudioDuration, Theme.key_chat_compact_pullingDownText,
                    Theme.key_chat_compact_topicEmptyText);
            put(ON_CONTAINER, Theme.key_chat_compact_outAccentFill, Theme.key_chat_compact_outTranscribeButton,
                    Theme.key_chat_compact_outSecondaryText, Theme.key_chat_outSpokenWord);
            put(CONTAINER, Theme.key_chat_compact_outAccentIcon);
            put(PRIMARY, Theme.key_chat_compact_spokenWord);
            colors.put(Theme.key_chat_compact_outReplyBackground, Theme.multAlpha(roles[ON_CONTAINER], .08f));
            colors.put(Theme.key_chat_compact_outAccentLight, Theme.multAlpha(roles[ON_CONTAINER], .10f));
            colors.put(Theme.key_chat_compact_outAccentBorder, Theme.multAlpha(roles[ON_CONTAINER], .18f));
            colors.put(Theme.key_chat_compact_inWaveformBackground, Theme.multAlpha(roles[PRIMARY], .30f));

            // Loader icons and progress rings are drawn inside the same filled button.
            put(ON_PRIMARY, Theme.key_chat_inMediaIcon, Theme.key_chat_inMediaIconSelected,
                    Theme.key_chat_inAudioProgress, Theme.key_chat_inAudioSelectedProgress,
                    Theme.key_chat_inFileProgress, Theme.key_chat_inFileProgressSelected);
            put(CONTAINER, Theme.key_chat_outMediaIcon, Theme.key_chat_outMediaIconSelected,
                    Theme.key_chat_outAudioProgress, Theme.key_chat_outAudioSelectedProgress,
                    Theme.key_chat_outFileProgress, Theme.key_chat_outFileProgressSelected, Theme.key_chat_outContactIcon);
            put(ON_CONTAINER, Theme.key_chat_outContactBackground);
            put(SURFACE_SELECTED, Theme.key_chat_inFileBackgroundSelected, Theme.key_chat_outFileBackgroundSelected);
            put(SURFACE_HIGH, Theme.key_chat_inArticleCodeBackground, Theme.key_chat_outArticleCodeBackground);
            put(TRACK, Theme.key_chat_inArticleCodeScrollbarBackground, Theme.key_chat_outArticleCodeScrollbarBackground);
            put(OUTLINE, Theme.key_chat_inArticleCodeScrollbar, Theme.key_chat_outArticleCodeScrollbar,
                    Theme.key_chat_inArticleDetailsArrow, Theme.key_chat_outArticleDetailsArrow);
            put(DIVIDER, Theme.key_chat_inArticleDetailsLine, Theme.key_chat_outArticleDetailsLine);
            put(INVERSE, Theme.key_chat_gifSaveHintBackground);
            put(ON_INVERSE, Theme.key_chat_gifSaveHintText);

            put(SURFACE, Theme.key_inappPlayerBackground, Theme.key_iv_background, Theme.key_iv_navigationBackground,
                    Theme.key_chat_stickersHintPanel, Theme.key_table_background);
            put(SURFACE_CONTAINER, Theme.key_graySection, Theme.key_chat_attachPhotoBackground, Theme.key_dialogGiftsBackground,
                    Theme.key_share_linkBackground, Theme.key_chat_messagePanelVoiceLockBackground);
            put(SURFACE_HIGH, Theme.key_chat_inFileBackground, Theme.key_chat_outFileBackground,
                    Theme.key_chat_inLocationBackground, Theme.key_chat_inBubbleLocationPlaceholder,
                    Theme.key_chat_outBubbleLocationPlaceholder, Theme.key_chat_inCodeBackground, Theme.key_chat_outCodeBackground,
                    Theme.key_chat_inTableBackground, Theme.key_chat_outTableBackground);
            put(ON_SURFACE, Theme.key_inappPlayerTitle, Theme.key_chat_messagePanelVoiceDuration,
                    Theme.key_chat_fieldOverlayText, Theme.key_chat_attachContactText);
            put(SECONDARY, Theme.key_inappPlayerPerformer, Theme.key_inappPlayerClose, Theme.key_graySectionText,
                    Theme.key_chat_attachUnactiveTab, Theme.key_chat_muteIcon, Theme.key_chat_lockIcon,
                    Theme.key_chat_messagePanelCancelInlineBot, Theme.key_chat_inSentClock, Theme.key_chat_inSentClockSelected,
                    Theme.key_chat_inMenu, Theme.key_chat_inMenuSelected, Theme.key_emptyListPlaceholder,
                    Theme.key_fastScrollInactive, Theme.key_sheet_scrollUp, Theme.key_pollCreateIcons);
            put(PRIMARY, Theme.key_progressCircle, Theme.key_fastScrollActive, Theme.key_inappPlayerPlayPause,
                    Theme.key_chat_attachActiveTab, Theme.key_chat_attachCheckBoxBackground, Theme.key_chat_status,
                    Theme.key_chat_inInstant, Theme.key_chat_inInstantSelected, Theme.key_chat_inPreviewLine,
                    Theme.key_chat_inLoader, Theme.key_chat_inLoaderSelected, Theme.key_chat_inContactBackground,
                    Theme.key_chat_inLocationIcon, Theme.key_chat_inQuote, Theme.key_chat_inlineResultIcon,
                    Theme.key_chat_addContact, Theme.key_chat_messagePanelVoicePressed, Theme.key_chat_messagePanelVoiceLock,
                    Theme.key_chat_emojiPanelNewTrending, Theme.key_iv_ab_progress, Theme.key_login_progressOuter,
                    Theme.key_share_linkText, Theme.key_share_icon, Theme.key_files_folderIconBackground,
                    Theme.key_topics_unreadCounter, Theme.key_botKeyboard_button_primary,
                    Theme.key_chat_msgIvButtonPrimaryIn, Theme.key_chat_msgIvButtonPrimaryOut);
            put(ON_PRIMARY, Theme.key_fastScrollText, Theme.key_chat_attachCheckBoxCheck, Theme.key_chat_inContactIcon,
                    Theme.key_files_folderIcon, Theme.key_featuredStickers_buttonProgress,
                    Theme.key_chat_msgIvButtonPrimaryInText, Theme.key_chat_msgIvButtonPrimaryOutText);
            put(CONTAINER, Theme.key_chat_msgIvButtonDefaultIn, Theme.key_chat_msgIvButtonDefaultOut);
            put(ON_CONTAINER, Theme.key_chat_outSentClock, Theme.key_chat_outSentClockSelected,
                    Theme.key_chat_outMenu, Theme.key_chat_outMenuSelected, Theme.key_chat_outInstant,
                    Theme.key_chat_outInstantSelected, Theme.key_chat_outPreviewLine, Theme.key_chat_outLoader,
                    Theme.key_chat_outLoaderSelected, Theme.key_chat_outLocationIcon, Theme.key_chat_outQuote,
                    Theme.key_chat_msgIvButtonDefaultInText, Theme.key_chat_msgIvButtonDefaultOutText);
            put(PRIMARY, Theme.key_chat_msgIvButtonPrimaryInPressed, Theme.key_chat_msgIvButtonPrimaryOutPressed,
                    Theme.key_checkbox, Theme.key_chat_editMediaButton, Theme.key_location_sendLocationBackground,
                    Theme.key_location_liveLocationProgress, Theme.key_location_sendLocationText,
                    Theme.key_passport_authorizeBackground, Theme.key_passport_authorizeBackgroundSelected,
                    Theme.key_returnToCallBackground, Theme.key_contextProgressOuter1, Theme.key_featuredStickers_addedIcon,
                    Theme.key_featuredStickers_removeButtonText);
            put(ON_PRIMARY, Theme.key_location_sendLocationIcon, Theme.key_passport_authorizeText, Theme.key_returnToCallText);
            put(CONTAINER, Theme.key_chat_msgIvButtonDefaultInlineIn, Theme.key_chat_msgIvButtonDefaultInlineOut,
                    Theme.key_chat_attachAudioBackground, Theme.key_chat_attachContactBackground, Theme.key_chat_attachGalleryBackground,
                    Theme.key_chat_attachLocationBackground, Theme.key_chat_attachPollBackground, Theme.key_contextProgressInner1);
            put(ON_CONTAINER, Theme.key_chat_msgIvButtonDefaultInlineInText, Theme.key_chat_msgIvButtonDefaultInlineOutText,
                    Theme.key_chat_attachIcon);
            put(SURFACE_SELECTED, Theme.key_chat_msgIvButtonDefaultInPressed, Theme.key_chat_msgIvButtonDefaultOutPressed,
                    Theme.key_chat_msgIvButtonDefaultInlineInPressed, Theme.key_chat_msgIvButtonDefaultInlineOutPressed);
            put(SECONDARY, Theme.key_topics_unreadCounterMuted, Theme.key_sheet_other, Theme.key_checkboxDisabled);
            put(OUTLINE, Theme.key_chat_attachEmptyImage);
            put(ON_SURFACE, Theme.key_chat_attachPermissionImage);
            put(SELECTOR, Theme.key_settings_listSelector, Theme.key_stickers_menuSelector,
                    Theme.key_chat_inBubbleSelectedOverlay, Theme.key_chat_outBubbleSelectedOverlay,
                    Theme.key_chat_textSelectBackground);
            put(TRACK, Theme.key_login_progressInner, Theme.key_switchTrackBlueThumb);
            put(DIVIDER, Theme.key_table_border, Theme.key_chat_inDivider, Theme.key_chat_outDivider,
                    Theme.key_chat_inTableBorder, Theme.key_chat_outTableBorder);
            put(ERROR, Theme.key_dialogTextRed, Theme.key_dialogRedIcon, Theme.key_windowBackgroundWhiteRedText3,
                    Theme.key_windowBackgroundWhiteRedText4, Theme.key_chat_messagePanelVoiceDelete, Theme.key_chat_sentError);
        }
    }

    private static int colorOs(int role, boolean dark) {
        switch (role) {
            case BACKGROUND: return dark ? 0xFF101010 : 0xFFF5F5F5;
            case SURFACE: return dark ? 0xFF1C1C1E : 0xFFFFFFFF;
            case SURFACE_HIGH: return dark ? 0xFF28282A : 0xFFF0F0F0;
            case ON_SURFACE: return dark ? 0xFFF2F2F2 : 0xFF171717;
            case SECONDARY: return dark ? 0xFFA6A6AA : 0xFF737377;
            case PRIMARY: return dark ? 0xFF65AEFF : 0xFF0066D6;
            case ON_PRIMARY: return dark ? 0xFF101010 : 0xFFFFFFFF;
            case CONTAINER: return dark ? 0xFF203E60 : 0xFFDCEEFF;
            case ON_CONTAINER: return dark ? 0xFFDCEEFF : 0xFF003F80;
            case OUTLINE: return dark ? 0xFF68686C : 0xFF77777C;
            case TRACK: return dark ? 0xFF424246 : 0xFFE1E1E5;
            case SELECTOR: return dark ? 0x2465AEFF : 0x180066D6;
            case ERROR: return dark ? 0xFFFFB4AB : 0xFFBA1A1A;
            case INVERSE: return dark ? 0xFFE5E5E7 : 0xFF303033;
            case ON_INVERSE: return dark ? 0xFF222224 : 0xFFF5F5F5;
            case SURFACE_SELECTED: return dark ? 0xFF363639 : 0xFFE9E9EC;
            case CONTAINER_SELECTED: return dark ? 0xFF2B4C70 : 0xFFC8E2FF;
            case DIVIDER: return dark ? 0xFF363639 : 0xFFE6E6E9;
            default: return 0;
        }
    }

    static {
        add(BACKGROUND, Theme.key_windowBackgroundGray, Theme.key_dialogBackgroundGray,
                Theme.key_actionBarDefault, Theme.key_actionBarDefaultArchived);
        add(SURFACE, Theme.key_windowBackgroundWhite, Theme.key_dialogBackground,
                Theme.key_chat_messagePanelBackground, Theme.key_chat_emojiPanelBackground,
                Theme.key_player_background, Theme.key_chats_menuBackground, Theme.key_chats_menuTopBackground,
                Theme.key_chats_menuTopBackgroundCats, Theme.key_chat_inBubble, Theme.key_chat_inBubbleSelected);
        add(SURFACE_HIGH, Theme.key_actionBarDefaultSubmenuBackground, Theme.key_dialogSearchBackground,
                Theme.key_dialogInputField, Theme.key_windowBackgroundWhiteInputField,
                Theme.key_chat_emojiPanelStickerPackSelector, Theme.key_glass_targetMainTabs,
                Theme.key_glass_targetMainTopPanel, Theme.key_chat_wallpaper);
        add(ON_SURFACE, Theme.key_actionBarDefaultIcon, Theme.key_actionBarDefaultTitle,
                Theme.key_actionBarDefaultArchivedIcon, Theme.key_actionBarDefaultArchivedTitle,
                Theme.key_actionBarDefaultSubmenuItem, Theme.key_dialogTextBlack, Theme.key_dialogSearchText,
                Theme.key_windowBackgroundWhiteBlackText, Theme.key_chats_name, Theme.key_chat_messageTextIn,
                Theme.key_chat_messagePanelText, Theme.key_player_actionBarTitle, Theme.key_player_actionBarItems,
                Theme.key_player_button, Theme.key_profile_title, Theme.key_chats_menuItemText,
                Theme.key_chats_menuName, Theme.key_chat_inAudioTitleText, Theme.key_chat_inFileNameText,
                Theme.key_chat_inContactNameText, Theme.key_chat_inReplyMessageText,
                Theme.key_chat_emojiPanelTrendingTitle, Theme.key_chat_emojiPanelStickerSetName,
                Theme.key_chat_attachPermissionText, Theme.key_glass_defaultIcon,
                Theme.key_glass_defaultText, Theme.key_glass_tabUnselected);
        add(ON_PRIMARY, Theme.key_glass_tabSelectedText);
        add(SECONDARY, Theme.key_actionBarDefaultSubtitle, Theme.key_actionBarDefaultSearchPlaceholder,
                Theme.key_actionBarDefaultArchivedSearchPlaceholder, Theme.key_actionBarDefaultSubmenuItemIcon,
                Theme.key_windowBackgroundWhiteGrayText, Theme.key_windowBackgroundWhiteGrayText2,
                Theme.key_windowBackgroundWhiteGrayText3, Theme.key_windowBackgroundWhiteGrayText4,
                Theme.key_windowBackgroundWhiteGrayText5, Theme.key_windowBackgroundWhiteGrayIcon,
                Theme.key_dialogTextGray, Theme.key_dialogTextGray2, Theme.key_dialogTextGray3,
                Theme.key_dialogTextGray4, Theme.key_dialogTextHint, Theme.key_dialogIcon,
                Theme.key_dialogSearchHint, Theme.key_dialogSearchIcon, Theme.key_dialogEmptyText,
                Theme.key_chats_message, Theme.key_chats_actionMessage, Theme.key_chats_date,
                Theme.key_chats_pinnedIcon, Theme.key_chats_menuItemIcon, Theme.key_chats_menuPhone,
                Theme.key_chats_menuPhoneCats, Theme.key_player_actionBarSubtitle, Theme.key_player_time,
                Theme.key_profile_status, Theme.key_profile_tabText, Theme.key_chat_messagePanelHint,
                Theme.key_chat_messagePanelIcons, Theme.key_chat_emojiPanelIcon,
                Theme.key_chat_emojiPanelEmptyText, Theme.key_chat_emojiPanelBackspace,
                Theme.key_chat_emojiPanelTrendingDescription, Theme.key_chat_inTimeText,
                Theme.key_chat_inTimeSelectedText, Theme.key_chat_inAudioDurationText,
                Theme.key_chat_inAudioPerformerText, Theme.key_chat_inFileInfoText,
                Theme.key_chat_inContactPhoneText, Theme.key_actionBarTabUnactiveText,
                Theme.key_avatar_subtitleInProfileBlue);
        add(PRIMARY, Theme.key_windowBackgroundWhiteBlueText, Theme.key_windowBackgroundWhiteBlueText2,
                Theme.key_windowBackgroundWhiteBlueText3, Theme.key_windowBackgroundWhiteBlueText4,
                Theme.key_windowBackgroundWhiteBlueText5, Theme.key_windowBackgroundWhiteBlueText6,
                Theme.key_windowBackgroundWhiteBlueText7, Theme.key_windowBackgroundWhiteBlueIcon,
                Theme.key_windowBackgroundWhiteBlueHeader, Theme.key_windowBackgroundWhiteLinkText,
                Theme.key_dialogTextBlue, Theme.key_dialogTextBlue2, Theme.key_dialogTextBlue4,
                Theme.key_dialogTextLink, Theme.key_dialogButton, Theme.key_dialogInputFieldActivated,
                Theme.key_dialogCheckboxSquareBackground, Theme.key_checkboxSquareBackground,
                Theme.key_dialogRadioBackgroundChecked, Theme.key_radioBackgroundChecked,
                Theme.key_dialogRoundCheckBox, Theme.key_dialogLineProgress, Theme.key_dialog_inlineProgress,
                Theme.key_telegram_color, Theme.key_telegram_color_text, Theme.key_chats_unreadCounter,
                Theme.key_chats_onlineCircle, Theme.key_chats_actionBackground, Theme.key_profile_actionBackground,
                Theme.key_dialogFloatingButton, Theme.key_dialogFloatingButtonPressed,
                Theme.key_switchTrackChecked, Theme.key_switchTrackBlueChecked, Theme.key_switch2TrackChecked,
                Theme.key_chat_messagePanelSend, Theme.key_chat_messagePanelCursor,
                Theme.key_chat_messagePanelVoiceBackground, Theme.key_player_progress, Theme.key_player_buttonActive,
                Theme.key_profile_tabSelectedText, Theme.key_profile_tabSelectedLine,
                Theme.key_actionBarTabActiveText, Theme.key_actionBarTabLine, Theme.key_actionBarDefaultSearch,
                Theme.key_actionBarDefaultArchivedSearch, Theme.key_chat_emojiPanelIconSelected,
                Theme.key_chat_emojiPanelStickerPackSelectorLine, Theme.key_featuredStickers_addButton,
                Theme.key_chat_inReplyLine, Theme.key_chat_inReplyNameText, Theme.key_chat_inForwardedNameText,
                Theme.key_chat_inViaBotNameText, Theme.key_chat_inSiteNameText, Theme.key_chat_inAudioProgress,
                Theme.key_chat_inAudioSeekbarFill, Theme.key_chat_inVoiceSeekbarFill, Theme.key_chat_inFileProgress,
                Theme.key_chat_TextSelectionCursor, Theme.key_chat_inAudioSelectedProgress,
                Theme.key_groupcreate_cursor, Theme.key_groupcreate_sectionText,
                Theme.key_picker_enabledButton, Theme.key_picker_badge, Theme.key_location_sendLocationText,
                Theme.key_location_actionActiveIcon, Theme.key_dialog_liveLocationProgress);
        add(ON_PRIMARY, Theme.key_chats_unreadCounterText, Theme.key_chats_actionIcon,
                Theme.key_profile_actionIcon, Theme.key_dialogFloatingIcon, Theme.key_checkboxSquareCheck,
                Theme.key_dialogCheckboxSquareCheck, Theme.key_dialogRoundCheckBoxCheck, Theme.key_checkboxCheck,
                Theme.key_switchTrackBlueThumbChecked, Theme.key_featuredStickers_buttonText,
                Theme.key_picker_badgeText);
        add(CONTAINER, Theme.key_chat_outBubble, Theme.key_chat_outBubbleSelected,
                Theme.key_windowBackgroundWhiteBlueButton, Theme.key_chat_inReactionButtonBackground,
                Theme.key_groupcreate_spanBackground, Theme.key_buttonNeutral);
        add(ON_CONTAINER, Theme.key_chat_messageTextOut, Theme.key_chat_outTimeText,
                Theme.key_chat_outTimeSelectedText, Theme.key_chat_outAudioTitleText,
                Theme.key_chat_outAudioPerformerText, Theme.key_chat_outAudioDurationText,
                Theme.key_chat_outFileNameText, Theme.key_chat_outFileInfoText,
                Theme.key_chat_outContactNameText, Theme.key_chat_outContactPhoneText,
                Theme.key_chat_outReplyMessageText, Theme.key_chat_outReplyNameText,
                Theme.key_chat_outForwardedNameText, Theme.key_chat_outViaBotNameText,
                Theme.key_chat_outReplyLine, Theme.key_chat_outSiteNameText,
                Theme.key_chat_outAudioProgress, Theme.key_chat_outAudioSeekbarFill,
                Theme.key_chat_outVoiceSeekbarFill, Theme.key_chat_outFileProgress,
                Theme.key_chat_outSentCheckRead, Theme.key_chat_outSentCheckReadSelected,
                Theme.key_chat_outSentCheck, Theme.key_chat_outSentCheckSelected,
                Theme.key_chat_outTextSelectionCursor, Theme.key_chat_outReactionButtonText,
                Theme.key_chat_inReactionButtonText, Theme.key_groupcreate_spanText,
                Theme.key_buttonNeutralText);
        add(TRACK, Theme.key_switchTrack, Theme.key_switchTrackBlue, Theme.key_switch2Track,
                Theme.key_player_progressBackground, Theme.key_player_progressCachedBackground,
                Theme.key_chats_unreadCounterMuted, Theme.key_dialogLineProgressBackground,
                Theme.key_dialog_inlineProgressBackground, Theme.key_dialogCheckboxSquareDisabled,
                Theme.key_chat_inAudioSeekbar, Theme.key_chat_outAudioSeekbar,
                Theme.key_chat_inVoiceSeekbar, Theme.key_chat_outVoiceSeekbar);
        add(OUTLINE, Theme.key_divider, Theme.key_dialogGrayLine, Theme.key_actionBarDefaultSubmenuSeparator,
                Theme.key_radioBackground, Theme.key_dialogRadioBackground,
                Theme.key_dialogCheckboxSquareUnchecked, Theme.key_checkboxSquareUnchecked);
        add(SELECTOR, Theme.key_listSelector, Theme.key_actionBarDefaultSelector,
                Theme.key_dialogButtonSelector, Theme.key_dialogLinkSelection, Theme.key_profile_tabSelector,
                Theme.key_player_actionBarSelector, Theme.key_actionBarTabSelector,
                Theme.key_chat_selectedBackground, Theme.key_chat_linkSelectBackground,
                Theme.key_chat_outLinkSelectBackground, Theme.key_chat_inTextSelectionHighlight,
                Theme.key_chat_outTextSelectionHighlight, Theme.key_switchTrackBlueSelector,
                Theme.key_switchTrackBlueSelectorChecked);
        add(ERROR, Theme.key_text_RedRegular, Theme.key_text_RedBold, Theme.key_fill_RedNormal);
        add(INVERSE, Theme.key_undo_background);
        add(ON_INVERSE, Theme.key_undo_infoColor, Theme.key_undo_cancelColor);
        add(SURFACE, Theme.key_avatar_backgroundActionBarBlue, Theme.key_chat_recordedVoiceBackground);
        add(SURFACE_HIGH, Theme.key_chat_emojiSearchBackground, Theme.key_chat_botKeyboardButtonBackground,
                Theme.key_sharedMedia_photoPlaceholder, Theme.key_chat_recordedVoiceDarkerBackground);
        add(ON_SURFACE, Theme.key_avatar_actionBarIconBlue, Theme.key_chat_searchPanelText,
                Theme.key_chat_recordTime, Theme.key_chat_botKeyboardButtonText);
        add(SECONDARY, Theme.key_chat_replyPanelIcons, Theme.key_chat_replyPanelClose,
                Theme.key_chat_emojiSearchIcon, Theme.key_chat_emojiBottomPanelIcon,
                Theme.key_chat_emojiPanelStickerSetNameIcon, Theme.key_groupcreate_hintText,
                Theme.key_chats_sentClock);
        add(PRIMARY, Theme.key_chat_replyPanelName, Theme.key_chat_replyPanelLine,
                Theme.key_chat_searchPanelIcons, Theme.key_chat_botButtonText,
                Theme.key_chat_botSwitchToInlineText, Theme.key_chat_emojiPanelStickerSetNameHighlight,
                Theme.key_chat_recordedVoicePlayPause, Theme.key_chat_recordedVoiceProgress,
                Theme.key_glass_tabSelected,
                Theme.key_chat_recordVoiceCancel, Theme.key_profile_creatorIcon,
                Theme.key_profile_verifiedBackground, Theme.key_chats_verifiedBackground,
                Theme.key_chats_sentCheck, Theme.key_chats_sentReadCheck,
                Theme.key_sharedMedia_startStopLoadIcon, Theme.key_featuredStickers_addButton2,
                Theme.key_featuredStickers_addButtonPressed, Theme.key_featuredStickers_unread,
                Theme.key_chats_tabUnreadActiveBackground);
        add(ON_PRIMARY, Theme.key_profile_verifiedCheck, Theme.key_chats_verifiedCheck,
                Theme.key_chat_inReactionButtonTextSelected, Theme.key_chat_outReactionButtonTextSelected);
        add(CONTAINER, Theme.key_chat_outReactionButtonBackground, Theme.key_sharedMedia_linkPlaceholder);
        add(ON_CONTAINER, Theme.key_sharedMedia_linkPlaceholderText);
        add(TRACK, Theme.key_chat_recordedVoiceProgressInner, Theme.key_chats_tabUnreadUnactiveBackground);
        add(SELECTOR, Theme.key_chat_botKeyboardButtonBackgroundPressed,
                Theme.key_chats_actionPressedBackground, Theme.key_profile_actionPressedBackground,
                Theme.key_chats_tabletSelectedOverlay);
        add(SURFACE_SELECTED, Theme.key_chat_inBubbleSelected);
        add(CONTAINER_SELECTED, Theme.key_chat_outBubbleSelected);
        add(DIVIDER, Theme.key_divider, Theme.key_dialogGrayLine, Theme.key_actionBarDefaultSubmenuSeparator);
        add(SURFACE_HIGH, Theme.key_chats_archivePinBackground, Theme.key_chats_archivePullDownBackground, Theme.key_chat_goDownButton);
        add(SURFACE, Theme.key_chat_topPanelBackground);
        add(BACKGROUND, Theme.key_actionBarBrowser);
        add(CONTAINER, Theme.key_dialogTopBackground, Theme.key_dialogReactionMentionBackground, Theme.key_chats_archiveBackground,
                Theme.key_chats_archivePullDownBackgroundActive, Theme.key_actionBarActionModeDefault, Theme.key_actionBarActionModeDefaultTop,
                Theme.key_actionBarActionModeReaction);
        add(ON_SURFACE, Theme.key_chats_nameArchived, Theme.key_chat_inReplyMediaMessageText, Theme.key_chat_inReplyMediaMessageSelectedText);
        add(SECONDARY, Theme.key_dialogEmptyImage, Theme.key_dialogGiftsTabText, Theme.key_windowBackgroundWhiteGrayText6,
                Theme.key_windowBackgroundWhiteGrayText7, Theme.key_windowBackgroundWhiteGrayText8, Theme.key_windowBackgroundWhiteHintText,
                Theme.key_chats_messageArchived, Theme.key_chats_message_threeLines, Theme.key_chats_date_bold,
                Theme.key_chats_muteIcon, Theme.key_chat_inContactPhoneSelectedText, Theme.key_chat_inAudioPerformerSelectedText,
                Theme.key_chat_inAudioDurationSelectedText, Theme.key_chat_inFileInfoSelectedText, Theme.key_chat_inVenueInfoText,
                Theme.key_chat_inVenueInfoSelectedText, Theme.key_chat_topPanelClose, Theme.key_chat_topPanelMessage);
        add(PRIMARY, Theme.key_dialogScrollGlow, Theme.key_windowBackgroundChecked, Theme.key_windowBackgroundWhiteInputFieldActivated,
                Theme.key_windowBackgroundWhiteValueText, Theme.key_chats_nameMessage, Theme.key_chats_nameMessageArchived,
                Theme.key_chats_nameMessage_threeLines, Theme.key_chats_nameMessageArchived_threeLines, Theme.key_chats_attachMessage,
                Theme.key_chats_menuItemCheck, Theme.key_actionBarActionModeReactionDot, Theme.key_chat_inPreviewInstantText,
                Theme.key_chat_inPsaNameText, Theme.key_chat_inAdminText, Theme.key_chat_inAdminSelectedText,
                Theme.key_chat_inFileProgressSelected, Theme.key_chat_messageLinkIn, Theme.key_chat_messageLinkOut,
                Theme.key_chat_topPanelLine, Theme.key_chat_topPanelTitle, Theme.key_chat_goDownButtonCounterBackground);
        add(ON_PRIMARY, Theme.key_windowBackgroundCheckText, Theme.key_chats_mentionIcon, Theme.key_chat_goDownButtonCounter);
        add(ON_CONTAINER, Theme.key_chats_archiveIcon, Theme.key_chats_archiveText, Theme.key_actionBarActionModeDefaultIcon,
                Theme.key_actionBarActionModeReactionText, Theme.key_chat_outPreviewInstantText, Theme.key_chat_outReplyLine2,
                Theme.key_chat_outReplyMediaMessageText, Theme.key_chat_outReplyMediaMessageSelectedText, Theme.key_chat_outContactPhoneSelectedText,
                Theme.key_chat_outAudioPerformerSelectedText, Theme.key_chat_outAdminText, Theme.key_chat_outAdminSelectedText,
                Theme.key_chat_outAudioSelectedProgress, Theme.key_chat_outAudioDurationSelectedText, Theme.key_chat_outFileProgressSelected,
                Theme.key_chat_outFileInfoSelectedText, Theme.key_chat_outVenueInfoText, Theme.key_chat_outVenueInfoSelectedText,
                Theme.key_chat_outPsaNameText);
        add(TRACK, Theme.key_windowBackgroundUnchecked, Theme.key_chat_outAudioCacheSeekbar, Theme.key_chat_outAudioSeekbarSelected,
                Theme.key_chat_outVoiceSeekbarSelected, Theme.key_chat_inAudioCacheSeekbar, Theme.key_chat_inAudioSeekbarSelected,
                Theme.key_chat_inVoiceSeekbarSelected);
        add(SELECTOR, Theme.key_windowBackgroundWhiteLinkSelection, Theme.key_chats_pinnedOverlay, Theme.key_actionBarWhiteSelector,
                Theme.key_actionBarActionModeDefaultSelector, Theme.key_actionBarDefaultArchivedSelector);
        add(ERROR, Theme.key_dialogSwipeRemove, Theme.key_chats_sentError);
        // Theme can request a palette while its static resources are being initialized.
        invalidatePalette();
    }

    private static void add(int role, int... keys) {
        for (int key : keys) ROLES.put(key, role);
    }
}
