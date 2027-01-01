// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLObject;

public final class TLGen_agent_Provider extends TLObject {
    public static final int constructor = 0x47327c87;

    private int flags;
    public boolean models_searchable;
    public String id;
    public String title;
    public String vendor;
    public String key_url;
    public long icon_emoji_id;

    public static TLGen_agent_Provider TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
        final TLGen_agent_Provider result = TLGen_agent_Provider.constructor != constructor ? null : new TLGen_agent_Provider();
        return TLdeserialize("agentProvider", result, stream, constructor, exception);
    }

    @Override
    public String getName() {
        return "agentProvider";
    }

    @Override
    public void readParams(InputSerializedData stream, boolean exception) {
        flags = stream.readInt32(exception);
        models_searchable = hasFlag(flags, FLAG_0);
        id = stream.readString(exception);
        title = stream.readString(exception);
        vendor = stream.readString(exception);
        key_url = stream.readString(exception);
        if (hasFlag(flags, FLAG_1)) {
            icon_emoji_id = stream.readInt64(exception);
        }
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
        flags = setFlag(flags, FLAG_0, models_searchable);
        stream.writeInt32(flags);
        stream.writeString(id);
        stream.writeString(title);
        stream.writeString(vendor);
        stream.writeString(key_url);
        if (hasFlag(flags, FLAG_1)) {
            stream.writeInt64(icon_emoji_id);
        }
    }
}
