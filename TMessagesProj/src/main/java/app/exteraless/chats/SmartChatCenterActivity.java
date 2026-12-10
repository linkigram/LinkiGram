package app.exteraless.chats;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.view.View;

import org.telegram.messenger.DialogObject;
import org.telegram.messenger.R;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;

import java.util.ArrayList;

import app.exteraless.ai.ui.AiSettingsActivity;
import app.exteraless.ai.ui.ChatSummary;

public final class SmartChatCenterActivity extends BaseFragment {
    private static final int AI_SETTINGS = -100;
    private UniversalRecyclerView listView;

    public SmartChatCenterActivity(int account) {
        currentAccount = account;
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(getString(R.string.LinkiSmartCenter));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) finishFragment();
            }
        });
        listView = new UniversalRecyclerView(this, this::fillItems, this::onItemClick, null);
        actionBar.setAdaptiveBackground(listView);
        return fragmentView = listView;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (listView != null) listView.adapter.update(true);
    }

    private void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asButton(AI_SETTINGS, getString(R.string.LinkiAISettings)));
        items.add(UItem.asShadow(getString(R.string.LinkiSmartCenterInfo)));
        ArrayList<UItem> mentions = new ArrayList<>();
        ArrayList<UItem> unread = new ArrayList<>();
        int rowId = 0;
        for (TLRPC.Dialog dialog : getMessagesController().getAllDialogs()) {
            if (DialogObject.isEncryptedDialog(dialog.id) || dialog.id == 0 || dialog instanceof TLRPC.TL_dialogFolder) continue;
            boolean hasMentions = dialog.unread_mentions_count > 0;
            int count = hasMentions ? dialog.unread_mentions_count : dialog.unread_count;
            if (count <= 0 && !dialog.unread_mark) continue;
            UItem item = UItem.asButton(++rowId, DialogObject.getName(currentAccount, dialog.id),
                    count > 0 ? Integer.toString(count) : "");
            item.object = dialog.id;
            (hasMentions ? mentions : unread).add(item);
        }
        items.add(UItem.asHeader(getString(R.string.LinkiSmartMentions)));
        if (mentions.isEmpty()) items.add(UItem.asShadow(getString(R.string.LinkiSmartEmpty)));
        else items.addAll(mentions);
        items.add(UItem.asHeader(getString(R.string.LinkiSmartUnread)));
        if (unread.isEmpty()) items.add(UItem.asShadow(getString(R.string.LinkiSmartEmpty)));
        else items.addAll(unread);
    }

    private void onItemClick(UItem item, View view, int position, float x, float y) {
        if (item.id == AI_SETTINGS) {
            presentFragment(new AiSettingsActivity());
        } else if (item.object instanceof Long dialog && getParentActivity() != null) {
            if (getMessagesController().isPeerNoForwards(dialog)) {
                presentFragment(ChatActivity.of(dialog));
                return;
            }
            showDialog(new AlertDialog.Builder(getParentActivity(), getResourceProvider())
                    .setTitle(DialogObject.getName(currentAccount, dialog))
                    .setItems(new String[]{getString(R.string.LinkiSmartOpen), getString(R.string.LinkiSmartSummarize)}, (d, which) -> {
                        if (which == 0) presentFragment(ChatActivity.of(dialog));
                        else ChatSummary.show(this, dialog);
                    }).create());
        }
    }
}
