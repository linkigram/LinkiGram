// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLMethod;

public final class TLMethod_fragment_assignUsername extends TLMethod<TLGen_fragment_AssignUsernameResult> {
    public static final int constructor = 0x62c97de4;

    private int flags;
    public TLRPC.InputPeer peer;
    public String username;

    @Override
    public String getName() {
        return "fragment.assignUsername";
    }

    @Override
    public TLGen_fragment_AssignUsernameResult deserializeResponseT(InputSerializedData stream, int constructor, boolean exception) {
        return TLGen_fragment_AssignUsernameResult.TLdeserialize(stream, constructor, exception);
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
        flags = setFlag(flags, FLAG_0, peer != null);
        stream.writeInt32(flags);
        if (hasFlag(flags, FLAG_0)) {
            peer.serializeToStream(stream);
        }
        stream.writeString(username);
    }
}
