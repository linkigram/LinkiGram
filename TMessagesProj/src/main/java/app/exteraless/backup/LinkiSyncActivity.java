package app.exteraless.backup;

import android.content.Context;
import android.text.InputType;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.EditText;
import android.widget.ProgressBar;
import java.text.DateFormat;
import java.util.Date;
import java.util.function.Consumer;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.*;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Cells.TextCheckCell;
import app.nimarkogram.messenger.appearance.MaterialYou;
import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

public final class LinkiSyncActivity extends BaseFragment {
    private static final int[] LABELS = {R.string.LSGeneral, R.string.LSLook, R.string.LSMotion,
            R.string.LSPlayer, R.string.GhostMode};
    private LinearLayout list;
    private LinkiSync sync;
    private boolean you;

    public LinkiSyncActivity(int account) { setCurrentAccount(account); }

    @Override public View createView(Context context) {
        actionBar.setTitle(getString(R.string.LinkiSync));
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) { if (id == -1) finishFragment(); }
        });
        ScrollView scroll = new ScrollView(context);
        scroll.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        you = MaterialYou.enabled();
        int inset = dp(you ? 16 : 0);
        list.setPadding(inset, dp(12), inset, dp(36));
        scroll.addView(list);
        fragmentView = scroll;
        sync = LinkiSync.get(currentAccount);
        sync.observer = this::render;
        render();
        if (!sync.busy) sync.refresh(false);
        return scroll;
    }

    @Override public void onFragmentDestroy() {
        if (sync != null) sync.observer = null;
        list = null;
        super.onFragmentDestroy();
    }

    private void label(String text, boolean title) {
        TextView view = new TextView(list.getContext());
        view.setText(text);
        view.setTextColor(getThemedColor(title ? Theme.key_windowBackgroundWhiteBlueText : Theme.key_windowBackgroundWhiteBlackText));
        view.setPadding(dp(18), dp(14), dp(18), dp(14));
        view.setTextSize(title ? 19 : 15);
        if (you) (title ? MaterialYou.Type.TITLE_LARGE : MaterialYou.Type.BODY_MEDIUM).apply(view);
        if (title) view.setBackground(Theme.createRoundRectDrawable(dp(you ? 28 : 0), getThemedColor(Theme.key_windowBackgroundWhite)));
        list.addView(view);
    }

    private void row(View cell, Runnable action) {
        cell.setBackground(Theme.createRoundRectDrawable(dp(you ? 16 : 0), getThemedColor(Theme.key_windowBackgroundWhite)));
        cell.setOnClickListener(v -> { if (!sync.busy) action.run(); });
        cell.setEnabled(!sync.busy);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(you ? 3 : 1);
        list.addView(cell, params);
    }

    private void button(String text, Runnable action) {
        TextCell cell = new TextCell(list.getContext());
        cell.setText(text, false);
        row(cell, action);
    }

    private void toggle(int text, String key, Runnable action) {
        TextCheckCell cell = new TextCheckCell(list.getContext());
        cell.setTextAndCheck(getString(text), sync.enabled(key), false);
        row(cell, action);
    }

    private String summary(LinkiSync.Item item) {
        return DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                .format(new Date(item.message().date * 1000L)) + " · " + AndroidUtilities.formatFileSize(item.document().size)
                + (item.encrypted() ? " 🔒" : "");
    }

    private void render() {
        if (list == null) return;
        list.removeAllViews();
        label(getString(R.string.LSMotto), true);
        label(getString(sync.status) + "\n" + (sync.history.isEmpty() ? getString(R.string.LSEmpty) : summary(sync.history.get(0))), false);
        if (sync.busy) list.addView(new ProgressBar(list.getContext(), null, android.R.attr.progressBarStyleHorizontal) {{
            setIndeterminate(true);
        }});
        label(getString(R.string.LSWarning), false);
        button(getString(R.string.LSCreate), () -> {
            if (sync.locked()) password(key -> { sync.encryption(key); sync.backup(); });
            else if (sync.status == R.string.SyncConflict) confirm(R.string.SyncConflict, sync::backup);
            else sync.backup();
        });
        if (!sync.history.isEmpty()) button(getString(R.string.LSRestore), () -> inspect(sync.history.get(0)));
        toggle(R.string.LSAuto, "auto", () -> sync.toggle("auto"));
        toggle(R.string.LSEncrypt, "encrypt", () -> {
            if (!sync.enabled("encrypt") || sync.locked()) password(sync::encryption);
            else confirm(R.string.LSPlain, () -> sync.encryption(null));
        });
        toggle(R.string.LSPrune, "prune", () -> {
            if (sync.enabled("prune")) sync.toggle("prune");
            else confirm(R.string.LSPruneConfirm, () -> sync.toggle("prune"));
        });
        label(getString(R.string.LSGroups), true);
        for (int i = 0; i < LABELS.length; i++) {
            String key = SyncArchive.GROUPS.get(i);
            toggle(LABELS[i], key, () -> sync.toggle(key));
        }
        label(getString(R.string.LSHistory), true);
        button(getString(R.string.LSRefresh), () -> sync.refresh(false));
        for (var item : sync.history) button(summary(item), () -> inspect(item));
    }

    private AlertDialog.Builder dialog() {
        return new AlertDialog.Builder(getParentActivity(), getResourceProvider()).setTitle(getString(R.string.LinkiSync))
                .setNegativeButton(getString(R.string.Cancel), null);
    }

    private void confirm(int text, Runnable action) {
        showDialog(dialog().setMessage(getString(text)).setPositiveButton(getString(R.string.OK), (d, i) -> action.run()).create());
    }

    private void password(Consumer<char[]> action) {
        EditText input = new EditText(getParentActivity());
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        input.setSaveEnabled(false);
        showDialog(dialog().setMessage(getString(R.string.LSPassword)).setView(input)
                .setPositiveButton(getString(R.string.OK), (d, i) -> {
                    if (input.length() < 8) { password(action); return; }
                    char[] key = new char[input.length()];
                    input.getText().getChars(0, key.length, key, 0);
                    input.getText().clear();
                    action.accept(key);
                }).create());
    }

    private void inspect(LinkiSync.Item row) {
        if (row.encrypted()) password(key -> sync.inspect(row, key, this::details));
        else sync.inspect(row, null, this::details);
    }

    private void details(LinkiSync.Verified verified) {
        if (list == null || getParentActivity() == null) return;
        var manifest = verified.backup().manifest();
        StringBuilder text = new StringBuilder(summary(verified.item())).append("\nLinkiGram ")
                .append(manifest.get("app").getAsString()).append("\n").append(manifest.get("device").getAsString());
        for (int i = 0; i < LABELS.length; i++) {
            String group = SyncArchive.GROUPS.get(i);
            if (verified.backup().data().containsKey(group)) text.append(sync.enabled(group) ? "\n✓ " : "\n– ").append(getString(LABELS[i]));
        }
        showDialog(dialog().setMessage(text).setPositiveButton(getString(R.string.LSRestore),
                (d, i) -> confirm(R.string.LSConfirm, () -> sync.restore(verified)))
                .setNeutralButton(getString(R.string.Delete), (d, i) -> confirm(R.string.LSRemove, () -> sync.delete(verified))).create());
    }
}

