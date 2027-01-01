// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.Vector;

import java.util.ArrayList;

public final class TLGen_InputSimStatus extends TLObject {
    public static final int constructor = 0xbecc02d8;

    public int flags;
    public boolean fresh;
    public boolean ambiguous;
    public boolean permission_prompted;
    public TLGen_SimMatchStatus status;
    public String trigger;
    public long seq;
    public int check_date;
    public int matched_subscription_id;
    public ArrayList<TLGen_InputSimSlot> slots;
    public int active_subscription_count;
    public TLGen_InputSimEnvironment env;
    public String ios_auth_status;
    public String ios_hint;

    public static TLGen_InputSimStatus TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
        final TLGen_InputSimStatus result = TLGen_InputSimStatus.constructor != constructor ? null : new TLGen_InputSimStatus();
        return TLdeserialize("inputSimStatus", result, stream, constructor, exception);
    }

    @Override
    public String getName() {
        return "inputSimStatus";
    }

    @Override
    public void readParams(InputSerializedData stream, boolean exception) {
        flags = stream.readInt32(exception);
        fresh = hasFlag(flags, FLAG_0);
        ambiguous = hasFlag(flags, FLAG_2);
        permission_prompted = hasFlag(flags, FLAG_8);
        status = TLGen_SimMatchStatus.TLdeserialize(stream, stream.readInt32(exception), exception);
        trigger = stream.readString(exception);
        seq = stream.readInt64(exception);
        check_date = stream.readInt32(exception);
        if (hasFlag(flags, FLAG_1)) {
            matched_subscription_id = stream.readInt32(exception);
        }
        if (hasFlag(flags, FLAG_3)) {
            slots = Vector.deserialize(stream, TLGen_InputSimSlot::TLdeserialize, exception);
        }
        if (hasFlag(flags, FLAG_4)) {
            active_subscription_count = stream.readInt32(exception);
        }
        if (hasFlag(flags, FLAG_5)) {
            env = TLGen_InputSimEnvironment.TLdeserialize(stream, stream.readInt32(exception), exception);
        }
        if (hasFlag(flags, FLAG_6)) {
            ios_auth_status = stream.readString(exception);
        }
        if (hasFlag(flags, FLAG_7)) {
            ios_hint = stream.readString(exception);
        }
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
        flags = setFlag(flags, FLAG_0, fresh);
        flags = setFlag(flags, FLAG_2, ambiguous);
        flags = setFlag(flags, FLAG_8, permission_prompted);
        flags = setFlag(flags, FLAG_3, slots != null);
        flags = setFlag(flags, FLAG_5, env != null);
        flags = setFlag(flags, FLAG_6, ios_auth_status != null);
        flags = setFlag(flags, FLAG_7, ios_hint != null);
        stream.writeInt32(flags);
        status.serializeToStream(stream);
        stream.writeString(trigger);
        stream.writeInt64(seq);
        stream.writeInt32(check_date);
        if (hasFlag(flags, FLAG_1)) {
            stream.writeInt32(matched_subscription_id);
        }
        if (hasFlag(flags, FLAG_3)) {
            Vector.serialize(stream, slots);
        }
        if (hasFlag(flags, FLAG_4)) {
            stream.writeInt32(active_subscription_count);
        }
        if (hasFlag(flags, FLAG_5)) {
            env.serializeToStream(stream);
        }
        if (hasFlag(flags, FLAG_6)) {
            stream.writeString(ios_auth_status);
        }
        if (hasFlag(flags, FLAG_7)) {
            stream.writeString(ios_hint);
        }
    }
}
