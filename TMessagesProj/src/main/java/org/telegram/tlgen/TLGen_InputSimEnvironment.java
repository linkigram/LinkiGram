// Telegram Android 13.5.0, layer 239. Uses the existing TLRPC types for plugin compatibility.

package org.telegram.tlgen;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLObject;

public final class TLGen_InputSimEnvironment extends TLObject {
    public static final int constructor = 0x6b3c7f34;

    private int flags;
    public boolean wifi;
    public boolean cellular;
    public boolean vpn;
    public boolean roaming;
    public boolean airplane;
    public String network_mcc_mnc;

    public static TLGen_InputSimEnvironment TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
        final TLGen_InputSimEnvironment result = TLGen_InputSimEnvironment.constructor != constructor ? null : new TLGen_InputSimEnvironment();
        return TLdeserialize("inputSimEnvironment", result, stream, constructor, exception);
    }

    @Override
    public String getName() {
        return "inputSimEnvironment";
    }

    @Override
    public void readParams(InputSerializedData stream, boolean exception) {
        flags = stream.readInt32(exception);
        wifi = hasFlag(flags, FLAG_0);
        cellular = hasFlag(flags, FLAG_1);
        vpn = hasFlag(flags, FLAG_2);
        roaming = hasFlag(flags, FLAG_3);
        airplane = hasFlag(flags, FLAG_4);
        if (hasFlag(flags, FLAG_5)) {
            network_mcc_mnc = stream.readString(exception);
        }
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        stream.writeInt32(constructor);
        flags = setFlag(flags, FLAG_0, wifi);
        flags = setFlag(flags, FLAG_1, cellular);
        flags = setFlag(flags, FLAG_2, vpn);
        flags = setFlag(flags, FLAG_3, roaming);
        flags = setFlag(flags, FLAG_4, airplane);
        flags = setFlag(flags, FLAG_5, network_mcc_mnc != null);
        stream.writeInt32(flags);
        if (hasFlag(flags, FLAG_5)) {
            stream.writeString(network_mcc_mnc);
        }
    }
}
