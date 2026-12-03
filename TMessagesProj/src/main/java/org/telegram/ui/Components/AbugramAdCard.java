package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Outline;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AbugramProxy;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.Theme;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Abugram's own ad card, shown at the top of a chat (private chats, groups, channels and bots) for as long as its
 * campaign runs. The relay (/ads) decides which ads are running; each showing is a view (the account is sent so the
 * relay can count unique viewers, keeping only a hash), a tap is counted through /go/&lt;id&gt; and opens the link.
 */
public class AbugramAdCard extends FrameLayout {

    /** The height the chat reserves for the card, in dp (the card and its margins). */
    public static final int RESERVED_DP = 84;
    public static final int CARD_DP = 76;

    private static final long CACHE_MS = 5 * 60_000;
    private static final java.util.HashMap<String, Bitmap> bitmaps = new java.util.HashMap<>();
    private static String cachedJson;
    private static long cachedAt;

    private final TextView labelView;
    private final TextView titleView;
    private final TextView textView;
    private final ImageView imageView;
    private final Runnable onVisibilityChanged;
    private long adId;
    private String adUrl;

    public AbugramAdCard(Context context, Runnable onVisibilityChanged) {
        super(context);
        this.onVisibilityChanged = onVisibilityChanged;
        setVisibility(GONE);

        setBackground(Theme.createRoundRectDrawable(dp(14), Theme.getColor(Theme.key_windowBackgroundWhite)));
        setElevation(dp(2));
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(14));
            }
        });

        // one row: the picture, then the text, both centered in the card's height (the picture is rounded in its bitmap)
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        addView(row, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL, 12, 6, 12, 6));

        imageView = new ImageView(context);
        imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        imageView.setVisibility(GONE);
        row.addView(imageView, LayoutHelper.createLinear(48, 48, Gravity.CENTER_VERTICAL, 0, 0, 12, 0));

        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_VERTICAL);

        labelView = new TextView(context);
        labelView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        labelView.setTypeface(AndroidUtilities.bold());
        labelView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText));
        labelView.setText("Reklama");
        column.addView(labelView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

        titleView = new TextView(context);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        column.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        textView = new TextView(context);
        textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        textView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        textView.setMaxLines(2);
        textView.setEllipsize(TextUtils.TruncateAt.END);
        column.addView(textView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        row.addView(column, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL));

        setOnClickListener(v -> {
            if (TextUtils.isEmpty(adUrl)) {
                return;
            }
            final long id = adId;
            Utilities.globalQueue.postRunnable(() -> {
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL(AbugramProxy.RELAY + "/go/" + id).openConnection();
                    c.setInstanceFollowRedirects(false);
                    c.setConnectTimeout(10000);
                    c.setReadTimeout(10000);
                    c.getResponseCode();
                    c.disconnect();
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            });
            Browser.openUrl(getContext(), adUrl);
        });
    }

    /** Loads the running ads and shows one, counting a view. Call when the chat opens. */
    public void load() {
        if (!org.telegram.messenger.AbugramConfig.featureOn("ads")) {
            return; // switched off from the admin panel
        }
        Utilities.globalQueue.postRunnable(() -> {
            try {
                String json = fetchAds();
                JSONArray ads = new JSONObject(json).optJSONArray("ads");
                if (ads == null || ads.length() == 0) {
                    AndroidUtilities.runOnUIThread(() -> setShown(false));
                    return;
                }
                JSONObject ad = ads.getJSONObject((int) (Math.random() * ads.length()));
                long id = ad.optLong("id");
                String title = ad.optString("title");
                String text = ad.optString("text");
                String image = ad.optString("image");
                String url = ad.optString("url");
                Bitmap bitmap = null;
                if (image.startsWith("https://")) {
                    synchronized (bitmaps) {
                        bitmap = bitmaps.get(image);
                    }
                    if (bitmap == null) {
                        bitmap = fetchBitmap(image);
                        if (bitmap != null) {
                            synchronized (bitmaps) {
                                bitmaps.put(image, bitmap);
                            }
                        }
                    }
                }
                final Bitmap bm = bitmap;
                AndroidUtilities.runOnUIThread(() -> {
                    adId = id;
                    adUrl = url;
                    titleView.setText(title);
                    textView.setText(text);
                    if (bm != null) {
                        androidx.core.graphics.drawable.RoundedBitmapDrawable rounded =
                                androidx.core.graphics.drawable.RoundedBitmapDrawableFactory.create(getResources(), bm);
                        rounded.setCornerRadius(Math.min(bm.getWidth(), bm.getHeight()) * 0.2f);
                        imageView.setImageDrawable(rounded);
                        imageView.setVisibility(VISIBLE);
                    } else {
                        imageView.setVisibility(GONE);
                    }
                    // Xabarchi Pro: no Xabarchi ads (Telegram's own sponsored messages are not ours to hide)
                    setShown(!org.telegram.messenger.AbugramAccess.isPro());
                });
                countView(id);
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }

    private boolean adShown;

    /** Whether there is an ad to show; inside the chat's top panel the panel itself shows and hides the view. */
    public boolean isAdShown() {
        return adShown;
    }

    private void setShown(boolean shown) {
        if (adShown != shown) {
            adShown = shown;
            if (!(getParent() instanceof AnimatedLinearLayout)) {
                setVisibility(shown ? VISIBLE : GONE);
            }
            if (onVisibilityChanged != null) {
                onVisibilityChanged.run();
            }
        }
    }

    /** Warms the ad cache when the app starts, so a chat shows its ad at once. */
    public static void prefetch() {
        Utilities.globalQueue.postRunnable(() -> {
            try {
                String json = fetchAds();
                JSONArray ads = new JSONObject(json).optJSONArray("ads");
                for (int i = 0; ads != null && i < ads.length(); i++) {
                    String image = ads.getJSONObject(i).optString("image");
                    boolean have;
                    synchronized (bitmaps) {
                        have = bitmaps.containsKey(image);
                    }
                    if (image.startsWith("https://") && !have) {
                        Bitmap bm = fetchBitmap(image);
                        if (bm != null) {
                            synchronized (bitmaps) {
                                bitmaps.put(image, bm);
                            }
                        }
                    }
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        });
    }

    private static synchronized String fetchAds() throws Exception {
        long now = System.currentTimeMillis();
        android.content.SharedPreferences prefs = org.telegram.messenger.ApplicationLoader.applicationContext.getSharedPreferences("abugram_ads", android.content.Context.MODE_PRIVATE);
        if (cachedJson == null) {
            cachedJson = prefs.getString("json", null);
            cachedAt = prefs.getLong("at", 0);
        }
        if (cachedJson != null && now - cachedAt < CACHE_MS) {
            return cachedJson;
        }
        try {
            String json = request("GET", AbugramProxy.RELAY + "/ads", null);
            cachedJson = json;
            cachedAt = now;
            prefs.edit().putString("json", json).putLong("at", now).apply();
            return json;
        } catch (Throwable e) {
            if (cachedJson != null) {
                return cachedJson; // no connection: show the last known ads
            }
            throw e;
        }
    }

    private static void countView(long id) {
        try {
            long uid = UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
            request("POST", AbugramProxy.RELAY + "/ads/seen", "{\"ids\":[" + id + "],\"uid\":" + uid + "}");
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static Bitmap fetchBitmap(String address) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(address).openConnection();
            c.setConnectTimeout(10000);
            c.setReadTimeout(15000);
            if (c.getResponseCode() != 200) {
                return null;
            }
            try (InputStream in = c.getInputStream()) {
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inSampleSize = 2;
                return BitmapFactory.decodeStream(in, null, options);
            }
        } catch (Throwable e) {
            return null;
        } finally {
            if (c != null) {
                c.disconnect();
            }
        }
    }

    private static String request(String method, String address, String json) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        try {
            c.setRequestMethod(method);
            c.setConnectTimeout(15000);
            c.setReadTimeout(20000);
            if (json != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
                c.setFixedLengthStreamingMode(bytes.length);
                try (OutputStream o = c.getOutputStream()) {
                    o.write(bytes);
                }
            }
            if (c.getResponseCode() != 200) {
                throw new Exception("relay answered " + c.getResponseCode());
            }
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                return out.toString("UTF-8");
            }
        } finally {
            c.disconnect();
        }
    }
}
