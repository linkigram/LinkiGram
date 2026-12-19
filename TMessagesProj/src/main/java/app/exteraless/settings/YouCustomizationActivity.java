package app.exteraless.settings;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Intent;
import android.os.Build;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;

import org.json.JSONException;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.ColorPicker;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;
import java.util.Locale;
import java.util.function.IntConsumer;

import app.nimarkogram.messenger.appearance.ClientTheme;
import app.nimarkogram.messenger.appearance.LinkiGramYouTheme;

final class YouCustomizationActivity extends UniversalFragment {
    private static final int ACCENT = 1, SYSTEM_ACCENT = 2, NAVIGATION = 3, SHARE = 5, IMPORT = 6, RESET_COLORS = 40;
    private static final int SYSTEM_PALETTE = 7;
    private static final int RADIUS_BASE = 10, ROLE_BASE = 30;
    private static final int[] ROLE_LABELS = {
            R.string.LinkiYouRoleBackground, R.string.LinkiYouRoleSurface, R.string.LinkiYouRoleSurfaceHigh,
            R.string.LinkiYouRoleOnSurface, R.string.LinkiYouRoleSecondary, R.string.LinkiYouRolePrimary,
            R.string.LinkiYouRoleContainer, R.string.LinkiYouRoleOutline, R.string.LinkiYouRoleOutBubble,
            R.string.LinkiYouRoleInBubble
    };
    private static final String[] RADIUS_KEYS = {"bubble", "popup", "dialog", "section"};
    private static final int[] RADIUS_LABELS = {
            R.string.LinkiYouRadiusBubble, R.string.LinkiYouRadiusPopup,
            R.string.LinkiYouRadiusDialog, R.string.LinkiYouRadiusSection
    };
    private static final int[] DEFAULT_RADII = {20, 16, 28, 28};
    private static final int[] RADII = {4, 8, 12, 16, 20, 24, 28, 32};

    @Override
    protected CharSequence getTitle() {
        return getString(R.string.LinkiYouCustomize);
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        int seed = LinkiGramYouTheme.getSeedColor();
        items.add(UItem.asHeader(getString(R.string.LinkiYouColors)));
        items.add(UItem.asButton(ACCENT, getString(R.string.LinkiYouAccent),
                seed == 0 || LinkiGramYouTheme.usesSystemPalette()
                        ? getString(R.string.LinkiYouSystemColor) : hex(seed)));
        items.add(UItem.asButton(SYSTEM_ACCENT, getString(R.string.LinkiYouSystemColor)));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            items.add(UItem.asCheck(SYSTEM_PALETTE, getString(R.string.LinkiYouMonet))
                    .setChecked(LinkiGramYouTheme.usesSystemPalette()));
        }
        items.add(UItem.asShadow(getString(R.string.LinkiYouColorsInfo)));
        items.add(UItem.asButton(NAVIGATION, getString(R.string.OEAppearanceNavigation)));
        items.add(UItem.asButton(SHARE, getString(R.string.LinkiYouShare)));
        items.add(UItem.asButton(IMPORT, getString(R.string.LinkiYouImport)));

        items.add(UItem.asHeader(getString(R.string.LinkiYouRadius)));
        for (int i = 0; i < RADIUS_KEYS.length; i++) {
            items.add(UItem.asButton(RADIUS_BASE + i, getString(RADIUS_LABELS[i]),
                    radiusLabel(LinkiGramYouTheme.radius(RADIUS_KEYS[i], DEFAULT_RADII[i]))));
        }

        boolean dark = Theme.isCurrentThemeDark();
        items.add(UItem.asHeader(getString(R.string.LinkiYouRoles)));
        for (int i = 0; i < ROLE_LABELS.length; i++) {
            int value = LinkiGramYouTheme.getRoleOverride(LinkiGramYouTheme.OVERRIDABLE_ROLES[i], dark);
            items.add(UItem.asButton(ROLE_BASE + i, getString(ROLE_LABELS[i]),
                    value == 0 ? getString(R.string.LinkiYouRoleAuto) : hex(value)));
        }
        items.add(UItem.asShadow(getString(R.string.LinkiYouRolesInfo)));
        items.add(UItem.asButton(RESET_COLORS, getString(R.string.LinkiYouResetColors)));
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (getParentActivity() == null) return;
        switch (item.id) {
            case ACCENT -> openPicker(LinkiGramYouTheme.paletteSeed(), LinkiGramYouTheme::setSeedColor);
            case SYSTEM_ACCENT -> {
                LinkiGramYouTheme.setSeedColor(0);
                refresh();
            }
            case SYSTEM_PALETTE -> {
                LinkiGramYouTheme.setSystemPalette(!LinkiGramYouTheme.usesSystemPalette());
                refresh();
            }
            case NAVIGATION -> presentFragment(new OpenExteraAppNavigationActivity());
            case SHARE -> share();
            case IMPORT -> importPalette();
            case RESET_COLORS -> {
                LinkiGramYouTheme.clearRoleOverrides();
                refresh();
            }
            default -> {
                int radiusIndex = item.id - RADIUS_BASE;
                if (radiusIndex >= 0 && radiusIndex < RADIUS_KEYS.length) {
                    selectRadius(radiusIndex);
                } else if (isRole(item.id)) {
                    selectRole(LinkiGramYouTheme.OVERRIDABLE_ROLES[item.id - ROLE_BASE]);
                }
            }
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        if (!isRole(item.id)) return false;
        LinkiGramYouTheme.clearRoleOverride(LinkiGramYouTheme.OVERRIDABLE_ROLES[item.id - ROLE_BASE], Theme.isCurrentThemeDark());
        refresh();
        return true;
    }

    private boolean isRole(int id) {
        return id >= ROLE_BASE && id < ROLE_BASE + ROLE_LABELS.length;
    }

    private void selectRadius(int index) {
        String[] labels = new String[RADII.length];
        for (int i = 0; i < RADII.length; i++) labels[i] = radiusLabel(RADII[i]);
        showDialog(new AlertDialog.Builder(getParentActivity(), getResourceProvider())
                .setTitle(getString(RADIUS_LABELS[index]))
                .setItems(labels, (dialog, selected) -> {
                    LinkiGramYouTheme.setRadius(RADIUS_KEYS[index], RADII[selected]);
                    refresh();
                }).create());
    }

    private void selectRole(int role) {
        boolean dark = Theme.isCurrentThemeDark();
        int seed = LinkiGramYouTheme.paletteSeed();
        int color = switch (role) {
            case LinkiGramYouTheme.CUSTOM_OUT_BUBBLE -> LinkiGramYouTheme.resolveMessageColor(Theme.key_chat_outBubble, dark, seed);
            case LinkiGramYouTheme.CUSTOM_IN_BUBBLE -> LinkiGramYouTheme.resolveMessageColor(Theme.key_chat_inBubble, dark, seed);
            default -> LinkiGramYouTheme.roleColor(seed, dark, role);
        };
        openPicker(color, value -> LinkiGramYouTheme.setRoleOverride(role, dark, value));
    }

    private void openPicker(int initial, IntConsumer onColor) {
        ColorPicker picker = new ColorPicker(getParentActivity(), false, (color, index, applyNow) -> {
            if (applyNow) {
                onColor.accept(color);
                refresh();
            }
        });
        picker.setColor(initial, 0);
        picker.setType(-1, true, 1, 1, false, 0, false);
        BottomSheet sheet = new BottomSheet(getParentActivity(), false);
        sheet.setCustomView(picker);
        showDialog(sheet);
    }

    private void share() {
        try {
            Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain");
            send.putExtra(Intent.EXTRA_TEXT, LinkiGramYouTheme.exportPreset());
            getParentActivity().startActivity(Intent.createChooser(send, getString(R.string.LinkiYouShare)));
        } catch (JSONException error) {
            showPresetError();
        }
    }

    private void importPalette() {
        EditTextBoldCursor input = new EditTextBoldCursor(getParentActivity());
        input.setTextColor(getThemedColor(Theme.key_dialogTextBlack));
        input.setHintColor(getThemedColor(Theme.key_dialogTextHint));
        input.setCursorColor(getThemedColor(Theme.key_dialogTextLink));
        input.setTextSize(16);
        input.setHint(getString(R.string.LinkiYouImportHint));
        input.setMaxLines(5);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(4096)});
        FrameLayout field = new FrameLayout(getParentActivity());
        field.addView(input, LayoutHelper.createFrame(-1, -2, Gravity.TOP, 24, 8, 24, 8));
        showDialog(new AlertDialog.Builder(getParentActivity(), getResourceProvider())
                .setTitle(getString(R.string.LinkiYouImport)).setView(field)
                .setNegativeButton(getString(R.string.Cancel), null)
                .setPositiveButton(getString(R.string.OK), (dialog, which) -> {
                    try {
                        LinkiGramYouTheme.importPreset(input.getText().toString());
                        refresh();
                    } catch (JSONException error) {
                        showPresetError();
                    }
                }).create());
    }

    private void refresh() {
        if (ClientTheme.isSpace() || ClientTheme.presetSeed() != 0) {
            ClientTheme.selectPreset(0);
            if (ClientTheme.mode() != ClientTheme.Mode.YOU) ClientTheme.toggleYou();
        }
        Theme.refreshThemeColors(true, false);
        if (listView != null) listView.adapter.update(true);
        if (getParentLayout() != null) getParentLayout().rebuildAllFragmentViews(false, false);
    }

    private void showPresetError() {
        showDialog(new AlertDialog.Builder(getParentActivity(), getResourceProvider())
                .setTitle(getString(R.string.LinkiYouCustomize)).setMessage(getString(R.string.LinkiYouImportError))
                .setPositiveButton(getString(R.string.OK), null).create());
    }

    private static String hex(int color) {
        return String.format(Locale.ROOT, "#%06X", color & 0xFFFFFF);
    }

    private static String radiusLabel(int value) {
        return value + " dp";
    }
}
