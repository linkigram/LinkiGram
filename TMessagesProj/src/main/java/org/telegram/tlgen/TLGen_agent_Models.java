// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.Vector;

import java.util.ArrayList;

public final class TLGen_agent_Models extends TLObject {
    public static final int constructor = 0x32d50b38;

    private int flags;
    public ArrayList<TLGen_agent_Model> models = new ArrayList<>();
    public String next_offset;

    public static TLGen_agent_Models TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
        final TLGen_agent_Models result = TLGen_agent_Models.constructor != constructor ? null : new TLGen_agent_Models();
        return TLdeserialize("agent.models", result, stream, constructor, exception);
    }

    @Override
    public String getName() {
        return "agent.models";
    }

    @Override
    public void readParams(InputSerializedData stream, boolean exception) {
        flags = stream.readInt32(exception);
        models = Vector.deserialize(stream, TLGen_agent_Model::TLdeserialize, exception);
        if (hasFlag(flags, FLAG_0)) {
            next_offset = stream.readString(exception);
        }
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
        flags = setFlag(flags, FLAG_0, next_offset != null);
        stream.writeInt32(flags);
        Vector.serialize(stream, models);
        if (hasFlag(flags, FLAG_0)) {
            stream.writeString(next_offset);
        }
    }
}
