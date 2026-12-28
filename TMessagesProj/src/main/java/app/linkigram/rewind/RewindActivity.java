package app.linkigram.rewind;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.LayoutHelper;

import java.util.ArrayList;

import app.exteraless.motion.LinkiMotion;
import app.nimarkogram.messenger.appearance.MaterialYou;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

final class RewindActivity extends BaseFragment implements RewindAnalysis.Listener {
    private final RewindStore store;
    private final int year;
    private boolean refresh, online;
    private FrameLayout root;
    private RewindLoading loading;
    private RewindViewer viewer;
    private RewindAnalysis job;
    private RewindExport exporter;
    private YearReport report;
    private boolean resumed, saved;
    private int page;
    private long started;

    RewindActivity(int account, int year, boolean refresh, boolean online) {
        setCurrentAccount(account);
        store = new RewindStore(account);
        this.year = year;
        this.refresh = refresh;
        this.online = online;
    }

    @Override public boolean isSwipeBackEnabled(MotionEvent event) { return false; }
    @Override public boolean isLightStatusBar() { return !Theme.isCurrentThemeDark(); }

    @Override public View createView(Context context) {
        actionBar.setAddToContainer(false);
        root = new FrameLayout(context);
        fragmentView = root;
        if (report != null) {
            showReport();
        } else {
            if (store.prefs().getInt(RewindStore.PENDING, 0) == year) refresh = true;
            prepare(refresh, online);
        }
        return root;
    }

    private void prepare(boolean force, boolean network) {
        if (job != null) job.cancel();
        if (viewer != null) viewer.foreground(false);
        viewer = null;
        report = null;
        refresh = force;
        online = false; // Recreating the view never silently grants network access.
        root.removeAllViews();
        page = !force && store.prefs().getInt("rewind.pageYear", 0) == year ?
                store.prefs().getInt("rewind.page", 0) : 0;
        ScrollView scroll = new ScrollView(root.getContext());
        scroll.setFillViewport(true);
        loading = new RewindLoading(root.getContext(), this::close);
        scroll.addView(loading, new ScrollView.LayoutParams(-1, -2));
        root.addView(scroll, LayoutHelper.createFrame(-1, -1));
        started = SystemClock.uptimeMillis();
        job = new RewindAnalysis(store, year, this);
        job.start(force, network);
    }

    private void close() {
        if (job != null) job.cancel();
        job = null;
        finishFragment();
    }

    @Override public void progress(RewindAnalysis.Stage stage, int percent) {
        if (loading != null) loading.update(stage, percent);
    }

    @Override public void ready(YearReport result, boolean cached, boolean saved) {
        this.saved = saved;
        progress(RewindAnalysis.Stage.SAVE, 100);
        RewindAnalysis source = job;
        long delay = cached || !LinkiMotion.active(LinkiMotion.Key.MICRO) ? 0 :
                Math.max(0, 750 - (SystemClock.uptimeMillis() - started));
        AndroidUtilities.runOnUIThread(() -> {
            if (job != source || !store.valid() || isFinished || root == null) return;
            job = null;
            report = result;
            showReport();
            long wait = result.floodUntil - System.currentTimeMillis();
            if (wait > 0) toast(formatString(R.string.RewindWait, (wait + 999) / 1000));
            else if (result.historyError || result.musicError || result.localError) toast(getString(R.string.RewindPartial));
            else if (!saved) toast(getString(R.string.RewindUnsaved));
        }, delay);
    }

    private void showReport() {
        loading = null;
        if (report.title() == null) {
            message(getString(R.string.RewindEmpty));
            return;
        }
        if (viewer != null) page = viewer.index();
        viewer = new RewindViewer(root.getContext(), this, new RewindDeck(currentAccount, report), page);
        viewer.foreground(resumed);
        root.removeAllViews();
        root.addView(viewer, LayoutHelper.createFrame(-1, -1));
        MaterialYou.reveal(viewer);
        RewindStore.queue().postRunnable(() -> store.cleanExports(System.currentTimeMillis() - 86400000L));
    }

    @Override public void failed() {
        job = null;
        loading = null;
        message(getString(R.string.ErrorOccurred));
    }

    private void message(String text) {
        root.removeAllViews();
        Context context = root.getContext();
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        LinearLayout body = new LinearLayout(context);
        body.setGravity(Gravity.CENTER);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(24), AndroidUtilities.statusBarHeight + dp(12), dp(24), dp(18));
        int ink = getThemedColor(Theme.key_windowBackgroundWhiteBlackText);
        int surface = getThemedColor(Theme.key_windowBackgroundWhite);
        int primary = RewindArt.legible(getThemedColor(Theme.key_windowBackgroundWhiteBlueText), surface);
        scroll.setBackgroundColor(surface);
        body.addView(RewindUi.label(context, getString(R.string.LinkiRewind) + " " + year, ink, MaterialYou.Type.HEADLINE_LARGE));
        body.addView(RewindUi.label(context, text, ink, MaterialYou.Type.BODY_LARGE),
                LayoutHelper.createLinear(-1, -2, 0, 18, 0, 22));
        body.addView(RewindUi.button(context, R.string.RewindRefresh, primary, RewindArt.legible(surface, primary),
                v -> prepare(true, false)));
        body.addView(RewindUi.button(context, R.string.RewindOnline, surface, primary,
                v -> RewindSettings.confirm(this, () -> prepare(true, true))));
        body.addView(RewindUi.button(context, R.string.Close, surface, ink, v -> close()));
        scroll.addView(body, new ScrollView.LayoutParams(-1, -2));
        root.addView(scroll, LayoutHelper.createFrame(-1, -1));
    }

    void toast(String message) {
        if (getParentActivity() != null && !isFinished) {
            Toast.makeText(getParentActivity(), message, Toast.LENGTH_LONG).show();
        }
    }

    void menu() {
        if (viewer == null || !store.valid()) return;
        ArrayList<CharSequence> labels = new ArrayList<>();
        ArrayList<Runnable> actions = new ArrayList<>();
        if (viewer.card().kind == RewindDeck.Kind.LETTER) {
            labels.add(getString(R.string.ShowInChat));
            actions.add(() -> {
                ChatActivity chat = ChatActivity.of(report.longestDialog, report.longestMessage);
                chat.setCurrentAccount(currentAccount);
                if (MessagesController.getInstance(currentAccount).checkCanOpenChat(chat.getArguments(), this)) {
                    presentFragment(chat);
                }
            });
        }
        labels.add(getString(R.string.RewindSummary));
        actions.add(() -> viewer.summary());
        labels.add(getString(R.string.RewindRefresh));
        actions.add(() -> prepare(true, false));
        labels.add(getString(R.string.RewindOnline));
        actions.add(() -> RewindSettings.confirm(this, () -> prepare(true, true)));
        if (RewindStory.visible(currentAccount)) {
            labels.add(getString(R.string.RewindHide));
            actions.add(() -> RewindStory.hide(this));
        }
        labels.add(getString(R.string.LinkiRewind));
        actions.add(() -> presentFragment(new RewindSettings(currentAccount)));
        String description = getString(R.string.RewindSource) + "\n" + viewer.deck.source + " · " + viewer.deck.snapshot;
        if (!saved) description += "\n" + getString(R.string.RewindUnsaved);
        showDialog(new BottomSheet.Builder(getParentActivity()).setTitle(description).setTitleMultipleLines(true)
                .setItems(labels.toArray(new CharSequence[0]), (dialog, index) -> actions.get(index).run()).create());
    }

    void share() {
        if (viewer == null || !store.valid()) return;
        if (exporter == null) exporter = new RewindExport(this, store);
        exporter.show(viewer);
    }

    @Override public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        super.onActivityResultFragment(requestCode, resultCode, data);
        if (exporter != null) exporter.onResult(requestCode, resultCode, data);
    }

    @Override public void onResume() {
        super.onResume();
        resumed = true;
        if (!store.valid()) {
            AndroidUtilities.runOnUIThread(this::close);
        } else if (viewer != null) {
            viewer.foreground(true);
        }
    }

    @Override protected void onDialogDismiss(Dialog dialog) {
        super.onDialogDismiss(dialog);
        if (viewer != null) viewer.postInvalidateOnAnimation();
    }

    @Override public void onPause() {
        resumed = false;
        if (viewer != null) {
            viewer.foreground(false);
            page = viewer.index();
            if (saved && store.collecting()) {
                store.prefs().edit().putInt("rewind.pageYear", year).putInt("rewind.page", page).apply();
            }
        }
        super.onPause();
    }

    @Override public void onFragmentDestroy() {
        if (job != null) job.cancel();
        job = null;
        if (store.valid()) store.prefs().edit().remove("rewind.pageYear").remove("rewind.page").apply();
        root = null;
        viewer = null;
        loading = null;
        super.onFragmentDestroy();
    }
}
