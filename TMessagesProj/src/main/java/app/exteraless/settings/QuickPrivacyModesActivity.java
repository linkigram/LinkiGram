package app.exteraless.settings;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.radolyn.ayugram.utils.AyuPrivacyPreset;

import org.telegram.messenger.R;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextRadioCell;
import org.telegram.ui.Components.BulletinFactory;

import tw.nekomimi.nekogram.settings.BaseNekoSettingsActivity;

public final class QuickPrivacyModesActivity extends BaseNekoSettingsActivity {
    private static final AyuPrivacyPreset[] PRESETS = AyuPrivacyPreset.values();
    private int firstPresetRow;
    private int infoRow;

    @Override
    protected void updateRows() {
        super.updateRows();
        firstPresetRow = addRow("NM_PresetNormal");
        addRow("NM_PresetGhost");
        addRow("NM_PresetParanoia");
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
                return position == infoRow ? TYPE_INFO_PRIVACY : TYPE_RADIO;
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position, boolean partial) {
                if (position == infoRow) {
                    ((TextInfoPrivacyCell) holder.itemView).setText(getString(R.string.NM_QuickPrivacyModesInfo));
                    return;
                }
                AyuPrivacyPreset preset = PRESETS[position - firstPresetRow];
                int description = switch (preset) {
                    case NORMAL -> R.string.NM_PresetNormalDescription;
                    case INVISIBLE -> R.string.NM_PresetGhostDescription;
                    case PARANOIA -> R.string.NM_PresetParanoiaDescription;
                };
                ((TextRadioCell) holder.itemView).setTextAndValueAndCheck(getString(preset.title), getString(description),
                        preset == AyuPrivacyPreset.current(), true, position + 1 < infoRow);
            }
        };
    }

    @Override
    protected void onItemClick(View view, int position, float x, float y) {
        int selected = position - firstPresetRow;
        if (selected < 0 || selected >= PRESETS.length) return;
        PRESETS[selected].apply();
        listAdapter.notifyItemRangeChanged(firstPresetRow, PRESETS.length);
        BulletinFactory.of(this).createSimpleBulletin(R.raw.done, getString(R.string.NM_QuickPrivacyModesApplied)).show();
    }
}
