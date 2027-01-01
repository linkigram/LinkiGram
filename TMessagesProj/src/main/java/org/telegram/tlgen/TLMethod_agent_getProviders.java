// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLMethod;

public final class TLMethod_agent_getProviders extends TLMethod<TLGen_agent_Providers> {
    public static final int constructor = 0xce0e7413;

    public long hash;

    @Override
    public String getName() {
        return "agent.getProviders";
    }

    @Override
    public TLGen_agent_Providers deserializeResponseT(InputSerializedData stream, int constructor, boolean exception) {
        return TLGen_agent_Providers.TLdeserialize(stream, constructor, exception);
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
        stream.writeInt64(hash);
    }
}
