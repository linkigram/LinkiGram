// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLObject;

public final class TLGen_InputSimSlot extends TLObject {
    public static final int constructor = 0x7af0f2ff;

    public int flags;
    public boolean embedded;
    public boolean number_readable;
    public boolean number_matches;
    public boolean data_default;
    public int slot_index;
    public int sim_state;
    public int subscription_id;
    public String home_mcc_mnc;
    public String carrier;

    public static TLGen_InputSimSlot TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
        final TLGen_InputSimSlot result = TLGen_InputSimSlot.constructor != constructor ? null : new TLGen_InputSimSlot();
        return TLdeserialize("inputSimSlot", result, stream, constructor, exception);
    }

    @Override
    public String getName() {
        return "inputSimSlot";
    }

    @Override
    public void readParams(InputSerializedData stream, boolean exception) {
        flags = stream.readInt32(exception);
        embedded = hasFlag(flags, FLAG_1);
        number_readable = hasFlag(flags, FLAG_4);
        number_matches = hasFlag(flags, FLAG_5);
        data_default = hasFlag(flags, FLAG_6);
        slot_index = stream.readInt32(exception);
        if (hasFlag(flags, FLAG_7)) {
            sim_state = stream.readInt32(exception);
        }
        if (hasFlag(flags, FLAG_0)) {
            subscription_id = stream.readInt32(exception);
        }
        if (hasFlag(flags, FLAG_2)) {
            home_mcc_mnc = stream.readString(exception);
        }
        if (hasFlag(flags, FLAG_3)) {
            carrier = stream.readString(exception);
        }
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
        flags = setFlag(flags, FLAG_1, embedded);
        flags = setFlag(flags, FLAG_4, number_readable);
        flags = setFlag(flags, FLAG_5, number_matches);
        flags = setFlag(flags, FLAG_6, data_default);
        flags = setFlag(flags, FLAG_2, home_mcc_mnc != null);
        flags = setFlag(flags, FLAG_3, carrier != null);
        stream.writeInt32(flags);
        stream.writeInt32(slot_index);
        if (hasFlag(flags, FLAG_7)) {
            stream.writeInt32(sim_state);
        }
        if (hasFlag(flags, FLAG_0)) {
            stream.writeInt32(subscription_id);
        }
        if (hasFlag(flags, FLAG_2)) {
            stream.writeString(home_mcc_mnc);
        }
        if (hasFlag(flags, FLAG_3)) {
            stream.writeString(carrier);
        }
    }
}
