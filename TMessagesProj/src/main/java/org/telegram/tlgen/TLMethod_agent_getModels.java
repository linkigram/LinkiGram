// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLMethod;

public final class TLMethod_agent_getModels extends TLMethod<TLGen_agent_Models> {
    public static final int constructor = 0xe8d52912;

    private int flags;
    public String provider;
    public String query;
    public String offset;
    public int limit;

    @Override
    public String getName() {
        return "agent.getModels";
    }

    @Override
    public TLGen_agent_Models deserializeResponseT(InputSerializedData stream, int constructor, boolean exception) {
        return TLGen_agent_Models.TLdeserialize(stream, constructor, exception);
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
        flags = setFlag(flags, FLAG_0, query != null);
        flags = setFlag(flags, FLAG_1, offset != null);
        stream.writeInt32(flags);
        stream.writeString(provider);
        if (hasFlag(flags, FLAG_0)) {
            stream.writeString(query);
        }
        if (hasFlag(flags, FLAG_1)) {
            stream.writeString(offset);
        }
        stream.writeInt32(limit);
    }
}
