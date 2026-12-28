package app.exteraless.backup;

import com.google.gson.JsonObject;
import java.io.*;
import java.util.*;
import java.util.zip.*;

public class SyncArchiveTest {
    interface Operation { void run() throws Exception; }
    static void reject(Operation operation) throws Exception {
        try { operation.run(); } catch (Exception expected) { return; }
        throw new AssertionError("Invalid input accepted");
    }

    static byte[] entry(String name, byte[] payload) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry(name));
            zip.write(payload);
        }
        return bytes.toByteArray();
    }

    public static void main(String[] args) throws Exception {
        var context = new android.content.Context();
        var source = context.getSharedPreferences("userconfig1", 0);
        source.edit().putBoolean("linkiHideReads", true).putString("authKey", "private").commit();
        var export = SyncSettings.snapshot(context, "userconfig1", Set.of("ghost"));
        assert !export.toString().contains("private");
        LinkiSettingsBackup.apply(context, SyncSettings.plan(export, "userconfig2", Set.of("ghost")));
        assert context.getSharedPreferences("userconfig2", 0).getBoolean("linkiHideReads", false);
        assert !context.getSharedPreferences("userconfing", 0).getBoolean("linkiHideReads", false);
        var local = context.getSharedPreferences("nimarkoconfig", 0);
        local.edit().putString("dialogsMenuOrder", "[6,5,4,3,2,1]").putInt("settingsIconColorMode", 99).commit();
        var menu = SyncSettings.snapshot(context, "userconfig1", Set.of("preferences", "appearance"));
        assert menu.get("preferences").getAsJsonObject("nimarkoconfig").get("dialogsMenuOrder").getAsString().equals("[6,5,4,3,2,1]");
        assert !menu.toString().contains("settingsIconColorMode");
        assert SyncSettings.plan(menu, "userconfig2", Set.of("preferences")).size() == 1;
        String device = UUID.randomUUID().toString();
        JsonObject ghost = new JsonObject();
        JsonObject values = new JsonObject();
        values.addProperty("linkiHideReads", true);
        values.addProperty("unknown", 1);
        ghost.add("account", values);
        var data = Map.of("ghost", ghost);
        long now = System.currentTimeMillis();
        byte[] zip = SyncArchive.create(data, "3.3", device, "owner", now, null);
        var restored = SyncArchive.open(zip, "owner", null);
        assert restored.data().equals(data);
        assert SyncSettings.plan(restored.data(), "userconfig2", Set.of("ghost")).size() == 1;
        assert SyncSettings.plan(restored.data(), "userconfig2", Set.of("player")).size() == 0;
        assert !SyncSettings.allowed("account", "authKey");
        assert !SyncSettings.allowed("nimarkoconfig", "password");
        reject(() -> SyncArchive.open(zip, "someone else", null));
        reject(() -> SyncArchive.open(Arrays.copyOf(zip, zip.length - 1), "owner", null));
        reject(() -> SyncArchive.open(entry("../ghost.json", new byte[1]), "owner", null));
        reject(() -> SyncArchive.open(entry("ghost.json", new byte[SyncArchive.LIMIT + 1]), "owner", null));
        byte[] damaged = zip.clone();
        damaged[45] ^= 1;
        reject(() -> SyncArchive.open(damaged, "owner", null));
        char[] password = "test phrase".toCharArray();
        byte[] sealed = SyncArchive.create(data, "3.3", device, "owner", now, password);
        assert SyncArchive.open(sealed, "owner", password).data().equals(data);
        reject(() -> SyncArchive.open(sealed, "owner", "wrong key".toCharArray()));
        var manifest = restored.manifest();
        manifest.addProperty("format", 1);
        manifest.getAsJsonObject("sha256").addProperty("ghost.json", SyncArchive.hash(SyncArchive.encode(values)));
        ByteArrayOutputStream old = new ByteArrayOutputStream();
        try (ZipOutputStream out = new ZipOutputStream(old)) {
            out.putNextEntry(new ZipEntry("ghost.json"));
            out.write(SyncArchive.encode(values));
            out.putNextEntry(new ZipEntry("manifest.json"));
            out.write(SyncArchive.encode(manifest));
        }
        assert SyncArchive.open(old.toByteArray(), "owner", null).data().equals(data);
        values.addProperty("linkiHideReads", "true");
        reject(() -> SyncSettings.plan(data, "userconfig2", Set.of("ghost")));
        assert SyncArchive.conflict(10, 9, device, "other");
        assert !SyncArchive.conflict(10, 10, device, "other");
        assert !SyncArchive.conflict(10, 9, device, device);
        System.out.println("LinkiSync tests passed");
    }
}
