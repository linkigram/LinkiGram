// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.Vector;

import java.util.ArrayList;

public final class TLGen_agent_Settings extends TLObject {
    public static final int constructor = 0x41ff3dd7;

    private int flags;
    public boolean effort_supported;
    public ArrayList<TLGen_agent_ProviderKey> keys = new ArrayList<>();
    public String active_provider;
    public String model;
    public String model_name;
    public String effort;

    public static TLGen_agent_Settings TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
        final TLGen_agent_Settings result = TLGen_agent_Settings.constructor != constructor ? null : new TLGen_agent_Settings();
        return TLdeserialize("agent.settings", result, stream, constructor, exception);
    }

    @Override
    public String getName() {
        return "agent.settings";
    }

    @Override
    public void readParams(InputSerializedData stream, boolean exception) {
        flags = stream.readInt32(exception);
        effort_supported = hasFlag(flags, FLAG_4);
        keys = Vector.deserialize(stream, TLGen_agent_ProviderKey::TLdeserialize, exception);
        if (hasFlag(flags, FLAG_0)) {
            active_provider = stream.readString(exception);
        }
        if (hasFlag(flags, FLAG_1)) {
            model = stream.readString(exception);
        }
        if (hasFlag(flags, FLAG_2)) {
            model_name = stream.readString(exception);
        }
        if (hasFlag(flags, FLAG_3)) {
            effort = stream.readString(exception);
        }
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
        flags = setFlag(flags, FLAG_4, effort_supported);
        flags = setFlag(flags, FLAG_0, active_provider != null);
        flags = setFlag(flags, FLAG_1, model != null);
        flags = setFlag(flags, FLAG_2, model_name != null);
        flags = setFlag(flags, FLAG_3, effort != null);
        stream.writeInt32(flags);
        Vector.serialize(stream, keys);
        if (hasFlag(flags, FLAG_0)) {
            stream.writeString(active_provider);
        }
        if (hasFlag(flags, FLAG_1)) {
            stream.writeString(model);
        }
        if (hasFlag(flags, FLAG_2)) {
            stream.writeString(model_name);
        }
        if (hasFlag(flags, FLAG_3)) {
            stream.writeString(effort);
        }
    }
}
