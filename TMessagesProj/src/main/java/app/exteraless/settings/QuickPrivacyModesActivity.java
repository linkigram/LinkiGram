package app.exteraless.settings;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.R;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.PrivacySettingsActivity;

import tw.nekomimi.nekogram.settings.BaseNekoSettingsActivity;
import tw.nekomimi.nekogram.settings.GhostModeActivity;

public final class QuickPrivacyModesActivity extends BaseNekoSettingsActivity {
    private int ghostRow;
    private int privacyRow;
    private int infoRow;

    @Override
    protected void updateRows() {
        super.updateRows();
        ghostRow = addRow("GhostMode");
        privacyRow = addRow("PrivacySettings");
        infoRow = addRow();
    }

    @Override
    protected String getActionBarTitle() {
        return getString(R.string.NM_QuickPrivacyModes);
    }

    @Override
    protected String getKey() {
        return "exteraless_quick_privacy";
    }

    @Override
    public int getSearchGuid() {
        return 30100;
    }

    @Override
    public int getSearchIcon() {
        return R.drawable.ayu_ghost;
    }

    @Override
    protected BaseListAdapter createAdapter(Context context) {
        return new BaseListAdapter(context) {
            @Override
            public int getItemViewType(int position) {
                return position == infoRow ? TYPE_INFO_PRIVACY : TYPE_TEXT;
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position, boolean partial) {
                if (position == infoRow) {
                    ((TextInfoPrivacyCell) holder.itemView).setText(getString(R.string.NM_QuickPrivacyModesInfo));
                    return;
                }
                boolean ghost = position == ghostRow;
                ((TextCell) holder.itemView).setTextAndIcon(
                        getString(ghost ? R.string.GhostMode : R.string.PrivacySettings),
                        ghost ? R.drawable.ayu_ghost : R.drawable.msg_settings, ghost);
            }
        };
    }

    @Override
    protected void onItemClick(View view, int position, float x, float y) {
        if (position == ghostRow) presentFragment(new GhostModeActivity());
        else if (position == privacyRow) presentFragment(new PrivacySettingsActivity());
    }
}
