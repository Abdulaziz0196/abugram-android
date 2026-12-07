package org.telegram.messenger;

import android.net.Uri;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * Abugram: an in-app VPN tunnel (Xray, VLESS over WebSocket+TLS) that carries only Telegram's own traffic.
 *
 * The Xray binary is shipped as libxray.so and run from the app's native library folder. It listens on
 * 127.0.0.1 only (SOCKS5, UDP enabled so calls work) and Telegram is pointed at it like at any proxy. No system
 * VPN is created, so no key icon appears and other apps are not touched.
 *
 * The server link (vless://...) is not kept in the source: the build writes it to assets/abugram_xray.txt.
 * Without that file this class does nothing and the app keeps using the relay and MTProxy as before.
 */
public class AbugramXray {

    public static final int PORT = 19051;
    private static Process process;
    private static volatile boolean running;
    private static String configText;

    /** Whether this build contains the Xray binary and a server link. */
    public static boolean available() {
        return loadConfig() != null && binary().exists();
    }

    private static File binary() {
        return new File(ApplicationLoader.applicationContext.getApplicationInfo().nativeLibraryDir, "libxray.so");
    }

    private static String loadConfig() {
        if (configText != null) {
            return configText.isEmpty() ? null : configText;
        }
        configText = "";
        try (InputStream in = ApplicationLoader.applicationContext.getAssets().open("abugram_xray.txt")) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[1024];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            String link = out.toString("UTF-8").trim();
            if (link.startsWith("vless://")) {
                configText = build(link);
            }
        } catch (Throwable ignore) {
        }
        return configText.isEmpty() ? null : configText;
    }

    private static String build(String link) throws Exception {
        Uri u = Uri.parse(link);
        String id = u.getUserInfo();
        String host = u.getHost();
        int port = u.getPort() > 0 ? u.getPort() : 443;
        if (TextUtils.isEmpty(id) || TextUtils.isEmpty(host)) throw new IllegalArgumentException("bad link");
        String sni = u.getQueryParameter("sni");
        if (TextUtils.isEmpty(sni)) sni = host;
        String wsHost = u.getQueryParameter("host");
        if (TextUtils.isEmpty(wsHost)) wsHost = sni;
        String path = u.getQueryParameter("path");
        if (TextUtils.isEmpty(path)) path = "/";
        String fp = u.getQueryParameter("fp");
        if (TextUtils.isEmpty(fp)) fp = "chrome";

        JSONObject user = new JSONObject().put("id", id).put("encryption", "none");
        JSONObject vnext = new JSONObject().put("address", host).put("port", port).put("users", new JSONArray().put(user));
        JSONObject stream = new JSONObject().put("network", "ws").put("security", "tls")
                .put("tlsSettings", new JSONObject().put("serverName", sni).put("fingerprint", fp))
                .put("wsSettings", new JSONObject().put("path", path).put("headers", new JSONObject().put("Host", wsHost)));
        JSONObject outbound = new JSONObject().put("tag", "proxy").put("protocol", "vless")
                .put("settings", new JSONObject().put("vnext", new JSONArray().put(vnext))).put("streamSettings", stream);
        JSONObject inbound = new JSONObject().put("listen", "127.0.0.1").put("port", PORT).put("protocol", "socks")
                .put("settings", new JSONObject().put("auth", "noauth").put("udp", true).put("ip", "127.0.0.1"));
        return new JSONObject().put("log", new JSONObject().put("loglevel", "warning"))
                .put("inbounds", new JSONArray().put(inbound)).put("outbounds", new JSONArray().put(outbound)).toString();
    }

    /** Starts Xray (if it is not running). Returns true once the local SOCKS port answers. */
    public static synchronized boolean start() {
        try {
            if (process != null && alive()) return true;
            String cfg = loadConfig();
            File bin = binary();
            if (cfg == null || !bin.exists()) return false;
            File dir = new File(ApplicationLoader.applicationContext.getFilesDir(), "xray");
            dir.mkdirs();
            File file = new File(dir, "config.json");
            try (OutputStream out = new FileOutputStream(file)) {
                out.write(cfg.getBytes(StandardCharsets.UTF_8));
            }
            ProcessBuilder pb = new ProcessBuilder(bin.getAbsolutePath(), "run", "-c", file.getAbsolutePath());
            pb.environment().put("XRAY_LOCATION_ASSET", dir.getAbsolutePath());
            pb.redirectErrorStream(true);
            final Process p = pb.start();
            process = p;
            running = true;
            Thread t = new Thread(() -> {
                try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                    String line;
                    while ((line = r.readLine()) != null) FileLog.d("xray: " + line);
                } catch (Throwable ignore) {
                }
                running = false;
            }, "abugram-xray-log");
            t.setDaemon(true);
            t.start();
            for (int i = 0; i < 30; i++) {
                if (!alive()) return false;
                try (Socket s = new Socket()) {
                    s.connect(new InetSocketAddress("127.0.0.1", PORT), 200);
                    return true;
                } catch (Throwable ignore) {
                    Thread.sleep(100);
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return false;
    }

    private static boolean alive() {
        Process p = process;
        if (p == null) return false;
        try {
            p.exitValue();
            return false;
        } catch (IllegalThreadStateException e) {
            return true;
        }
    }

    public static synchronized void restart() {
        try {
            if (process != null) process.destroy();
        } catch (Throwable ignore) {
        }
        process = null;
        start();
    }

    /** A real test of the whole tunnel: a SOCKS5 CONNECT to a Telegram data centre through Xray must succeed. */
    public static boolean probe() {
        if (!alive() && !start()) return false;
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress("127.0.0.1", PORT), 2000);
            s.setSoTimeout(9000);
            OutputStream out = s.getOutputStream();
            InputStream in = s.getInputStream();
            out.write(new byte[]{5, 1, 0});
            byte[] r = new byte[2];
            if (in.read(r) != 2 || r[0] != 5 || r[1] != 0) return false;
            out.write(new byte[]{5, 1, 0, 1, (byte) 149, (byte) 154, (byte) 167, 50, 0x01, (byte) 0xBB});
            byte[] resp = new byte[10];
            int n = 0;
            while (n < 4) {
                int k = in.read(resp, n, resp.length - n);
                if (k < 0) break;
                n += k;
            }
            return n >= 2 && resp[1] == 0;
        } catch (Throwable e) {
            return false;
        }
    }
}
