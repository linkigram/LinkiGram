// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLObject;

public final class TLGen_agent_ProviderKey extends TLObject {
    public static final int constructor = 0x784d7e10;

    public String provider;
    public String key_last4;
    public int date_connected;

    public static TLGen_agent_ProviderKey TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
        final TLGen_agent_ProviderKey result = TLGen_agent_ProviderKey.constructor != constructor ? null : new TLGen_agent_ProviderKey();
        return TLdeserialize("agent.providerKey", result, stream, constructor, exception);
    }

    @Override
    public String getName() {
        return "agent.providerKey";
    }

    @Override
    public void readParams(InputSerializedData stream, boolean exception) {
        provider = stream.readString(exception);
        key_last4 = stream.readString(exception);
        date_connected = stream.readInt32(exception);
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
        stream.writeString(provider);
        stream.writeString(key_last4);
        stream.writeInt32(date_connected);
    }
}
