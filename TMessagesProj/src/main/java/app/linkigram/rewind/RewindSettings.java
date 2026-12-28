package app.linkigram.rewind;

import android.content.SharedPreferences;
import android.view.View;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.TreeSet;

import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

public final class RewindSettings extends UniversalFragment {
    private static final int OPEN = 1, SHOW = 2, COLLECT = 3, REFRESH = 4, ONLINE = 5, ERASE = 6, ARCHIVE = 7;

    public RewindSettings(int account) {
        setCurrentAccount(account);
    }

    @Override protected CharSequence getTitle() {
        return getString(R.string.LinkiRewind);
    }

    @Override protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        RewindStore store = new RewindStore(currentAccount);
        items.add(UItem.asButton(OPEN, R.drawable.msg_stories_archive, getString(R.string.RewindOpen),
                String.valueOf(RewindStory.year())));
        items.add(UItem.asButton(ARCHIVE, R.drawable.msg_calendar, getString(R.string.RewindArchive)));
        items.add(UItem.asCheck(SHOW, getString(R.string.RewindShow))
                .setChecked(store.prefs().getBoolean(RewindStore.SHOW, true)));
        items.add(UItem.asShadow(getString(R.string.RewindSeason)));
        items.add(UItem.asButton(REFRESH, R.drawable.msg_retry, getString(R.string.RewindRefresh)));
        items.add(UItem.asButton(ONLINE, R.drawable.msg_discussion, getString(R.string.RewindOnline)));
        items.add(UItem.asShadow(getString(R.string.RewindSource)));
        items.add(UItem.asCheck(COLLECT, getString(R.string.RewindCollect)).setChecked(store.collecting()));
        items.add(UItem.asShadow(getString(R.string.RewindPrivacy)));
        items.add(UItem.asButton(ERASE, R.drawable.msg_delete, getString(R.string.RewindErase)).red());
        items.add(UItem.asShadow());
    }

    @Override public void onResume() {
        super.onResume();
        if (listView != null) listView.adapter.update(false);
    }

    @Override protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }

    @Override protected void onClick(UItem item, View view, int position, float x, float y) {
        RewindStore store = new RewindStore(currentAccount);
        SharedPreferences prefs = store.prefs();
        switch (item.id) {
            case OPEN:
                RewindStory.open(this);
                break;
            case ARCHIVE:
                archive(store);
                break;
            case SHOW:
                RewindStory.setVisible(currentAccount, !prefs.getBoolean(RewindStore.SHOW, true));
                listView.adapter.update(true);
                break;
            case COLLECT:
                boolean collect = !store.collecting();
                if (!collect) RewindPlayback.stop(currentAccount);
                prefs.edit().putBoolean(RewindStore.COLLECT, collect).apply();
                listView.adapter.update(true);
                break;
            case REFRESH:
                presentFragment(new RewindActivity(currentAccount, RewindStory.year(), true, false));
                break;
            case ONLINE:
                confirm(this, () -> presentFragment(new RewindActivity(currentAccount, RewindStory.year(), true, true)));
                break;
            case ERASE:
                showDialog(new AlertDialog.Builder(getParentActivity())
                        .setTitle(getString(R.string.RewindErase))
                        .setMessage(getString(R.string.RewindEraseInfo))
                        .setNegativeButton(getString(R.string.Cancel), null)
                        .setPositiveButton(getString(R.string.Delete), (d, which) -> {
                            RewindPlayback.stop(currentAccount);
                            prefs.edit().putBoolean(RewindStore.COLLECT, false).apply();
                            listView.adapter.update(true);
                            store.erase(() -> toast(R.string.Done), () -> toast(R.string.ErrorOccurred));
                        }).create());
                break;
        }
    }

    private void toast(int resource) {
        if (getParentActivity() != null && !isFinished) {
            Toast.makeText(getParentActivity(), getString(resource), Toast.LENGTH_SHORT).show();
        }
    }

    private void archive(RewindStore store) {
        RewindStore.queue().postRunnable(() -> {
            TreeSet<Integer> years = new TreeSet<>(java.util.Collections.reverseOrder());
            try {
                years.addAll(store.years());
            } catch (RuntimeException e) {
                AndroidUtilities.runOnUIThread(() -> toast(R.string.ErrorOccurred));
                return;
            }
            int current = new GregorianCalendar().get(Calendar.YEAR);
            years.add(current);
            years.add(current - 1);
            int pending = store.prefs().getInt(RewindStore.PENDING, 0);
            if (pending > 0) years.add(pending);
            String[] labels = new String[years.size()];
            int i = 0;
            for (int year : years) labels[i++] = String.valueOf(year);
            AndroidUtilities.runOnUIThread(() -> {
                if (!store.valid() || getParentActivity() == null || !isLastFragment()) return;
                showDialog(new AlertDialog.Builder(getParentActivity())
                        .setTitle(getString(R.string.RewindArchive))
                        .setItems(labels, (dialog, which) -> presentFragment(new RewindActivity(currentAccount,
                                Integer.parseInt(labels[which]), false, false)))
                        .setNegativeButton(getString(R.string.Cancel), null).create());
            });
        });
    }

    static void confirm(BaseFragment fragment, Runnable start) {
        RewindStore store = new RewindStore(fragment.getCurrentAccount());
        long wait = store.prefs().getLong(RewindStore.FLOOD, 0) - System.currentTimeMillis();
        AlertDialog.Builder dialog = new AlertDialog.Builder(fragment.getParentActivity())
                .setTitle(getString(R.string.RewindOnline));
        if (wait > 0) {
            dialog.setMessage(formatString(R.string.RewindWait, (wait + 999) / 1000))
                    .setPositiveButton(getString(R.string.OK), null);
        } else {
            dialog.setMessage(formatString(R.string.RewindConsent, HistoryWindow.CHATS,
                            HistoryWindow.PAGE_SIZE * HistoryWindow.PAGES))
                    .setNegativeButton(getString(R.string.Cancel), null)
                    .setPositiveButton(getString(R.string.RewindRefresh), (d, which) -> start.run());
        }
        fragment.showDialog(dialog.create());
    }
}
