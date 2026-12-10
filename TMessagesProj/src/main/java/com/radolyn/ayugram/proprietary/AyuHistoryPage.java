package com.radolyn.ayugram.proprietary;

import org.telegram.messenger.MessagesController;

final class AyuHistoryPage {
    final long start;
    final long end;

    private AyuHistoryPage(long start, long end) {
        this.start = start;
        this.end = end;
    }

    static AyuHistoryPage resolve(int loadType, int anchor, int min, int max, boolean lastPage) {
        boolean hasServerIds = max > 0;
        long start = hasServerIds ? min : 1;
        long end = hasServerIds ? max : Integer.MAX_VALUE;
        switch (loadType) {
            case MessagesController.LOAD_BACKWARD:
                if (lastPage) start = 1;
                end = anchor > 0 ? Math.max(hasServerIds ? max : 0, (long) anchor - 1) : Integer.MAX_VALUE;
                break;
            case MessagesController.LOAD_FORWARD:
                if (anchor > 0) start = (long) anchor + 1;
                if (!hasServerIds && anchor <= 0) return null;
                if (lastPage) end = Integer.MAX_VALUE;
                break;
            case MessagesController.LOAD_FROM_UNREAD:
                if (!hasServerIds && anchor > 0) start = end = anchor;
                break;
            case MessagesController.LOAD_AROUND_MESSAGE:
            case MessagesController.LOAD_AROUND_DATE:
                if (!hasServerIds) {
                    if (anchor <= 0) return null;
                    start = end = anchor;
                } else if (anchor > 0) {
                    start = Math.min(start, anchor);
                    end = Math.max(end, anchor);
                }
                break;
            default:
                return null;
        }
        return start <= end ? new AyuHistoryPage(start, end) : null;
    }
}
