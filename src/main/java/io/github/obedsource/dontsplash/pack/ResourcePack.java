package io.github.obedsource.dontsplash.pack;

import com.sun.net.httpserver.HttpServer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * DontSplash's resource pack (creature models, sounds, overlays, water and music): built from
 * {@code pack/nukyhorror_assets.zip} in the jar, served over HTTP by the server itself (or from an
 * external link) and sent to every player shortly after joining.
 */
public final class ResourcePack implements Listener {
    private static final UUID PACK_ID = UUID.nameUUIDFromBytes("DontSplash-pack".getBytes(StandardCharsets.UTF_8));
    private static final String PATH = "/dontsplash_pack.zip";
    /** Pack formats the pack declares: 1.21.4 up to 26.x. */
    private static final int MIN_FORMAT = 46, MAX_FORMAT = 120;

    private record Pack(byte[] zip, byte[] sha1, String sha1Hex) {
    }

    private final JavaPlugin plugin;
    private final Supplier<ConfigurationSection> config;
    private volatile Pack pack;
    private HttpServer server;

    public ResourcePack(JavaPlugin plugin, Supplier<ConfigurationSection> config) {
        this.plugin = plugin;
        this.config = config;
    }

    /** Builds the pack and starts the built-in host when it is on. */
    public void start() throws IOException {
        byte[] assets;
        try (InputStream in = plugin.getResource("pack/nukyhorror_assets.zip")) {
            if (in == null) throw new IOException("pack/nukyhorror_assets.zip missing from the jar");
            assets = in.readAllBytes();
        }
        pack = build(assets);
        Files.write(new File(plugin.getDataFolder(), "dontsplash_pack.zip").toPath(), pack.zip());
        plugin.getLogger().info("Resource pack built: " + (pack.zip().length / 1024) + " KB, sha1 " + pack.sha1Hex());
        ConfigurationSection c = config.get();
        if (c.getBoolean("enabled", true) && externalUrl().isBlank()) {
            try {
                serve(c.getInt("port", 8166));
            } catch (IOException ex) {
                plugin.getLogger().severe("Could not start the resource pack host on port " + c.getInt("port", 8166) + ": " + ex.getMessage());
            }
        }
    }

    public void stop() {
        if (server != null) server.stop(0);
        server = null;
    }

    /** Whether players get the pack on join (the lobby waits for it before the welcome). */
    public boolean active() {
        return pack != null && config.get().getBoolean("enabled", true) && (server != null || !externalUrl().isBlank());
    }

    public void send(Player player) {
        Pack p = pack;
        if (p == null || !active()) return;
        ConfigurationSection c = config.get();
        String prompt = c.getString("prompt", "");
        player.addResourcePack(PACK_ID, url(p), p.sha1(), prompt == null || prompt.isBlank() ? null : prompt,
                c.getBoolean("required", false));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent ev) {
        Player p = ev.getPlayer();
        // after other plugins that replace the whole pack list on join
        p.getScheduler().runDelayed(plugin, t -> {
            if (p.isOnline()) send(p);
        }, null, Math.max(1L, config.get().getLong("join-delay-ticks", 30)));
    }

    // ================================================================== internals

    private String externalUrl() {
        String s = config.get().getString("external-url", "");
        return s == null ? "" : s.trim();
    }

    private String url(Pack p) {
        String external = externalUrl();
        if (!external.isBlank()) return external;
        ConfigurationSection c = config.get();
        return "http://" + c.getString("public-host", "127.0.0.1") + ":" + c.getInt("port", 8166) + PATH
                + "?v=" + p.sha1Hex().substring(0, 10);
    }

    private void serve(int port) throws IOException {
        server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", exchange -> {
            try (exchange) {
                Pack p = pack;
                if (p == null || !exchange.getRequestURI().getPath().equals(PATH)) {
                    exchange.sendResponseHeaders(404, -1);
                    return;
                }
                exchange.getResponseHeaders().add("Content-Type", "application/zip");
                exchange.getResponseHeaders().add("ETag", "\"" + p.sha1Hex() + "\"");
                exchange.sendResponseHeaders(200, p.zip().length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(p.zip());
                }
            }
        });
        server.setExecutor(Executors.newFixedThreadPool(2, r -> {
            Thread t = new Thread(r, "DontSplash-Pack");
            t.setDaemon(true);
            return t;
        }));
        server.start();
    }

    /** Copies the assets under a pack.mcmeta that every supported client version accepts. */
    private static Pack build(byte[] assets) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(1 << 16);
        try (ZipOutputStream zip = new ZipOutputStream(out);
             ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(assets))) {
            // old fields for 1.21.4 - 1.21.8 clients, min/max_format for 1.21.9+
            String mcmeta = "{\"pack\":{\"description\":\"DontSplash\",\"pack_format\":" + MIN_FORMAT
                    + ",\"supported_formats\":[" + MIN_FORMAT + "," + MAX_FORMAT + "],"
                    + "\"min_format\":" + MIN_FORMAT + ",\"max_format\":" + MAX_FORMAT + "}}";
            ZipEntry meta = new ZipEntry("pack.mcmeta");
            meta.setTime(0);
            zip.putNextEntry(meta);
            zip.write(mcmeta.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            byte[] buf = new byte[8192];
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) {
                if (e.isDirectory() || e.getName().equals("pack.mcmeta") || e.getName().equals("pack.png")) continue;
                ZipEntry o = new ZipEntry(e.getName());
                o.setTime(0);
                zip.putNextEntry(o);
                int r;
                while ((r = in.read(buf)) > 0) zip.write(buf, 0, r);
                zip.closeEntry();
            }
        }
        byte[] bytes = out.toByteArray();
        byte[] sha1;
        try {
            sha1 = MessageDigest.getInstance("SHA-1").digest(bytes);
        } catch (Exception ex) {
            throw new IOException(ex);
        }
        StringBuilder hex = new StringBuilder();
        for (byte b : sha1) hex.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
        return new Pack(bytes, sha1, hex.toString());
    }
}
