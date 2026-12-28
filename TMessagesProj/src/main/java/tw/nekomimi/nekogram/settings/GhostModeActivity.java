package tw.nekomimi.nekogram.settings;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.ContactsController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.PrivacyControlActivity;

public final class GhostModeActivity extends BaseNekoSettingsActivity {
    private final tw.nekomimi.nekogram.config.ConfigItem[] archive = {
            xyz.nextalone.nagram.NaConfig.INSTANCE.getEnableSaveDeletedMessages(),
            xyz.nextalone.nagram.NaConfig.INSTANCE.getSaveDeletedInPrivateChats(),
            xyz.nextalone.nagram.NaConfig.INSTANCE.getSaveDeletedInGroups(),
            xyz.nextalone.nagram.NaConfig.INSTANCE.getSaveDeletedInChannels()
    };
    private final int[] labels = {R.string.EnableSaveDeletedMessages, R.string.SaveDeletedInPrivateChats,
            R.string.SaveDeletedInGroups, R.string.SaveDeletedInChannels};
    private int archiveRow;
    private int offlineRow, onlineRow, typingRow, readsRow, storiesRow, infoRow, lastSeenRow;

    @Override
    protected void updateRows() {
        super.updateRows();
        offlineRow = addRow("LinkiGhostOffline");
        onlineRow = addRow("LinkiGhostOnline");
        typingRow = addRow("LinkiGhostHideTyping");
        readsRow = addRow("LinkiHideReads");
        storiesRow = addRow("LinkiHideStories");
        archiveRow = addRow("EnableSaveDeletedMessages");
        for (int i = 1; i < archive.length; i++) addRow(archive[i].getKey());
        infoRow = addRow();
        lastSeenRow = addRow("PrivacyLastSeen");
    }

    @Override
    protected String getActionBarTitle() {
        return getString(R.string.GhostMode);
    }

    @Override
    protected String getKey() {
        return "exteraless_ghost";
    }

    @Override
    public int getSearchGuid() {
        return 30200;
    }

    @Override
    public int getSearchIcon() {
        return R.drawable.ayu_ghost;
    }

    @Override
    protected void onItemClick(View view, int position, float x, float y) {
        UserConfig config = getUserConfig();
        if (position >= archiveRow && position < infoRow) {
            ((TextCheckCell) view).setChecked(archive[position - archiveRow].toggleConfigBool());
        } else if (position == lastSeenRow) {
            getContactsController().loadPrivacySettings();
            PrivacyControlActivity privacy = new PrivacyControlActivity(ContactsController.PRIVACY_RULES_TYPE_LASTSEEN, false);
            privacy.setCurrentAccount(currentAccount);
            presentFragment(privacy);
        } else if (position == readsRow || position == storiesRow) {
            config.setHiddenReceipts(config.hidesReads() ^ (position == readsRow),
                    config.hidesStories() ^ (position == storiesRow));
            listAdapter.notifyItemChanged(position);
        } else if (position == typingRow) {
            config.setGhostPreferences(config.getPresenceMode(), !config.isTypingHidden());
            ((TextCheckCell) view).setChecked(config.isTypingHidden());
        } else if (position == offlineRow || position == onlineRow) {
            int target = position == offlineRow ? UserConfig.PRESENCE_OFFLINE : UserConfig.PRESENCE_ONLINE;
            config.setGhostPreferences(config.getPresenceMode() == target ? UserConfig.PRESENCE_AUTO : target,
                    config.isTypingHidden());
            listAdapter.notifyItemRangeChanged(offlineRow, 2);
        }
    }

    @Override
    protected BaseListAdapter createAdapter(Context context) {
        return new BaseListAdapter(context) {
            @Override
            public int getItemViewType(int position) {
                if (position == infoRow) return TYPE_INFO_PRIVACY;
                if (position == lastSeenRow) return TYPE_TEXT;
                return TYPE_CHECK;
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position, boolean partial) {
                UserConfig config = getUserConfig();
                if (position == infoRow) {
                    ((TextInfoPrivacyCell) holder.itemView).setText(getString(R.string.LinkiGhostInfo));
                } else if (position == lastSeenRow) {
                    ((TextCell) holder.itemView).setTextAndIcon(getString(R.string.PrivacyLastSeen), R.drawable.msg_settings, false);
                } else {
                    TextCheckCell cell = (TextCheckCell) holder.itemView;
                    if (position >= archiveRow && position < infoRow) {
                        int index = position - archiveRow;
                        cell.setTextAndCheck(getString(labels[index]), archive[index].Bool(), position + 1 < infoRow);
                    } else if (position == readsRow || position == storiesRow) {
                        boolean reads = position == readsRow;
                        cell.setTextAndCheck(getString(reads ? R.string.LinkiHideReads : R.string.LinkiHideStories),
                                reads ? config.hidesReads() : config.hidesStories(), reads);
                    } else if (position == typingRow) {
                        cell.setTextAndCheck(getString(R.string.LinkiGhostHideTyping), config.isTypingHidden(), false);
                    } else {
                        boolean offline = position == offlineRow;
                        cell.setTextAndValueAndCheck(
                                getString(offline ? R.string.LinkiGhostOffline : R.string.LinkiGhostOnline),
                                getString(offline ? R.string.LinkiGhostOfflineInfo : R.string.LinkiGhostOnlineInfo),
                                config.getPresenceMode() == (offline ? UserConfig.PRESENCE_OFFLINE : UserConfig.PRESENCE_ONLINE),
                                true, true);
                    }
                }
            }
        };
    }
}
