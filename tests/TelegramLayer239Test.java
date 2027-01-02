import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.Vector;
import org.telegram.tgnet.tl.TL_update;
import org.telegram.tlgen.TLGen_TranscriptionTimestamp;
import org.telegram.tlgen.TLGen_Update_updateAgentSettings;
import org.telegram.tlgen.TLGen_agent_ProviderKey;
import org.telegram.tlgen.TLGen_agent_Settings;
import org.telegram.tlgen.TLGen_Update_updateDeleteMessagesUpTo;
import org.telegram.tlgen.TLGen_VideoMessageDisplayMetadata;

import java.util.ArrayList;
import java.util.List;

public class TelegramLayer239Test {
    private static <T> T roundTrip(TLObject value, int id, Vector.TLDeserializer<T> decode) {
        SerializedData output = new SerializedData();
        value.serializeToStream(output);
        SerializedData input = new SerializedData(output.toByteArray());
        int actual = input.readInt32(true);
        assert actual == id;
        T result = decode.deserialize(input, actual, true);
        assert input.remaining() == 0;
        return result;
    }

    public static void main(String[] args) {
        assert TLRPC.LAYER == 239;
        var stamp = new TLGen_TranscriptionTimestamp();
        stamp.offset = 3;
        stamp.time_ms = 250;
        var message = new TLRPC.TL_message() {
            // Local attachment paths are not part of the network payload.
            @Override protected void writeAttachPath(OutputSerializedData stream) {}
        };
        message.id = 42;
        message.peer_id = new TLRPC.TL_peerUser();
        message.peer_id.user_id = 123;
        message.message = "тест";
        message.transcribed = true;
        message.transcription_timestamps = new ArrayList<>(List.of(stamp));
        var parsed = roundTrip(message, 0xf901a47e, TLRPC.Message::TLdeserialize);
        assert parsed.transcribed && parsed.transcription_timestamps.get(0).time_ms == 250;
        assert parsed.message.equals(message.message);

        var video = new TLRPC.TL_documentAttributeVideo();
        video.display_metadata = new TLGen_VideoMessageDisplayMetadata();
        var attribute = roundTrip(video, 0x34b22519, TLRPC.DocumentAttribute::TLdeserialize);
        assert attribute.display_metadata.events.isEmpty();

        var update = new TL_update.TL_updateChannelTooLong();
        update.channel_id = 77;
        update.last_message = message;
        update.flags = TLObject.FLAG_3;
        update.read_inbox_max_id = 23;
        update.read_outbox_max_id = 17;
        var channel = (TL_update.TL_updateChannelTooLong) roundTrip(update, 0x54dec275, TLRPC.Update::TLdeserialize);
        assert channel.read_inbox_max_id == 23 && channel.read_outbox_max_id == 17;
        assert channel.last_message.id == 42;

        var deletion = new TLGen_Update_updateDeleteMessagesUpTo();
        deletion.peer = message.peer_id;
        deletion.max_id = 101;
        deletion.pts = 203;
        deletion.pts_count = 1;
        var range = (TLGen_Update_updateDeleteMessagesUpTo) roundTrip(deletion, 0xa1e909fc, TLRPC.Update::TLdeserialize);
        assert range.peer.user_id == 123 && range.max_id == 101 && range.pts == 203;

        var agent = new TLGen_Update_updateAgentSettings();
        agent.settings = new TLGen_agent_Settings();
        var key = new TLGen_agent_ProviderKey();
        key.provider = "test";
        key.key_last4 = "0000";
        agent.settings.keys.add(key);
        agent.settings.active_provider = key.provider;
        agent.settings.model = "example";
        agent.settings.effort_supported = true;
        agent.settings.effort = "medium";
        var changed = (TLGen_Update_updateAgentSettings) roundTrip(agent, 0xba97db77, TLRPC.Update::TLdeserialize);
        assert changed.settings.keys.get(0).provider.equals(changed.settings.active_provider);
        assert changed.settings.model.equals("example") && changed.settings.model_name == null;
        assert changed.settings.effort_supported && changed.settings.effort.equals("medium");

        SerializedData old = new SerializedData();
        old.writeInt32(0);
        old.writeInt32(0);
        old.writeInt32(17);
        message.peer_id.serializeToStream(old);
        old.writeInt32(1234);
        old.writeString("legacy");
        var data = new SerializedData(old.toByteArray());
        var cached = TLRPC.Message.TLdeserialize(data, 0x7600b9d3, true);
        assert data.remaining() == 0 && cached.id == 17 && cached.message.equals("legacy");
        assert !cached.transcribed && cached.transcription_timestamps == null;
    }
}
