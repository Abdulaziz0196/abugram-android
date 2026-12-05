package org.telegram.messenger;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.os.Build;
import android.app.PendingIntent;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.LaunchActivity;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * Xabarchi updates itself, like a game does: on start the app looks for a newer build, shows its size, downloads it with a
 * progress, and hands it to Android's installer without leaving the app. The first time Android asks once to allow installs
 * from Xabarchi; the system always confirms an update that is not made by the store.
 */
public class AbugramUpdater {

    private static final String RELEASE = "https://api.github.com/repos/Abdulaziz0196/abugram-android/releases/latest";
    /** The download page on the owner's own site: asked first (its file is kept there), GitHub is the fallback. */
    private static final String MIRROR = "https://tashlanov.uz/xabarchi/?api=latest";
    private static volatile String fallbackUrl = "";
    private static final String ACTION = "org.telegram.abugram.INSTALL_RESULT";
    private static boolean shown;
    private static volatile boolean busy;

    /** Looks for a newer build (off the main thread); asks the user when there is one. */
    public static void check(boolean forced) {
        if (shown || busy || (!forced && !AbugramConfig.featureOn("updater"))) return;
        try {
            if (checkMirror(forced)) return;
        } catch (Throwable e) {
            FileLog.e(e);
        }
        try {
            JSONObject release = new JSONObject(get(RELEASE));
            String tag = release.optString("tag_name", "");
            int build = parseBuild(tag);
            if (build <= AbugramVersion.build()) return;
            JSONArray assets = release.optJSONArray("assets");
            if (assets == null) return;
            for (int i = 0; i < assets.length(); i++) {
                JSONObject a = assets.getJSONObject(i);
                if (!a.optString("name").toLowerCase(Locale.US).endsWith(".apk")) continue;
                SharedPreferences p = ApplicationLoader.applicationContext.getSharedPreferences("abugram_update", Activity.MODE_PRIVATE);
                if (!forced && p.getInt("skipped", 0) == build) return;
                shown = true;
                final String name = release.optString("name", "Xabarchi uz");
                prompt(build, name, a.optString("browser_download_url"), a.optLong("size"), a.optString("digest", ""), forced);
                return;
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    /** "Check for updates" in the Xabarchi menu: asks even if this build was skipped before, and says when there is none. */
    public static void checkNow() {
        if (busy) return;
        Utilities.globalQueue.postRunnable(() -> {
            int build = 0;
            try {
                JSONObject j = new JSONObject(get(MIRROR));
                build = j.optInt("build", 0);
            } catch (Throwable e) {
                try {
                    build = parseBuild(new JSONObject(get(RELEASE)).optString("tag_name", ""));
                } catch (Throwable e2) {
                    toast("Tekshirib bo'lmadi. Internetni tekshiring.");
                    return;
                }
            }
            if (build <= AbugramVersion.build()) {
                toast("Sizda eng yangi versiya: " + AbugramVersion.name());
                return;
            }
            ApplicationLoader.applicationContext.getSharedPreferences("abugram_update", Activity.MODE_PRIVATE).edit().remove("skipped").apply();
            shown = false;
            try {
                if (!checkMirror(false)) check(false);
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }

    /** The site's /?api=latest: build, size, sha256 and the download link. Returns true when it has handled the check. */
    private static boolean checkMirror(boolean forced) {
        try {
            JSONObject j = new JSONObject(get(MIRROR));
            if (!j.optBoolean("ok", false)) return false;
            int build = j.optInt("build", 0);
            String url = j.optString("download", "");
            if (build <= 0 || !url.startsWith("https://")) return false;
            if (build <= AbugramVersion.build()) return true; // up to date: nothing to ask on GitHub either
            SharedPreferences p = ApplicationLoader.applicationContext.getSharedPreferences("abugram_update", Activity.MODE_PRIVATE);
            if (!forced && p.getInt("skipped", 0) == build) return true;
            shown = true;
            fallbackUrl = j.optString("github", "");
            String sha = j.optString("sha256", "");
            prompt(build, "Xabarchi uz " + j.optString("version", "") + " (" + build + ")", url, j.optLong("size"), sha.isEmpty() ? "" : "sha256:" + sha, forced);
            return true;
        } catch (Throwable e) {
            return false; // the site is not reachable: GitHub answers instead
        }
    }

    private static int parseBuild(String tag) {
        int dash = tag.lastIndexOf('-');
        try {
            return Integer.parseInt(tag.substring(dash + 1).trim());
        } catch (Throwable e) {
            return 0;
        }
    }

    private static void prompt(int build, String name, String url, long size, String digest, boolean forced) {
        AndroidUtilities.runOnUIThread(() -> {
            LaunchActivity activity = LaunchActivity.instance;
            if (activity == null) {
                shown = false;
                return;
            }
            AlertDialog.Builder b = new AlertDialog.Builder(activity);
            b.setTitle("Yangi versiya chiqdi");
            b.setMessage(name + "\nHajmi: " + megabytes(size) + "\n\nIlova ichidan yangilanadi, brauzerga chiqmaysiz.");
            b.setPositiveButton("Yangilash", (d, w) -> start(activity, build, url, size, digest));
            if (!forced) {
                b.setNegativeButton("Keyinroq", (d, w) -> activity.getSharedPreferences("abugram_update", Activity.MODE_PRIVATE).edit().putInt("skipped", build).apply());
            }
            AlertDialog dialog = b.create();
            if (forced) {
                dialog.setCanCancel(false);
                dialog.setCanceledOnTouchOutside(false);
            }
            dialog.show();
        });
    }

    private static String megabytes(long bytes) {
        return String.format(Locale.US, "%.1f MB", bytes / 1048576.0);
    }

    private static void start(Activity activity, int build, String url, long size, String digest) {
        busy = true;
        final AlertDialog progress = new AlertDialog.Builder(activity).setTitle("Yuklanmoqda").setMessage("0 / " + megabytes(size)).create();
        progress.setCanCancel(false);
        progress.setCanceledOnTouchOutside(false);
        progress.show();
        Utilities.globalQueue.postRunnable(() -> {
            try {
                File dir = new File(ApplicationLoader.applicationContext.getCacheDir(), "updates");
                if (!dir.exists()) dir.mkdirs();
                File[] old = dir.listFiles();
                if (old != null) for (File f : old) f.delete();
                File apk = new File(dir, "xabarchi-" + build + ".apk");
                Progress report = (done, total) -> AndroidUtilities.runOnUIThread(() -> progress.setMessage(megabytes(done) + " / " + megabytes(total)));
                try {
                    download(url, apk, size, report);
                } catch (Throwable first) {
                    String other = fallbackUrl;
                    if (other == null || other.isEmpty() || other.equals(url)) throw first;
                    FileLog.e(first); // the site's copy did not come: the same file from GitHub
                    download(other, apk, size, report);
                }
                if (size > 0 && apk.length() != size) throw new Exception("size " + apk.length() + " != " + size);
                if (digest.startsWith("sha256:") && !digest.substring(7).equalsIgnoreCase(sha256(apk))) throw new Exception("checksum");
                AndroidUtilities.runOnUIThread(() -> progress.setMessage("O'rnatilmoqda…"));
                install(apk);
            } catch (Throwable e) {
                FileLog.e(e);
                AndroidUtilities.runOnUIThread(() -> {
                    progress.dismiss();
                    toast("Yangilab bo'lmadi. Keyinroq qayta urinib ko'ring.");
                });
                shown = false;
            } finally {
                busy = false;
            }
        });
    }

    private interface Progress {
        void on(long done, long total);
    }

    private static void download(String address, File out, long expected, Progress progress) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        try {
            c.setConnectTimeout(20000);
            c.setReadTimeout(30000);
            c.setInstanceFollowRedirects(true);
            if (c.getResponseCode() != 200) throw new Exception("HTTP " + c.getResponseCode());
            long total = c.getContentLengthLong() > 0 ? c.getContentLengthLong() : expected;
            try (InputStream in = c.getInputStream(); OutputStream o = new FileOutputStream(out)) {
                byte[] buf = new byte[64 * 1024];
                long done = 0, lastReport = 0;
                int n;
                while ((n = in.read(buf)) > 0) {
                    o.write(buf, 0, n);
                    done += n;
                    if (done - lastReport > 512 * 1024) {
                        lastReport = done;
                        progress.on(done, total);
                    }
                }
                progress.on(done, total);
            }
        } finally {
            c.disconnect();
        }
    }

    private static String sha256(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(f)) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        }
        StringBuilder sb = new StringBuilder();
        for (byte x : md.digest()) sb.append(String.format("%02x", x));
        return sb.toString();
    }

    private static void install(File apk) throws Exception {
        final Context context = ApplicationLoader.applicationContext;
        PackageInstaller installer = context.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        if (Build.VERSION.SDK_INT >= 31) {
            // later updates made by this app need no extra tap where Android allows it
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        }
        int id = installer.createSession(params);
        try (PackageInstaller.Session session = installer.openSession(id)) {
            try (InputStream in = new FileInputStream(apk); OutputStream out = session.openWrite("xabarchi.apk", 0, apk.length())) {
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                session.fsync(out);
            }
            BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context ctx, Intent intent) {
                    int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1);
                    if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                        Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
                        if (confirm != null) {
                            confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            ctx.startActivity(confirm);
                        }
                        return;
                    }
                    try {
                        ctx.unregisterReceiver(this);
                    } catch (Throwable ignore) {
                    }
                    if (status != PackageInstaller.STATUS_SUCCESS) {
                        shown = false;
                        toast("O'rnatilmadi (" + intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) + ")");
                    }
                }
            };
            IntentFilter filter = new IntentFilter(ACTION);
            if (Build.VERSION.SDK_INT >= 33) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                context.registerReceiver(receiver, filter);
            }
            Intent intent = new Intent(ACTION).setPackage(context.getPackageName());
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            PendingIntent pending = PendingIntent.getBroadcast(context, id, intent, flags);
            session.commit(pending.getIntentSender());
        }
    }

    private static volatile boolean screenShown;
    private static android.app.Dialog screen;

    /**
     * The admin requires a newer build: a full screen over the app that says so and updates from inside the app, instead
     * of the app just losing its connection. It goes away by itself when the admin turns the requirement off.
     */
    public static void requireUpdate() {
        if (screenShown) return;
        screenShown = true;
        AndroidUtilities.runOnUIThread(AbugramUpdater::showScreen);
    }

    private static void showScreen() {
        LaunchActivity activity = LaunchActivity.instance;
        if (activity == null || activity.isFinishing()) {
            AndroidUtilities.runOnUIThread(AbugramUpdater::showScreen, 2000);
            return;
        }
        final android.app.Dialog d = new android.app.Dialog(activity, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        android.widget.LinearLayout col = new android.widget.LinearLayout(activity);
        col.setOrientation(android.widget.LinearLayout.VERTICAL);
        col.setGravity(android.view.Gravity.CENTER);
        col.setBackgroundColor(0xff0b1220);
        int pad = AndroidUtilities.dp(32);
        col.setPadding(pad, pad, pad, pad);

        android.widget.ImageView logo = new android.widget.ImageView(activity);
        logo.setImageResource(R.drawable.abugram_logo);
        col.addView(logo, new android.widget.LinearLayout.LayoutParams(AndroidUtilities.dp(120), AndroidUtilities.dp(120)));

        android.widget.TextView title = new android.widget.TextView(activity);
        title.setText("Yangi versiya chiqdi");
        title.setTextColor(0xffffffff);
        title.setTextSize(22);
        title.setTypeface(AndroidUtilities.bold());
        title.setGravity(android.view.Gravity.CENTER);
        android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = AndroidUtilities.dp(24);
        col.addView(title, lp);

        android.widget.TextView text = new android.widget.TextView(activity);
        text.setText("Xabarchi ishlashi uchun yangilang. Chatlaringiz joyida qoladi.\nОбновите Xabarchi, чтобы продолжить.");
        text.setTextColor(0xffb8c4d9);
        text.setTextSize(15);
        text.setGravity(android.view.Gravity.CENTER);
        lp = new android.widget.LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = AndroidUtilities.dp(10);
        col.addView(text, lp);

        android.widget.TextView button = new android.widget.TextView(activity);
        button.setText("Yangilash");
        button.setTextColor(0xffffffff);
        button.setTextSize(17);
        button.setTypeface(AndroidUtilities.bold());
        button.setGravity(android.view.Gravity.CENTER);
        button.setBackground(org.telegram.ui.ActionBar.Theme.createRoundRectDrawable(AndroidUtilities.dp(14), 0xff2f80ed));
        lp = new android.widget.LinearLayout.LayoutParams(-1, AndroidUtilities.dp(52));
        lp.topMargin = AndroidUtilities.dp(32);
        col.addView(button, lp);
        button.setOnClickListener(v -> updateNow(activity));

        android.widget.TextView site = new android.widget.TextView(activity);
        site.setText("Saytdan yuklab olish");
        site.setTextColor(0xff8fb8ff);
        site.setTextSize(15);
        site.setGravity(android.view.Gravity.CENTER);
        lp = new android.widget.LinearLayout.LayoutParams(-1, AndroidUtilities.dp(44));
        lp.topMargin = AndroidUtilities.dp(8);
        col.addView(site, lp);
        site.setOnClickListener(v -> org.telegram.messenger.browser.Browser.openUrl(activity, "https://abdulaziz0196.github.io/tashlanov.ru/abugram/"));

        d.setContentView(col);
        d.setCancelable(false);
        d.setCanceledOnTouchOutside(false);
        screen = d;
        try {
            d.show();
        } catch (Throwable e) {
            FileLog.e(e);
            screenShown = false;
            return;
        }
        watchRequirement();
    }

    /** Downloads the newest build and installs it, with the progress shown over the update screen. */
    private static void updateNow(Activity activity) {
        if (busy) return;
        Utilities.globalQueue.postRunnable(() -> {
            try {
                JSONObject j = new JSONObject(get(MIRROR));
                String url = j.optString("download", "");
                if (j.optBoolean("ok", false) && url.startsWith("https://")) {
                    fallbackUrl = j.optString("github", "");
                    String sha = j.optString("sha256", "");
                    int build = j.optInt("build", 0);
                    long size = j.optLong("size");
                    AndroidUtilities.runOnUIThread(() -> start(activity, build, url, size, sha.isEmpty() ? "" : "sha256:" + sha));
                    return;
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
            try {
                JSONObject release = new JSONObject(get(RELEASE));
                JSONArray assets = release.optJSONArray("assets");
                for (int i = 0; assets != null && i < assets.length(); i++) {
                    JSONObject a = assets.getJSONObject(i);
                    if (!a.optString("name").toLowerCase(Locale.US).endsWith(".apk")) continue;
                    int build = parseBuild(release.optString("tag_name", ""));
                    AndroidUtilities.runOnUIThread(() -> start(activity, build, a.optString("browser_download_url"), a.optLong("size"), a.optString("digest", "")));
                    return;
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
            AndroidUtilities.runOnUIThread(() -> org.telegram.messenger.browser.Browser.openUrl(activity, "https://abdulaziz0196.github.io/tashlanov.ru/abugram/"));
        });
    }

    /** Every 30 seconds: when the admin no longer requires a newer build, the screen closes. */
    private static void watchRequirement() {
        Utilities.globalQueue.postRunnable(() -> {
            boolean still = true;
            try {
                JSONObject c = new JSONObject(get(AbugramProxy.RELAY + "/config"));
                int min = c.optInt("minBuild", 0);
                still = min > 0 && AbugramVersion.build() < min;
            } catch (Throwable e) {
                FileLog.e(e);
            }
            if (!still) {
                AndroidUtilities.runOnUIThread(() -> {
                    android.app.Dialog d = screen;
                    screen = null;
                    screenShown = false;
                    if (d != null) {
                        try {
                            d.dismiss();
                        } catch (Throwable ignore) {
                        }
                    }
                });
                return;
            }
            watchRequirement();
        }, 30000);
    }

    private static void toast(String text) {
        AndroidUtilities.runOnUIThread(() -> android.widget.Toast.makeText(ApplicationLoader.applicationContext, text, android.widget.Toast.LENGTH_LONG).show());
    }

    private static String get(String address) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        try {
            c.setConnectTimeout(15000);
            c.setReadTimeout(20000);
            c.setRequestProperty("Accept", "application/vnd.github+json");
            c.setRequestProperty("User-Agent", "Xabarchi-Android");
            if (c.getResponseCode() != 200) throw new Exception("HTTP " + c.getResponseCode());
            try (InputStream in = c.getInputStream()) {
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                return out.toString("UTF-8");
            }
        } finally {
            c.disconnect();
        }
    }
}
