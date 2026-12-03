package nl.melonstudios.create.schematics.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.CreateLegacy;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import nl.melonstudios.create.network.CreateLegacySPackets;
import nl.melonstudios.create.schematics.Schematic;
import nl.melonstudios.create.schematics.ServerSchematicLoader;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.*;

/**
 * Create's ClientSchematicLoader (MIT, simibubi/Create): lists schematics/*.nbt (natural order: name2 before name10)
 * and streams the chosen one to the server, 1 KB every 10 ticks like Create.
 */
@SideOnly(Side.CLIENT)
public final class ClientSchematicLoader {
    public static final int PACKET_DELAY = 10;
    private static final List<String> available = new ArrayList<>();
    private static final Map<String, InputStream> activeUploads = new HashMap<>();
    private static int packetCycle;

    private ClientSchematicLoader() { }

    public static void tick() {
        if (activeUploads.isEmpty() || packetCycle-- > 0) return;
        packetCycle = PACKET_DELAY;
        for (String s : new HashSet<>(activeUploads.keySet())) continueUpload(s);
    }

    public static void startNewUpload(String schematic) {
        File file = Schematic.resolve(Schematic.SCHEMATICS_DIR, schematic);
        if (file == null || !file.isFile()) {
            CreateLegacy.logger.error("Missing Schematic file: {}", file);
            return;
        }
        long size = file.length();
        if (!Minecraft.getMinecraft().isSingleplayer() && size > ServerSchematicLoader.MAX_TOTAL_SIZE_KB * 1000L) {
            chat(TextFormatting.RED + I18n.format("create.schematics.uploadTooLarge") + " (" + size / 1000 + " KB).");
            chat(TextFormatting.RED + I18n.format("create.schematics.maxAllowedSize") + " " + ServerSchematicLoader.MAX_TOTAL_SIZE_KB + " KB");
            return;
        }
        if (!isGZIP(file)) {
            chat(TextFormatting.RED + I18n.format("create.schematics.wrongFormat"));
            return;
        }
        try {
            activeUploads.put(schematic, new FileInputStream(file));
            CreateLegacyPacketManager.sendToServer(CreateLegacySPackets.SCHEMATIC.begin(schematic, size));
        } catch (IOException e) {
            CreateLegacy.logger.error("Encountered an error while starting schematic upload", e);
        }
    }

    private static void chat(String s) {
        if (Minecraft.getMinecraft().player != null) Minecraft.getMinecraft().player.sendMessage(new TextComponentString(s));
    }

    private static boolean isGZIP(File file) {
        try (FileInputStream in = new FileInputStream(file)) {
            return in.read() == 0x1F && in.read() == 0x8B;
        } catch (IOException e) {
            return false;
        }
    }

    private static void continueUpload(String schematic) {
        InputStream in = activeUploads.get(schematic);
        if (in == null) return;
        byte[] data = new byte[ServerSchematicLoader.MAX_PACKET_SIZE];
        try {
            int status = in.read(data);
            if (status > 0) {
                if (status < data.length) data = Arrays.copyOf(data, status);
                if (Minecraft.getMinecraft().world == null) {
                    close(schematic);
                    return;
                }
                CreateLegacyPacketManager.sendToServer(CreateLegacySPackets.SCHEMATIC.write(schematic, data));
            }
            if (status < ServerSchematicLoader.MAX_PACKET_SIZE) {
                CreateLegacyPacketManager.sendToServer(CreateLegacySPackets.SCHEMATIC.finish(schematic));
                close(schematic);
            }
        } catch (IOException e) {
            CreateLegacy.logger.error("Encountered an error while uploading schematic", e);
            close(schematic);
        }
    }

    private static void close(String schematic) {
        InputStream in = activeUploads.remove(schematic);
        try { if (in != null) in.close(); } catch (IOException ignored) { }
    }

    public static void refresh() {
        available.clear();
        if (!Schematic.SCHEMATICS_DIR.isDirectory()) Schematic.SCHEMATICS_DIR.mkdirs();
        File[] files = Schematic.SCHEMATICS_DIR.listFiles(f -> f.isFile() && f.getName().endsWith(".nbt"));
        if (files != null) for (File f : files) available.add(f.getName());
        available.sort(ClientSchematicLoader::naturalCompare);
    }

    public static List<String> getAvailableSchematics() { return available; }

    /** Create's refresh() sort: digit runs compare as numbers */
    static int naturalCompare(String a, String b) {
        if (a.endsWith(".nbt")) a = a.substring(0, a.length() - 4);
        if (b.endsWith(".nbt")) b = b.substring(0, b.length() - 4);
        int i = 0, j = 0;
        while (i < a.length() && j < b.length()) {
            char ca = a.charAt(i), cb = b.charAt(j);
            if (Character.isDigit(ca) && Character.isDigit(cb)) {
                int si = i, sj = j;
                while (i < a.length() && Character.isDigit(a.charAt(i))) i++;
                while (j < b.length() && Character.isDigit(b.charAt(j))) j++;
                String na = a.substring(si, i).replaceFirst("^0+(?=.)", ""), nb = b.substring(sj, j).replaceFirst("^0+(?=.)", "");
                if (na.length() != nb.length()) return na.length() - nb.length();
                int c = na.compareTo(nb);
                if (c != 0) return c;
            } else {
                if (ca != cb) return ca - cb;
                i++; j++;
            }
        }
        return (a.length() - i) - (b.length() - j);
    }
}
