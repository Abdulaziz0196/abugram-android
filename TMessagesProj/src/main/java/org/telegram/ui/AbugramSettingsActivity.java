package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.content.Intent;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;
import org.telegram.messenger.AbugramAccess;
import org.telegram.messenger.AbugramConfig;
import org.telegram.messenger.AbugramProxy;
import org.telegram.messenger.AbugramRelayBridge;
import org.telegram.messenger.AbugramUpdater;
import org.telegram.messenger.AbugramVersion;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

/**
 * The Xabarchi menu (bottom tab and Settings → Xabarchi): the subscription card on top, then the app's own switches in
 * groups, the connection, and the links (news channel, the Xabarchi chat, sharing, updates).
 */
public class AbugramSettingsActivity extends UniversalFragment {

    private static final int ID_GHOST_READ = 1;
    private static final int ID_GHOST_TYPING = 2;
    private static final int ID_GHOST_ONLINE = 3;
    private static final int ID_GHOST_STORIES = 4;
    private static final int ID_KEEP_DELETED = 5;
    private static final int ID_HIDE_STORIES = 7;
    private static final int ID_SHOW_IDS = 8;
    private static final int ID_PROXY = 9;
    private static final int ID_SHOW_SECONDS = 10;
    private static final int ID_CONFIRM_CALLS = 11;
    private static final int ID_ADMIN = 12;
    private static final int ID_DIAGNOSTICS = 13;
    private static final int ID_CHANNEL = 14;
    private static final int ID_INBOX = 15;
    private static final int ID_SHARE = 16;
    private static final int ID_UPDATE = 17;
    private static final int ID_SITE = 18;
    private static final int ID_TEMPLATE_ADD = 22;
    private static final int ID_TEMPLATE_BASE = 1000;
    private static final int ID_SPLASH = 20;
    private static final int ID_SPLASH_SOUND = 21;

    private static final String SITE = "https://tashlanov.uz/xabarchi/";
    private static final String CHANNEL = "https://t.me/my_aboutuz";

    /** the last /pay/quote answer; null until it arrives */
    private static JSONObject quote;
    private boolean quoteLoading;

    @Override
    protected CharSequence getTitle() {
        return "Xabarchi";
    }

    @Override
    public boolean onFragmentCreate() {
        loadQuote();
        return super.onFragmentCreate();
    }

    @Override
    public void onResume() {
        super.onResume();
        loadQuote();
    }

    // ---- subscription -----------------------------------------------------------------------------------------------

    private void loadQuote() {
        final long uid = AbugramAccess.currentUid;
        if (uid == 0 || quoteLoading) return;
        quoteLoading = true;
        Utilities.globalQueue.postRunnable(() -> {
            JSONObject q = null;
            try {
                q = new JSONObject(AbugramAccess.request("GET", AbugramProxy.RELAY + "/pay/quote?uid=" + uid, null));
            } catch (Throwable e) {
                FileLog.e(e);
            }
            final JSONObject result = q;
            AndroidUtilities.runOnUIThread(() -> {
                quoteLoading = false;
                if (result != null) quote = result;
                refresh();
            });
        });
    }

    private void refresh() {
        if (listView != null && listView.adapter != null) listView.adapter.update(true);
    }

    private void changeSubscription(String path) {
        final long uid = AbugramAccess.currentUid;
        if (uid == 0) return;
        Utilities.globalQueue.postRunnable(() -> {
            JSONObject q = null;
            try {
                q = new JSONObject(AbugramAccess.request("POST", AbugramProxy.RELAY + path, "{\"uid\":" + uid + "}"));
            } catch (Throwable e) {
                FileLog.e(e);
            }
            final JSONObject result = q;
            AndroidUtilities.runOnUIThread(() -> {
                if (result != null) {
                    quote = result;
                    AbugramAccess.refreshSoon();
                } else if (getParentActivity() != null) {
                    Toast.makeText(getParentActivity(), "Bajarib bo'lmadi. Keyinroq urinib ko'ring.", Toast.LENGTH_LONG).show();
                }
                refresh();
            });
        });
    }

    private void openPay() {
        Browser.openUrl(getParentActivity(), "https://tashlanov.uz/xabarchi/pay/?uid=" + AbugramAccess.currentUid);
    }

    private void askPause() {
        new AlertDialog.Builder(getParentActivity())
                .setTitle("Pauza")
                .setMessage("Obuna 7 kungacha to'xtaydi, qolgan kunlar saqlanadi. \"Qayta yoqish\" bilan istalgan payt davom etadi; 7 kundan keyin o'zi davom etadi.")
                .setPositiveButton("Pauza qilish", (d, w) -> changeSubscription("/pay/pause"))
                .setNegativeButton("Bekor", null)
                .show();
    }

    private void askCancel() {
        new AlertDialog.Builder(getParentActivity())
                .setTitle("Obunani bekor qilish")
                .setMessage("Qolgan kunlar o'chadi va pul qaytarilmaydi. Keyin xohlagan payt qayta obuna bo'lishingiz mumkin. Bekor qilinsinmi?")
                .setPositiveButton("Bekor qilish", (d, w) -> changeSubscription("/pay/cancel"))
                .setNegativeButton("Yo'q", null)
                .show();
    }

    private static String som(long uzs) {
        DecimalFormatSymbols sym = new DecimalFormatSymbols(Locale.US);
        sym.setGroupingSeparator(' ');
        return new DecimalFormat("#,###", sym).format(uzs) + " so'm";
    }

    private static String date(long ms) {
        return new SimpleDateFormat("dd.MM.yyyy", Locale.US).format(new Date(ms));
    }

    private static long daysLeft(long ms) {
        return Math.max(1, (ms + 86399999L) / 86400000L);
    }

    /** The card on top: what the subscription is now and the one or two things that can be done with it. */
    private View subscriptionCard(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xff1f6fe0, 0xff6a3df0});
        bg.setCornerRadius(dp(18));
        card.setBackground(bg);
        card.setPadding(dp(18), dp(16), dp(18), dp(16));

        LinearLayout top = new LinearLayout(context);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo = new ImageView(context);
        logo.setImageResource(R.drawable.abugram_logo);
        logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        logo.setClipToOutline(true);
        logo.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(12));
            }
        });
        top.addView(logo, LayoutHelper.createLinear(48, 48));
        LinearLayout names = new LinearLayout(context);
        names.setOrientation(LinearLayout.VERTICAL);
        TextView title = text(context, "Xabarchi Pro", 19, 0xffffffff, true);
        names.addView(title);
        TextView status = text(context, "", 14, 0xddffffff, false);
        names.addView(status);
        top.addView(names, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL, 12, 0, 0, 0));
        card.addView(top);

        TextView perks = text(context, "✓  🎙 Ovozdan matn: gapirsangiz, xabar o'zi yoziladi\n✓  ⚡ Tezkor shablonlar har bir chatda\n✓  ⭐ Pro nishoni va reklamasiz Xabarchi\n✓  ⏸ Pauza: 7 kungacha, kunlar saqlanadi", 14, 0xeeffffff, false);
        perks.setLineSpacing(dp(3), 1f);
        card.addView(perks, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 14, 0, 0));

        TextView main = new TextView(context);
        main.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        main.setTypeface(AndroidUtilities.bold());
        main.setTextColor(0xff1f4fd0);
        main.setGravity(Gravity.CENTER);
        main.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(12), 0xffffffff, 0xffdde6ff));
        card.addView(main, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 46, 0, 16, 0, 0));

        LinearLayout links = new LinearLayout(context);
        links.setOrientation(LinearLayout.HORIZONTAL);
        links.setGravity(Gravity.CENTER);
        TextView left = link(context);
        TextView right = link(context);
        links.addView(left, LayoutHelper.createLinear(0, 40, 1f));
        links.addView(right, LayoutHelper.createLinear(0, 40, 1f));
        card.addView(links, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 40, 0, 6, 0, 0));

        left.setVisibility(View.GONE);
        right.setVisibility(View.GONE);
        links.setVisibility(View.GONE);

        long now = System.currentTimeMillis();
        if (quote == null) {
            status.setText(quoteLoading ? "Yuklanmoqda…" : "Ma'lumot olinmadi");
            main.setText(quoteLoading ? "…" : "Qayta urinish");
            main.setOnClickListener(v -> loadQuote());
        } else {
            long until = quote.optLong("proUntil", 0);
            long pausedLeft = quote.optLong("pausedLeft", 0);
            long pausedUntil = quote.optLong("pausedUntil", 0);
            long price = quote.optLong("priceUzs", 0);
            long fin = quote.optLong("finalUzs", price);
            int days = quote.optInt("days", 30);
            long giftUntil = quote.optLong("giftUntil", 0);
            if (giftUntil > now && until <= now && pausedLeft <= 0) {
                // the admin gave Pro to everybody for a while: nothing to pause or cancel, only to keep it after the gift
                status.setText("🎁 Sovg'a Pro · " + date(giftUntil) + " gacha");
                if (price > 0) {
                    main.setText("Sovg'adan keyin ham: " + som(fin) + " / " + days + " kun");
                    main.setOnClickListener(v -> openPay());
                } else {
                    main.setText("Sovg'a faol 🎁");
                    main.setOnClickListener(null);
                }
            } else if (until > now) {
                status.setText("Faol · " + date(until) + " gacha (" + daysLeft(until - now) + " kun)");
                main.setText("Muddatni uzaytirish");
                main.setOnClickListener(v -> openPay());
                links.setVisibility(View.VISIBLE);
                left.setVisibility(View.VISIBLE);
                left.setText("⏸  Pauza");
                left.setOnClickListener(v -> askPause());
                right.setVisibility(View.VISIBLE);
                right.setText("✕  Bekor qilish");
                right.setOnClickListener(v -> askCancel());
            } else if (pausedLeft > 0) {
                status.setText("Pauzada · " + daysLeft(pausedLeft) + " kun saqlangan"
                        + (pausedUntil > now ? " · " + date(pausedUntil) + " da o'zi davom etadi" : ""));
                main.setText("▶  Qayta yoqish");
                main.setOnClickListener(v -> changeSubscription("/pay/resume"));
                links.setVisibility(View.VISIBLE);
                right.setVisibility(View.VISIBLE);
                right.setText("✕  Bekor qilish");
                right.setOnClickListener(v -> askCancel());
            } else if (price > 0) {
                JSONObject disc = quote.optJSONObject("discount");
                status.setText(disc != null ? "−" + disc.optInt("pct") + "% chegirma hozir" : "Obuna yo'q");
                main.setText("Obuna bo'lish · " + som(fin) + " / " + days + " kun");
                main.setOnClickListener(v -> openPay());
                if (disc != null) {
                    links.setVisibility(View.VISIBLE);
                    left.setVisibility(View.VISIBLE);
                    left.setText(som(price));
                    left.setPaintFlags(left.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
                    left.setClickable(false);
                }
            } else {
                status.setText("Hozircha hamma imkoniyatlar bepul");
                main.setText("Bepul foydalanish");
                main.setOnClickListener(null);
            }
        }

        FrameLayout wrap = new FrameLayout(context);
        wrap.addView(card, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 12, 10, 12, 6));
        return wrap;
    }

    private static TextView text(Context context, String s, int sp, int color, boolean bold) {
        TextView t = new TextView(context);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(AndroidUtilities.bold());
        return t;
    }

    private static TextView link(Context context) {
        TextView t = text(context, "", 14, 0xffffffff, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(10), 0, 0x33ffffff));
        return t;
    }

    // ---- the list ---------------------------------------------------------------------------------------------------

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        AbugramConfig.load();

        items.add(UItem.asCustom(subscriptionCard(getContext() != null ? getContext() : getParentActivity())));

        items.add(UItem.asHeader("Xabarchi"));
        items.add(UItem.asButton(ID_INBOX, R.drawable.msg_message, "Xabarchi uz chati"));
        items.add(UItem.asButton(ID_CHANNEL, R.drawable.msg_channel, "Yangiliklar kanali"));
        items.add(UItem.asButton(ID_SHARE, R.drawable.msg_share, "Do'stlarga ulashish"));
        items.add(UItem.asButton(ID_UPDATE, R.drawable.msg_retry, "Yangilanishni tekshirish", AbugramVersion.name()));
        items.add(UItem.asButton(ID_SITE, R.drawable.msg_link, "Sayt", "tashlanov.uz"));
        if (AbugramConfig.isAdmin) {
            items.add(UItem.asButton(ID_ADMIN, R.drawable.msg_admins, "Admin panel"));
        }
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader("Pro imkoniyatlari"));
        boolean pro = AbugramAccess.isPro();
        java.util.ArrayList<String> templates = org.telegram.messenger.AbugramTemplates.list();
        for (int i = 0; i < templates.size(); i++) {
            String t = templates.get(i);
            items.add(UItem.asButton(ID_TEMPLATE_BASE + i, R.drawable.msg_saved, t.length() > 40 ? t.substring(0, 40) + "…" : t));
        }
        items.add(UItem.asButton(ID_TEMPLATE_ADD, R.drawable.msg_customize, "Shablon qo'shish"));
        items.add(UItem.asShadow(pro
                ? "Chatda 🎙 tugmasini bosing: gapirganingiz yoziladi. Bosib turing: shablonlar chiqadi. Shablonni o'chirish uchun ustiga bosing."
                : "🎙 Ovozdan matn va shablonlar Xabarchi Pro obunachilari uchun. Shablonlarni hozir tayyorlab qo'yishingiz mumkin."));

        if (AbugramConfig.ghostAllowed) {
            items.add(UItem.asHeader("Ko'rinmas rejim"));
            items.add(UItem.asCheck(ID_GHOST_READ, "\"O'qildi\" belgisini yubormaslik").setChecked(AbugramConfig.ghostRead));
            items.add(UItem.asCheck(ID_GHOST_TYPING, "\"Yozmoqda...\" ko'rsatmaslik").setChecked(AbugramConfig.ghostTyping));
            items.add(UItem.asCheck(ID_GHOST_ONLINE, "Onlayn ko'rinmaslik").setChecked(AbugramConfig.ghostOnline));
            items.add(UItem.asCheck(ID_GHOST_STORIES, "Story'larni yashirin ko'rish").setChecked(AbugramConfig.ghostStories));
            items.add(UItem.asCheck(ID_KEEP_DELETED, "O'chirilgan xabarlarni saqlash").setChecked(AbugramConfig.keepDeleted));
            items.add(UItem.asShadow("Telegram qoidalariga zid bo'lishi mumkin: ehtiyot bo'lib ishlating. O'chirilgan xabarlar faqat shu telefonda saqlanadi."));
        }

        items.add(UItem.asHeader("Ko'rinish"));
        items.add(UItem.asCheck(ID_HIDE_STORIES, "Story panelini yashirish").setChecked(AbugramConfig.hideStories));
        items.add(UItem.asCheck(ID_SHOW_SECONDS, "Vaqtni soniyagacha ko'rsatish").setChecked(AbugramConfig.showSeconds));
        items.add(UItem.asCheck(ID_SHOW_IDS, "Profilda ID ko'rsatish").setChecked(AbugramConfig.showIds));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader("Qo'ng'iroq va ochilish"));
        items.add(UItem.asCheck(ID_CONFIRM_CALLS, "Qo'ng'iroqdan oldin so'rash").setChecked(AbugramConfig.confirmCalls));
        items.add(UItem.asCheck(ID_SPLASH, "Ochilish animatsiyasi").setChecked(AbugramConfig.splash));
        items.add(UItem.asCheck(ID_SPLASH_SOUND, "Ochilish ovozi").setChecked(AbugramConfig.splashSound));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader("Ulanish (VPN'siz)"));
        boolean viaRelay = SharedConfig.currentProxy != null && "127.0.0.1".equals(SharedConfig.currentProxy.settings.getAddress());
        boolean proxyOn = SharedConfig.currentProxy != null && org.telegram.messenger.MessagesController.getGlobalMainSettings().getBoolean("proxy_enabled", false);
        String mode = !proxyOn ? "to'g'ridan" : viaRelay ? "Xabarchi relay" : "proxy";
        items.add(UItem.asButton(ID_PROXY, R.drawable.msg_language, "Proxy va ulanish usuli", mode));
        items.add(UItem.asButton(ID_DIAGNOSTICS, R.drawable.msg_info, "Ulanish holati"));
        items.add(UItem.asShadow("Xabarchi o'zi eng tez yo'lni tanlaydi: Rossiyadan tashqarida to'g'ridan, Rossiyada o'z relay'i orqali."));

        items.add(UItem.asShadow("Xabarchi uz " + AbugramVersion.name() + " · norasmiy Telegram ilovasi"));
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        boolean value;
        if (item.id >= ID_TEMPLATE_BASE) {
            final int index = item.id - ID_TEMPLATE_BASE;
            java.util.ArrayList<String> l = org.telegram.messenger.AbugramTemplates.list();
            if (index >= l.size()) return;
            new AlertDialog.Builder(getParentActivity())
                    .setTitle("Shablon")
                    .setMessage(l.get(index))
                    .setPositiveButton("O'chirish", (d, w) -> {
                        org.telegram.messenger.AbugramTemplates.remove(index);
                        refresh();
                    })
                    .setNegativeButton("Yopish", null)
                    .show();
            return;
        }
        switch (item.id) {
            case ID_GHOST_READ:
                value = AbugramConfig.ghostRead = !AbugramConfig.ghostRead;
                break;
            case ID_GHOST_TYPING:
                value = AbugramConfig.ghostTyping = !AbugramConfig.ghostTyping;
                break;
            case ID_GHOST_ONLINE:
                value = AbugramConfig.ghostOnline = !AbugramConfig.ghostOnline;
                break;
            case ID_GHOST_STORIES:
                value = AbugramConfig.ghostStories = !AbugramConfig.ghostStories;
                break;
            case ID_KEEP_DELETED:
                value = AbugramConfig.keepDeleted = !AbugramConfig.keepDeleted;
                break;
            case ID_HIDE_STORIES:
                value = AbugramConfig.hideStories = !AbugramConfig.hideStories;
                break;
            case ID_SHOW_IDS:
                value = AbugramConfig.showIds = !AbugramConfig.showIds;
                break;
            case ID_SHOW_SECONDS:
                value = AbugramConfig.showSeconds = !AbugramConfig.showSeconds;
                LocaleController.getInstance().abugramResetFormatterDay();
                break;
            case ID_CONFIRM_CALLS:
                value = AbugramConfig.confirmCalls = !AbugramConfig.confirmCalls;
                break;
            case ID_SPLASH:
                value = AbugramConfig.splash = !AbugramConfig.splash;
                break;
            case ID_SPLASH_SOUND:
                value = AbugramConfig.splashSound = !AbugramConfig.splashSound;
                break;
            case ID_TEMPLATE_ADD:
                addTemplate();
                return;
            case ID_ADMIN:
                Browser.openUrl(getParentActivity(), "https://abdulaziz0196.github.io/tashlanov.ru/abugram/admin.html");
                return;
            case ID_PROXY:
                presentFragment(new ProxyListActivity());
                return;
            case ID_DIAGNOSTICS:
                showDiagnostics();
                return;
            case ID_CHANNEL:
                Browser.openUrl(getParentActivity(), CHANNEL);
                return;
            case ID_INBOX:
                presentFragment(new AbugramInboxActivity());
                return;
            case ID_SHARE: {
                Intent intent = new Intent(Intent.ACTION_SEND);
                intent.setType("text/plain");
                intent.putExtra(Intent.EXTRA_TEXT, "Xabarchi uz — Telegram VPN'siz ishlaydi. Yuklab oling: " + SITE);
                try {
                    getParentActivity().startActivity(Intent.createChooser(intent, "Ulashish"));
                } catch (Throwable e) {
                    FileLog.e(e);
                }
                return;
            }
            case ID_UPDATE:
                Toast.makeText(getParentActivity(), "Tekshirilmoqda…", Toast.LENGTH_SHORT).show();
                AbugramUpdater.checkNow();
                return;
            case ID_SITE:
                Browser.openUrl(getParentActivity(), SITE);
                return;
            default:
                return;
        }
        AbugramConfig.save();
        if (view instanceof TextCheckCell) {
            ((TextCheckCell) view).setChecked(value);
        }
    }

    private void addTemplate() {
        Context context = getParentActivity();
        if (context == null) return;
        final org.telegram.ui.Components.EditTextBoldCursor field = new org.telegram.ui.Components.EditTextBoldCursor(context);
        field.setHint("Masalan: Salom! Hozir band edim, keyinroq yozaman.");
        field.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        field.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        field.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint));
        field.setMaxLines(6);
        field.setPadding(dp(4), dp(8), dp(4), dp(8));
        field.setBackground(null);
        field.setLineColors(Theme.getColor(Theme.key_dialogInputField), Theme.getColor(Theme.key_dialogInputFieldActivated), Theme.getColor(Theme.key_text_RedBold));
        FrameLayout box = new FrameLayout(context);
        box.addView(field, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 24, 6, 24, 0));
        new AlertDialog.Builder(context)
                .setTitle("Yangi shablon")
                .setView(box)
                .setPositiveButton("Saqlash", (d, w) -> {
                    if (!org.telegram.messenger.AbugramTemplates.add(field.getText().toString())) {
                        Toast.makeText(context, "Saqlanmadi (bo'sh yoki " + org.telegram.messenger.AbugramTemplates.MAX + " tadan ko'p)", Toast.LENGTH_SHORT).show();
                    }
                    refresh();
                })
                .setNegativeButton("Bekor", null)
                .show();
        field.requestFocus();
    }

    /** The last requests through the relay: what to send the admin when something does not go through. */
    private void showDiagnostics() {
        java.util.List<AbugramRelayBridge.Stat> stats = AbugramRelayBridge.getStats();
        StringBuilder b = new StringBuilder();
        if (stats.isEmpty()) {
            b.append("Relay orqali so'rov yo'q (hozir to'g'ridan ulangan bo'lishi mumkin).");
        } else {
            int count = 0;
            for (AbugramRelayBridge.Stat st : stats) {
                if (count++ >= 20) break;
                b.append("DC").append(st.dc).append(" · ").append(st.millis).append(" ms · ⬆")
                        .append(st.bytesOut / 1024).append(" KB ⬇").append(st.bytesIn / 1024).append(" KB · ")
                        .append(st.result).append('\n');
            }
            b.append("\nOvoz yoki video yuborilmasa, shu oynaning skrinshotini yuboring.");
        }
        new AlertDialog.Builder(getParentActivity())
                .setTitle("Ulanish holati")
                .setMessage(b.toString().trim())
                .setPositiveButton("Yopish", null)
                .show();
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}
