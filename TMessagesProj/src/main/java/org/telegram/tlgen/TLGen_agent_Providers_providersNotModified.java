// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.OutputSerializedData;

public final class TLGen_agent_Providers_providersNotModified extends TLGen_agent_Providers {
    public static final int constructor = 0x43f756ad;

    @Override
    public String getName() {
        return "agent.providersNotModified";
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
    }
}
