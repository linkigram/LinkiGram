// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLObject;

public final class TLGen_agent_Model extends TLObject {
    public static final int constructor = 0xd5d43c2a;

    private int flags;
    public boolean effort_supported;
    public String id;
    public String name;
    public String description;
    public long icon_emoji_id;

    public static TLGen_agent_Model TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
        final TLGen_agent_Model result = TLGen_agent_Model.constructor != constructor ? null : new TLGen_agent_Model();
        return TLdeserialize("agentModel", result, stream, constructor, exception);
    }

    @Override
    public String getName() {
        return "agentModel";
    }

    @Override
    public void readParams(InputSerializedData stream, boolean exception) {
        flags = stream.readInt32(exception);
        effort_supported = hasFlag(flags, FLAG_2);
        id = stream.readString(exception);
        name = stream.readString(exception);
        if (hasFlag(flags, FLAG_0)) {
            description = stream.readString(exception);
        }
        if (hasFlag(flags, FLAG_1)) {
            icon_emoji_id = stream.readInt64(exception);
        }
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
        flags = setFlag(flags, FLAG_2, effort_supported);
        flags = setFlag(flags, FLAG_0, description != null);
        stream.writeInt32(flags);
        stream.writeString(id);
        stream.writeString(name);
        if (hasFlag(flags, FLAG_0)) {
            stream.writeString(description);
        }
        if (hasFlag(flags, FLAG_1)) {
            stream.writeInt64(icon_emoji_id);
        }
    }
}
