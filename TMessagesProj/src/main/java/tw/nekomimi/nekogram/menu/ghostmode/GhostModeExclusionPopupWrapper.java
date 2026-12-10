package tw.nekomimi.nekogram.menu.ghostmode;

import static org.telegram.messenger.LocaleController.getString;

import com.radolyn.ayugram.utils.AyuGhostPreferences;

import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.ActionBarMenuSubItem;
import org.telegram.ui.ActionBar.ActionBarPopupWindow;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.PopupSwipeBackLayout;

public class GhostModeExclusionPopupWrapper {

    private final int account;
    private final long owner;
    private final long chatId;
    private final ActionBarMenuSubItem defaultItem;
    private final ActionBarMenuSubItem readExclusionItem;
    private final ActionBarMenuSubItem typingExclusionItem;
    public ActionBarPopupWindow.ActionBarPopupWindowLayout windowLayout;

    public GhostModeExclusionPopupWrapper(BaseFragment fragment, PopupSwipeBackLayout swipeBackLayout, long chatId, Theme.ResourcesProvider resourcesProvider) {
        var context = fragment.getParentActivity();
        windowLayout = new ActionBarPopupWindow.ActionBarPopupWindowLayout(context, 0, resourcesProvider, ActionBarPopupWindow.ActionBarPopupWindowLayout.FLAG_USE_SWIPEBACK);
        windowLayout.setFitItems(true);
        this.chatId = chatId;
        account = fragment.getCurrentAccount();
        owner = UserConfig.getInstance(account).getClientUserId();

        if (swipeBackLayout != null) {
            var backItem = ActionBarMenuItem.addItem(windowLayout, R.drawable.msg_arrow_back, getString(R.string.Back), false, resourcesProvider);
            backItem.setOnClickListener(view -> swipeBackLayout.closeForeground());
            ActionBarMenuItem.addColoredGap(windowLayout, resourcesProvider);
        }

        defaultItem = ActionBarMenuItem.addItem(windowLayout, 0, getString(R.string.Default), true, resourcesProvider);
        defaultItem.setChecked(!AyuGhostPreferences.isTypingExcluded(account, chatId) && !AyuGhostPreferences.isReadExcluded(account, chatId));
        defaultItem.setOnClickListener(view -> {
            if (!isCurrentAccount()) return;
            AyuGhostPreferences.resetChatExclusions(account, chatId);
            updateItems();
        });

        readExclusionItem = ActionBarMenuItem.addItem(windowLayout, 0, getString(R.string.GhostModeExcludeRead), true, resourcesProvider);
        readExclusionItem.setChecked(AyuGhostPreferences.isReadExcluded(account, chatId));
        readExclusionItem.setOnClickListener(view -> {
            if (!isCurrentAccount()) return;
            AyuGhostPreferences.setGhostModeReadExclusion(account, chatId, !AyuGhostPreferences.isReadExcluded(account, chatId));
            updateItems();
        });

        typingExclusionItem = ActionBarMenuItem.addItem(windowLayout, 0, getString(R.string.GhostModeExcludeTyping), true, resourcesProvider);
        typingExclusionItem.setChecked(AyuGhostPreferences.isTypingExcluded(account, chatId));
        typingExclusionItem.setOnClickListener(view -> {
            if (!isCurrentAccount()) return;
            AyuGhostPreferences.setGhostModeTypingExclusion(account, chatId, !AyuGhostPreferences.isTypingExcluded(account, chatId));
            updateItems();
        });
    }

    private boolean isCurrentAccount() {
        return owner != 0 && UserConfig.getInstance(account).getClientUserId() == owner;
    }

    public void updateItems() {
        boolean readExcluded = AyuGhostPreferences.isReadExcluded(account, chatId);
        boolean typingExcluded = AyuGhostPreferences.isTypingExcluded(account, chatId);

        defaultItem.setChecked(!typingExcluded && !readExcluded);
        readExclusionItem.setChecked(readExcluded);
        typingExclusionItem.setChecked(typingExcluded);

    }
}
