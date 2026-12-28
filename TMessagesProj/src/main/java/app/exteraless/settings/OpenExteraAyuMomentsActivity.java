package app.exteraless.settings;

import static org.telegram.messenger.LocaleController.getString;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.view.View;

import androidx.recyclerview.widget.RecyclerView;

import com.radolyn.ayugram.database.AyuData;
import com.radolyn.ayugram.messages.AyuMessagesController;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.BulletinFactory;

import java.util.ArrayList;

import app.exteraless.backup.AyuDatabaseImport;
import app.exteraless.drawer.MainMenuItem;
import app.exteraless.drawer.MainMenuLayout;
import app.exteraless.pillstack.PillStackConfig;
import app.exteraless.pillstack.PillType;
import tw.nekomimi.nekogram.config.ConfigItem;
import tw.nekomimi.nekogram.filters.RegexFiltersSettingActivity;
import tw.nekomimi.nekogram.settings.BaseNekoSettingsActivity;
import tw.nekomimi.nekogram.settings.GhostModeActivity;
import tw.nekomimi.nekogram.ui.cells.HeaderCell;
import xyz.nextalone.nagram.NaConfig;

public class OpenExteraAyuMomentsActivity extends BaseNekoSettingsActivity {

    private static final int DATABASE_IMPORT_REQUEST_CODE = 41;

    private static final ConfigItem[] AYU_FEATURE_CONFIGS = {
            NaConfig.INSTANCE.getEnableSaveDeletedMessages(),
            NaConfig.INSTANCE.getRegexFiltersEnabled(),
            NaConfig.INSTANCE.getEnableSaveEditsHistory(),
            NaConfig.INSTANCE.getSaveDeletedMessageForBotUser(),
            NaConfig.INSTANCE.getSaveDeletedMessageForBot(),
            NaConfig.INSTANCE.getTranslucentDeletedMessages(),
            NaConfig.INSTANCE.getUseDeletedIcon(),
            NaConfig.INSTANCE.getForwardProtectedAsCopy(),
            NaConfig.INSTANCE.getAskBeforeOpeningStory(),
    };

    private int headerRow;
    private int ghostRow;
    private int privacyPresetRow;
    private int askStoryRow;
    private int ghostDividerRow;
    private int savingHeaderRow;
    private int savingDividerRow;
    private int otherHeaderRow;
    private int otherDividerRow;
    private int dangerHeaderRow;
    private int regexRow;
    private int saveEditsRow;
    private int editedExceptionsModeRow;
    private int saveInArchivedRow;
    private int forwardProtectedRow;
    private int exportDbRow;
    private int importDbRow;
    private int disableAllRow;
    private int clearDbRow;
    private int dividerRow;

    public OpenExteraAyuMomentsActivity() {
        super();
    }

    @Override
    public boolean onFragmentCreate() {
        AyuData.loadSizes(this::refreshAyuDataSize);
        return super.onFragmentCreate();
    }

    @Override
    protected void updateRows() {
        super.updateRows();

        headerRow = addRow("ayuHeader");
        privacyPresetRow = addRow("NM_QuickPrivacyModes");
        ghostRow = addRow("ayuGhost");
        askStoryRow = addRow(NaConfig.INSTANCE.getAskBeforeOpeningStory().getKey());
        ghostDividerRow = addRow();

        boolean saveEdits = NaConfig.INSTANCE.getEnableSaveEditsHistory().Bool();
        editedExceptionsModeRow = -1;
        savingHeaderRow = addRow("ayuSavingHeader");
        saveEditsRow = addRow(NaConfig.INSTANCE.getEnableSaveEditsHistory().getKey());
        if (saveEdits) {
            editedExceptionsModeRow = addRow(NaConfig.INSTANCE.getSaveEditedExceptionsMode().getKey());
        }
        saveInArchivedRow = addRow("saveInArchived");
        savingDividerRow = addRow();

        otherHeaderRow = addRow("ayuOtherHeader");
        regexRow = addRow(NaConfig.INSTANCE.getRegexFiltersEnabled().getKey());
        forwardProtectedRow = addRow(NaConfig.INSTANCE.getForwardProtectedAsCopy().getKey());
        exportDbRow = addRow("databaseExport");
        importDbRow = addRow("databaseImport");
        otherDividerRow = addRow();

        dangerHeaderRow = addRow("ayuDangerHeader");
        disableAllRow = addRow("ayuDisableAll");
        clearDbRow = addRow("ayuClearDatabase");
        dividerRow = addRow();
    }

    @Override
    protected String getActionBarTitle() {
        return getString(R.string.OEGeneralAyuMoments);
    }

    @Override
    public int getSearchGuid() {
        return 27000;
    }

    @Override
    public int getSearchIcon() {
        return R.drawable.ayu_ghost;
    }

    @Override
    public String getSearchPrefix() {
        return "OEAyu";
    }

    @Override
    protected String getKey() {
        return "exteraless_ayumoments";
    }

    @Override
    protected BaseListAdapter createAdapter(Context context) {
        return new ListAdapter(context);
    }

    @Override
    protected void onItemClick(View view, int position, float x, float y) {
        if (position == privacyPresetRow) {
            presentFragment(new QuickPrivacyModesActivity());
        } else if (position == ghostRow) {
            presentFragment(new GhostModeActivity());
        } else if (position == askStoryRow) {
            toggleAyuConfig(view, NaConfig.INSTANCE.getAskBeforeOpeningStory(), false);
        } else if (position == regexRow) {
            // Как в эталоне: тап по тексту ведёт в список фильтров, тап по переключателю — включает.
            boolean onSwitch = LocaleController.isRTL
                    ? x <= AndroidUtilities.dp(76)
                    : x >= view.getMeasuredWidth() - AndroidUtilities.dp(76);
            if (onSwitch) {
                toggleAyuConfig(view, NaConfig.INSTANCE.getRegexFiltersEnabled(), false);
            } else {
                presentFragment(new RegexFiltersSettingActivity());
            }
        } else if (position == saveEditsRow) {
            toggleAyuConfig(view, NaConfig.INSTANCE.getEnableSaveEditsHistory(), true);
        } else if (position == editedExceptionsModeRow) {
            showSaveExceptionsModeDialog(NaConfig.INSTANCE.getSaveEditedExceptionsMode(), editedExceptionsModeRow);
        } else if (position == saveInArchivedRow) {
            toggleAyuConfig(view, NaConfig.INSTANCE.getSaveInArchivedChats(), false);
        } else if (position == forwardProtectedRow) {
            toggleAyuConfig(view, NaConfig.INSTANCE.getForwardProtectedAsCopy(), false);
        } else if (position == exportDbRow) {
            AyuData.exportAyuDatabase(this);
        } else if (position == importDbRow) {
            openDatabasePicker();
        } else if (position == disableAllRow) {
            showDisableAllDialog();
        } else if (position == clearDbRow) {
            showClearAyuDatabaseDialog();
        }
    }

    /**
     * Убирает быстрые переключатели призрака. Раскладку меню трогаем только если она
     * уже своя: пункта нет в раскладке по умолчанию, а запись без нужды сделала бы
     * её кастомной и заморозила текущий состав.
     */
    private void removeGhostShortcuts() {
        PillStackConfig.setPillActive(PillType.GHOST.id, false);
        PillStackConfig.savePillsLayout();

        final int ghostId = MainMenuItem.GHOST_MODE.getId();
        final ArrayList<Integer> layout = MainMenuLayout.getLayoutMutable();
        if (layout.remove((Integer) ghostId)) {
            final ArrayList<Integer> hidden = MainMenuLayout.getHiddenItemsMutable();
            if (!hidden.contains(ghostId)) {
                hidden.add(ghostId);
            }
            MainMenuLayout.save(layout, hidden);
        }
    }

    private void openDatabasePicker() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("*/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(intent, DATABASE_IMPORT_REQUEST_CODE);
        } catch (Exception e) {
            BulletinFactory.of(this).createSimpleBulletin(R.raw.error, getString(R.string.ErrorOccurred)).show();
        }
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if (requestCode != DATABASE_IMPORT_REQUEST_CODE) {
            super.onActivityResultFragment(requestCode, resultCode, data);
            return;
        }
        if (resultCode == Activity.RESULT_OK && data != null && data.getData() != null) {
            AyuDatabaseImport.importFromUri(this, data.getData());
        }
    }

    private void showDisableAllDialog() {
        Context context = getParentActivity();
        if (context == null) {
            return;
        }
        new AlertDialog.Builder(context, getResourceProvider())
                .setTitle(getString(R.string.OEGeneralAyuMomentsDisableAll))
                .setMessage(getString(R.string.AreYouSure))
                .setPositiveButton(getString(R.string.OK), (dialog, which) -> disableAllFeatures())
                .setNegativeButton(getString(R.string.Cancel), (d, w) -> d.dismiss())
                .makeRed(AlertDialog.BUTTON_POSITIVE)
                .show();
    }

    private void disableAllFeatures() {
        for (ConfigItem config : AYU_FEATURE_CONFIGS) {
            if (config.Bool()) {
                config.setConfigBool(false);
            }
        }
        getUserConfig().setGhostPreferences(UserConfig.PRESENCE_AUTO, false);
        removeGhostShortcuts();
        rebuildRowsAndNotify();
    }

    private void rebuildRowsAndNotify() {
        updateRows();
        if (listAdapter != null) {
            listAdapter.notifyDataSetChanged();
        }
    }

    /** Заголовок берётся из ключа настройки — так же, как это делают ячейки NagramX. */
    private void bindAyuCheck(TextCheckCell cell, ConfigItem config, boolean divider) {
        cell.setTextAndCheck(getString(config.getKey()), config.Bool(), divider);
    }

    /** Переключает пункт AyuMoments; rebuild нужен там, где от него зависит состав строк. */
    private void toggleAyuConfig(View view, ConfigItem config, boolean affectsRows) {
        boolean enabled = config.toggleConfigBool();
        if (view instanceof TextCheckCell) {
            ((TextCheckCell) view).setChecked(enabled);
        }
        if (affectsRows) {
            rebuildRowsAndNotify();
        }
    }

    private void refreshAyuDataSize() {
        if (clearDbRow >= 0 && listAdapter != null) {
            listAdapter.notifyItemChanged(clearDbRow);
        }
    }

    private void showSaveExceptionsModeDialog(ConfigItem config, int row) {
        Context context = getParentActivity();
        if (context == null) {
            return;
        }
        String[] modes = {
                getString(R.string.SaveExceptionsAllExceptSelected),
                getString(R.string.SaveExceptionsOnlySelected)
        };
        new AlertDialog.Builder(context, getResourceProvider())
                .setTitle(getString(config.getKey()))
                .setItems(modes, (dialog, which) -> {
                    config.setConfigInt(which);
                    if (listAdapter != null) {
                        listAdapter.notifyItemChanged(row);
                    }
                })
                .setNegativeButton(getString(R.string.Cancel), null)
                .show();
    }

    private String getSaveExceptionsModeValue(ConfigItem config) {
        return getString(config.Int() == 1 ? R.string.SaveExceptionsOnlySelected : R.string.SaveExceptionsAllExceptSelected);
    }

    private void showClearAyuDatabaseDialog() {
        Context context = getParentActivity();
        if (context == null) {
            return;
        }
        new AlertDialog.Builder(context, getResourceProvider())
                .setTitle(getString(R.string.ClearMessageDatabase))
                .setMessage(getString(R.string.AreYouSure))
                .setPositiveButton(getString(R.string.Clear), (dialog, which) -> {
                    AlertDialog progressDialog = new AlertDialog(context, AlertDialog.ALERT_TYPE_SPINNER);
                    progressDialog.setCanCancel(false);
                    progressDialog.show();
                    Utilities.globalQueue.postRunnable(() -> {
                        AyuMessagesController.getInstance().clean();
                        AndroidUtilities.runOnUIThread(() -> {
                            progressDialog.dismiss();
                            BulletinFactory.of(this)
                                    .createSimpleBulletin(R.raw.done, getString(R.string.ClearMessageDatabaseNotification))
                                    .show();
                        });
                        AyuData.loadSizes(this::refreshAyuDataSize);
                    });
                })
                .setNegativeButton(getString(R.string.Cancel), (d, w) -> d.dismiss())
                .makeRed(AlertDialog.BUTTON_POSITIVE)
                .show();
    }

    private class ListAdapter extends BaseListAdapter {

        public ListAdapter(Context context) {
            super(context);
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position, boolean partial) {
            switch (holder.getItemViewType()) {
                case TYPE_HEADER: {
                    HeaderCell cell = (HeaderCell) holder.itemView;
                    if (position == headerRow) {
                        cell.setText(getString(R.string.OEAyuGhostHeader));
                    } else if (position == savingHeaderRow) {
                        cell.setText(getString(R.string.OEAyuSavingHeader));
                    } else if (position == otherHeaderRow) {
                        cell.setText(getString(R.string.OEAyuOtherHeader));
                    } else if (position == dangerHeaderRow) {
                        cell.setText(getString(R.string.OEAyuDangerHeader));
                    }
                    break;
                }
                case TYPE_CHECK: {
                    TextCheckCell cell = (TextCheckCell) holder.itemView;
                    cell.setEnabled(true, null);
                    cell.setIcon(0);
                    if (position == askStoryRow) {
                        cell.setTextAndValueAndCheck(
                                getString(R.string.AskBeforeOpeningStory),
                                getString(R.string.AskBeforeOpeningStoryNormal),
                                NaConfig.INSTANCE.getAskBeforeOpeningStory().Bool(), true, false);
                    } else if (position == regexRow) {
                        cell.setTextAndValueAndCheck(
                                getString(NaConfig.INSTANCE.getRegexFiltersEnabled().getKey()),
                                getString(R.string.RegexFiltersNotice),
                                NaConfig.INSTANCE.getRegexFiltersEnabled().Bool(), true, true);
                    } else if (position == saveEditsRow) {
                        bindAyuCheck(cell, NaConfig.INSTANCE.getEnableSaveEditsHistory(), true);
                    } else if (position == saveInArchivedRow) {
                        cell.setTextAndValueAndCheck(
                                getString(R.string.OEAyuSaveInArchived),
                                getString(R.string.OEAyuSaveInArchivedInfo),
                                NaConfig.INSTANCE.getSaveInArchivedChats().Bool(), true, false);
                    } else if (position == forwardProtectedRow) {
                        cell.setTextAndValueAndCheck(
                                getString(R.string.ForwardProtectedAsCopy),
                                getString(R.string.ForwardProtectedAsCopyInfo),
                                NaConfig.INSTANCE.getForwardProtectedAsCopy().Bool(), true, true);
                    }
                    break;
                }
                case TYPE_TEXT: {
                    TextCell cell = (TextCell) holder.itemView;
                    if (position == ghostRow) {
                        cell.setColors(Theme.key_windowBackgroundWhiteGrayIcon, Theme.key_windowBackgroundWhiteBlackText);
                        cell.setTextAndIcon(getString(R.string.GhostMode), R.drawable.ayu_ghost, true);
                    } else if (position == exportDbRow) {
                        cell.setColors(Theme.key_windowBackgroundWhiteGrayIcon, Theme.key_windowBackgroundWhiteBlackText);
                        cell.setTextAndIcon(getString(R.string.OEAyuDatabaseExport), R.drawable.msg_share, true);
                    } else if (position == importDbRow) {
                        cell.setColors(Theme.key_windowBackgroundWhiteGrayIcon, Theme.key_windowBackgroundWhiteBlackText);
                        cell.setTextAndIcon(getString(R.string.OEAyuDatabaseImport), R.drawable.msg_download, false);
                    } else if (position == disableAllRow) {
                        cell.setColors(Theme.key_text_RedRegular, Theme.key_text_RedBold);
                        cell.setTextAndIcon(getString(R.string.OEGeneralAyuMomentsDisableAll), R.drawable.msg_block, true);
                    }
                    break;
                }
                case TYPE_SETTINGS: {
                    TextSettingsCell cell = (TextSettingsCell) holder.itemView;
                    if (position == privacyPresetRow) {
                        cell.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
                        cell.setTextAndValue(getString(R.string.NM_QuickPrivacyModes), "", true);
                    } else if (position == editedExceptionsModeRow) {
                        ConfigItem config = NaConfig.INSTANCE.getSaveEditedExceptionsMode();
                        cell.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
                        cell.setTextAndValue(getString(config.getKey()), getSaveExceptionsModeValue(config), true);
                    } else if (position == clearDbRow) {
                        cell.setTextColor(getThemedColor(Theme.key_text_RedRegular));
                        cell.setTextAndValue(getString(R.string.ClearMessageDatabase),
                                AyuData.totalSize > 0 ? AndroidUtilities.formatFileSize(AyuData.totalSize) : "...", false);
                    }
                    break;
                }
                case TYPE_INFO_PRIVACY: {
                    TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                    if (position == dividerRow) {
                        cell.setText(getString(R.string.NM_QuickPrivacyModesInfo));
                        cell.setBackground(Theme.getThemedDrawable(mContext,
                                R.drawable.greydivider_bottom, Theme.key_windowBackgroundGrayShadow));
                    }
                    break;
                }
            }
        }

        @Override
        public int getItemViewType(int position) {
            if (position == headerRow || position == savingHeaderRow
                    || position == otherHeaderRow || position == dangerHeaderRow) {
                return TYPE_HEADER;
            } else if (position == ghostDividerRow || position == savingDividerRow
                    || position == otherDividerRow) {
                return TYPE_SHADOW;
            } else if (position == dividerRow) {
                return TYPE_INFO_PRIVACY;
            } else if (position == ghostRow || position == disableAllRow
                    || position == exportDbRow || position == importDbRow) {
                return TYPE_TEXT;
            } else if (position == privacyPresetRow || position == editedExceptionsModeRow
                    || position == clearDbRow) {
                return TYPE_SETTINGS;
            }
            return TYPE_CHECK;
        }
    }
}
