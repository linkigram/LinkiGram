package org.telegram.tgnet;

import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.tl.TL_account;
import org.telegram.tgnet.tl.TL_stories;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

// Request coverage based on Exteraless/AyuGram AyuGhostUtils (GPLv3).
public final class GhostRequests {
    private static final Set<TLObject> explicit = Collections.synchronizedSet(
            Collections.newSetFromMap(new WeakHashMap<>()));

    public static TLObject read(TLObject request, boolean manual) {
        if (manual) explicit.add(request);
        return request;
    }

    static boolean block(int account, TLObject request) {
        UserConfig config = UserConfig.getInstance(account);
        if (request instanceof TL_account.updateStatus status)
            return !status.offline && config.getPresenceMode() == UserConfig.PRESENCE_OFFLINE;
        if (request instanceof TLRPC.TL_messages_setTyping || request instanceof TLRPC.TL_messages_setEncryptedTyping)
            return config.isTypingHidden();
        if (request instanceof TL_stories.TL_stories_readStories || request instanceof TL_stories.TL_stories_incrementStoryViews)
            return config.hidesStories();
        if (!config.hidesReads()) return false;
        if (request instanceof TLRPC.TL_messages_getMessagesViews views) views.increment = false;
        return (request instanceof TLRPC.TL_messages_readHistory
                || request instanceof TLRPC.TL_channels_readHistory
                || request instanceof TLRPC.TL_messages_readDiscussion
                || request instanceof TLRPC.TL_messages_readSavedHistory
                || request instanceof TLRPC.TL_messages_readEncryptedHistory
                || request instanceof TLRPC.TL_messages_readMessageContents
                || request instanceof TLRPC.TL_channels_readMessageContents
                || request instanceof TLRPC.TL_messages_readMentions
                || request instanceof TLRPC.TL_messages_readReactions
                || request instanceof TLRPC.TL_messages_readPollVotes) && !explicit.remove(request);
    }
}
