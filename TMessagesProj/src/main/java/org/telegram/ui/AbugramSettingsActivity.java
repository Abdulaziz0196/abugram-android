package org.telegram.ui;

import android.view.View;

import org.telegram.messenger.AbugramConfig;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.SharedConfig;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

/** Settings → Abugram: the Abugram feature switches. */
public class AbugramSettingsActivity extends UniversalFragment {

    private static final int ID_GHOST_READ = 1;
    private static final int ID_GHOST_TYPING = 2;
    private static final int ID_GHOST_ONLINE = 3;
    private static final int ID_GHOST_STORIES = 4;
    private static final int ID_KEEP_DELETED = 5;
    private static final int ID_HIDE_STORIES = 7;
    private static final int ID_SHOW_IDS = 8;
    private static final int ID_PROXY = 9;
    private static final int ID_ADMIN = 12;
    private static final int ID_SHOW_SECONDS = 10;
    private static final int ID_CONFIRM_CALLS = 11;
    private static final int ID_SPLASH = 20;
    private static final int ID_SPLASH_SOUND = 21;
    private static final int ID_SUBSCRIBE = 30;
    private static final int ID_PAUSE = 31;
    private static final int ID_RESUME = 32;

    /** the last /pay/quote answer; null until it arrives (the screen shows nothing loud meanwhile) */
    private static org.json.JSONObject quote;
    private boolean quoteLoading;

    @Override
    public boolean onFragmentCreate() {
        loadQuote();
        return super.onFragmentCreate();
    }

    private void loadQuote() {
        final long uid = org.telegram.messenger.AbugramAccess.currentUid;
        if (uid == 0 || quoteLoading) return;
        quoteLoading = true;
        org.telegram.messenger.Utilities.globalQueue.postRunnable(() -> {
            org.json.JSONObject q = null;
            try {
                q = new org.json.JSONObject(org.telegram.messenger.AbugramAccess.request("GET",
                        org.telegram.messenger.AbugramProxy.RELAY + "/pay/quote?uid=" + uid, null));
            } catch (Throwable e) {
                org.telegram.messenger.FileLog.e(e);
            }
            final org.json.JSONObject result = q;
            org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
                quoteLoading = false;
                if (result != null) quote = result;
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
            });
        });
    }

    private void changeSubscription(String path) {
        final long uid = org.telegram.messenger.AbugramAccess.currentUid;
        if (uid == 0) return;
        org.telegram.messenger.Utilities.globalQueue.postRunnable(() -> {
            String error = null;
            org.json.JSONObject q = null;
            try {
                q = new org.json.JSONObject(org.telegram.messenger.AbugramAccess.request("POST",
                        org.telegram.messenger.AbugramProxy.RELAY + path, "{\"uid\":" + uid + "}"));
                if (q.has("error")) {
                    error = q.optString("error");
                    q = null;
                }
            } catch (Throwable e) {
                org.telegram.messenger.FileLog.e(e);
                error = "Bajarib bo'lmadi. Keyinroq urinib ko'ring.";
            }
            final org.json.JSONObject result = q;
            final String err = error;
            org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
                if (result != null) {
                    quote = result;
                    org.telegram.messenger.AbugramAccess.refreshSoon();
                }
                if (err != null && getParentActivity() != null) {
                    android.widget.Toast.makeText(getParentActivity(), err, android.widget.Toast.LENGTH_LONG).show();
                }
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
            });
        });
    }

    private static String som(long uzs) {
        java.text.DecimalFormatSymbols sym = new java.text.DecimalFormatSymbols(java.util.Locale.US);
        sym.setGroupingSeparator(' ');
        return new java.text.DecimalFormat("#,###", sym).format(uzs) + " so'm";
    }

    private void fillSubscription(ArrayList<UItem> items) {
        items.add(UItem.asHeader("Obuna / Подписка"));
        if (quote == null) {
            items.add(UItem.asButton(ID_SUBSCRIBE, "Xabarchi Pro", quoteLoading ? "..." : ""));
            items.add(UItem.asShadow("Obuna ixtiyoriy: ilova obunasiz ham ishlayveradi."));
            return;
        }
        long until = quote.optLong("proUntil", 0);
        long pausedLeft = quote.optLong("pausedLeft", 0);
        long price = quote.optLong("priceUzs", 0);
        long fin = quote.optLong("finalUzs", price);
        int days = quote.optInt("days", 30);
        if (until > System.currentTimeMillis()) {
            String date = new java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.US).format(new java.util.Date(until));
            items.add(UItem.asButton(ID_SUBSCRIBE, "Xabarchi Pro", "faol, " + date + " gacha"));
            items.add(UItem.asButton(ID_PAUSE, "Obunani to'xtatish (pauza)"));
            items.add(UItem.asShadow("To'xtatsangiz qolgan kunlar saqlanadi: istalgan payt \"Qayta yoqish\" bilan davom etadi."));
        } else if (pausedLeft > 0) {
            long left = Math.max(1, (pausedLeft + 86399999L) / 86400000L);
            items.add(UItem.asButton(ID_SUBSCRIBE, "Xabarchi Pro", "to'xtatilgan, " + left + " kun qolgan"));
            items.add(UItem.asButton(ID_RESUME, "Qayta yoqish"));
            items.add(UItem.asShadow("Qolgan " + left + " kun shu zahoti davom etadi."));
        } else if (price > 0) {
            String value = som(fin) + " / " + days + " kun";
            items.add(UItem.asButton(ID_SUBSCRIBE, "Xabarchi Pro", value));
            org.json.JSONObject disc = quote.optJSONObject("discount");
            items.add(UItem.asShadow(disc != null
                    ? "Hozir " + disc.optInt("pct") + "% chegirma (" + som(price) + " o'rniga). Obuna ixtiyoriy: ilova obunasiz ham ishlayveradi."
                    : "Obuna ixtiyoriy: ilova obunasiz ham ishlayveradi."));
        } else {
            items.add(UItem.asButton(ID_SUBSCRIBE, "Xabarchi Pro", "hozircha bepul"));
            items.add(UItem.asShadow("Hozir hamma imkoniyatlar bepul."));
        }
    }

    @Override
    protected CharSequence getTitle() {
        return "Xabarchi";
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        AbugramConfig.load();
        fillSubscription(items);

        if (AbugramConfig.isAdmin) {
            items.add(UItem.asButton(ID_ADMIN, 0, "Admin panel"));
            items.add(UItem.asShadow("Reklamalar, statistika va ruxsat berilganlar."));
        }

        if (AbugramConfig.ghostAllowed) {
            items.add(UItem.asHeader("Ko'rinmas rejim / Режим невидимки"));
            items.add(UItem.asCheck(ID_GHOST_READ, "\"O'qildi\" belgisini yubormaslik").setChecked(AbugramConfig.ghostRead));
            items.add(UItem.asCheck(ID_GHOST_TYPING, "\"Yozmoqda...\" ko'rsatmaslik").setChecked(AbugramConfig.ghostTyping));
            items.add(UItem.asCheck(ID_GHOST_ONLINE, "Onlayn ko'rinmaslik").setChecked(AbugramConfig.ghostOnline));
            items.add(UItem.asCheck(ID_GHOST_STORIES, "Story'larni yashirin ko'rish").setChecked(AbugramConfig.ghostStories));
            items.add(UItem.asShadow("Bu sozlamalar Telegram qoidalariga zid bo'lishi mumkin: ehtiyot bo'lib ishlating."));
        }

        if (AbugramConfig.ghostAllowed) {
            items.add(UItem.asHeader("Xabarlar / Сообщения"));
            items.add(UItem.asCheck(ID_KEEP_DELETED, "O'chirilgan xabarlarni saqlab qolish").setChecked(AbugramConfig.keepDeleted));
            items.add(UItem.asShadow("O'chirilgan xabarlar faqat shu telefonda, ilova ochiq paytda kelgan o'chirishlar uchun saqlanadi."));
        }

        items.add(UItem.asHeader("Ko'rinish / Внешний вид"));
        items.add(UItem.asCheck(ID_HIDE_STORIES, "Story panelini yashirish").setChecked(AbugramConfig.hideStories));
        items.add(UItem.asCheck(ID_SHOW_SECONDS, "Vaqtni soniyagacha ko'rsatish").setChecked(AbugramConfig.showSeconds));
        items.add(UItem.asCheck(ID_SHOW_IDS, "Profilda ID ko'rsatish").setChecked(AbugramConfig.showIds));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader("Qo'ng'iroqlar / Звонки"));
        items.add(UItem.asCheck(ID_CONFIRM_CALLS, "Qo'ng'iroqdan oldin so'rash").setChecked(AbugramConfig.confirmCalls));
        items.add(UItem.asCheck(ID_SPLASH, "Ochilish animatsiyasi").setChecked(AbugramConfig.splash));
        items.add(UItem.asCheck(ID_SPLASH_SOUND, "Ochilish ovozi").setChecked(AbugramConfig.splashSound));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader("Versiya / Версия"));
        items.add(UItem.asShadow("Xabarchi " + org.telegram.messenger.AbugramVersion.name() + " (veb bilan bir xil raqam)"));

        items.add(UItem.asHeader("Diagnostika / Диагностика"));
        java.util.List<org.telegram.messenger.AbugramRelayBridge.Stat> stats = org.telegram.messenger.AbugramRelayBridge.getStats();
        if (stats.isEmpty()) {
            items.add(UItem.asShadow("Hali so'rov yo'q."));
        } else {
            StringBuilder b = new StringBuilder();
            int count = 0;
            for (org.telegram.messenger.AbugramRelayBridge.Stat st : stats) {
                if (count++ >= 20) break;
                b.append("DC").append(st.dc).append(" · ").append(st.millis).append(" ms · ⬆")
                        .append(st.bytesOut / 1024).append(" KB ⬇").append(st.bytesIn / 1024).append(" KB · ")
                        .append(st.result).append('\n');
            }
            items.add(UItem.asShadow(b.toString().trim()));
        }
        items.add(UItem.asShadow("Ovozli yoki video xabar yuborilmasa, shu ro'yxatning skrinshotini yuboring: qaysi so'rov uzoq ketayotganini ko'rsatadi."));

        items.add(UItem.asHeader("VPN'siz ulanish / Без VPN"));
        items.add(UItem.asButton(ID_PROXY, 0, "Proxy ro'yxati va almashtirish"));
        boolean viaRelay = SharedConfig.currentProxy != null && "127.0.0.1".equals(SharedConfig.currentProxy.settings.getAddress());
        items.add(UItem.asShadow(viaRelay
                ? "Hozir: Xabarchi relay orqali (oddiy HTTPS so'rovlar). VPN kerak emas."
                : "Xabarchi Telegram'ga o'zining relay'i orqali oddiy HTTPS so'rovlar bilan ulanadi. " +
                (SharedConfig.currentProxy != null ? "Hozir: " + SharedConfig.currentProxy.settings.getAddress() : "")));
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        boolean value;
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
            case ID_ADMIN:
                org.telegram.messenger.browser.Browser.openUrl(getParentActivity(), "https://tashlanov.uz/xabarchi/admin/");
                return;
            case ID_PAUSE:
                new org.telegram.ui.ActionBar.AlertDialog.Builder(getParentActivity())
                        .setTitle("Obunani to'xtatish")
                        .setMessage("Qolgan kunlar saqlanadi va \"Qayta yoqish\" bilan darhol davom etadi. To'xtatilsinmi?")
                        .setPositiveButton("To'xtatish", (d, w) -> changeSubscription("/pay/pause"))
                        .setNegativeButton("Bekor", null)
                        .show();
                return;
            case ID_RESUME:
                changeSubscription("/pay/resume");
                return;
            case ID_SUBSCRIBE:
                if (quote != null && quote.optLong("priceUzs", 0) <= 0 && quote.optLong("proUntil", 0) <= System.currentTimeMillis()) {
                    return;
                }
                org.telegram.messenger.browser.Browser.openUrl(getParentActivity(),
                        "https://tashlanov.uz/xabarchi/pay/?uid=" + org.telegram.messenger.AbugramAccess.currentUid);
                return;
            case ID_PROXY:
                presentFragment(new ProxyListActivity());
                return;
            default:
                return;
        }
        AbugramConfig.save();
        if (view instanceof TextCheckCell) {
            ((TextCheckCell) view).setChecked(value);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        loadQuote();
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}
