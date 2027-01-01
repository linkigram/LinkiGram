// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.OutputSerializedData;

public final class TLGen_Update_updateDeleteMessagesUpTo extends TLRPC.Update {
    public static final int constructor = 0xa1e909fc;

    private int flags;
    public TLRPC.Peer peer;
    public int top_msg_id;
    public int max_id;
    public int pts;
    public int pts_count;

    @Override
    public String getName() {
        return "updateDeleteMessagesUpTo";
    }

    @Override
    public void readParams(InputSerializedData stream, boolean exception) {
        flags = stream.readInt32(exception);
        peer = TLRPC.Peer.TLdeserialize(stream, stream.readInt32(exception), exception);
        if (hasFlag(flags, FLAG_0)) {
            top_msg_id = stream.readInt32(exception);
        }
        max_id = stream.readInt32(exception);
        pts = stream.readInt32(exception);
        pts_count = stream.readInt32(exception);
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
        stream.writeInt32(flags);
        peer.serializeToStream(stream);
        if (hasFlag(flags, FLAG_0)) {
            stream.writeInt32(top_msg_id);
        }
        stream.writeInt32(max_id);
        stream.writeInt32(pts);
        stream.writeInt32(pts_count);
    }
}
