package org.telegram.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.format.DateFormat;
import android.text.util.Linkify;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AbugramInbox;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.SizeNotifierFrameLayout;

import java.util.Calendar;
import java.util.Date;
import java.util.List;

/** "Xabarchi uz" chat: messages from the admin panel, shown like an ordinary incoming chat (wallpaper, bubbles, dates). */
public class AbugramInboxActivity extends BaseFragment {

    private static float dp(float v) {
        return AndroidUtilities.dp(v);
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle("Xabarchi uz");
        actionBar.setSubtitle("xizmat xabarlari");
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) finishFragment();
            }
        });

        SizeNotifierFrameLayout root = new SizeNotifierFrameLayout(context);
        try {
            root.setBackgroundImage(Theme.getCachedWallpaperNonBlocking(), Theme.isWallpaperMotion());
        } catch (Throwable ignore) {
        }
        fragmentView = root;

        ScrollView scroll = new ScrollView(context);
        scroll.setClipToPadding(false);
        LinearLayout col = new LinearLayout(context);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(8), AndroidUtilities.dp(8), AndroidUtilities.dp(8));
        scroll.addView(col, new FrameLayout.LayoutParams(-1, -2));
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(-1, -1, Gravity.TOP);
        slp.bottomMargin = AndroidUtilities.dp(56);
        root.addView(scroll, slp);

        // our ad, pinned at the top like in other chats: for everybody, subscribers too; a tap opens its link
        org.telegram.ui.Components.AbugramAdCard[] adHolder = new org.telegram.ui.Components.AbugramAdCard[1];
        org.telegram.ui.Components.AbugramAdCard ad = new org.telegram.ui.Components.AbugramAdCard(context, () -> {
            org.telegram.ui.Components.AbugramAdCard a = adHolder[0];
            int top = a != null && a.isAdShown() ? AndroidUtilities.dp(org.telegram.ui.Components.AbugramAdCard.CARD_DP + 12) : 0;
            scroll.setPadding(0, top, 0, 0);
        });
        adHolder[0] = ad;
        FrameLayout.LayoutParams alp = new FrameLayout.LayoutParams(-1, AndroidUtilities.dp(org.telegram.ui.Components.AbugramAdCard.CARD_DP), Gravity.TOP);
        alp.leftMargin = alp.rightMargin = AndroidUtilities.dp(8);
        alp.topMargin = AndroidUtilities.dp(6);
        root.addView(ad, alp);
        ad.load();

        // bottom bar, like a channel you cannot write to
        TextView bottom = new TextView(context);
        bottom.setText("Bu chatga faqat Xabarchi uz yozadi");
        bottom.setGravity(Gravity.CENTER);
        bottom.setTextSize(15);
        bottom.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
        bottom.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundWhite));
        root.addView(bottom, new FrameLayout.LayoutParams(-1, AndroidUtilities.dp(56), Gravity.BOTTOM));

        List<AbugramInbox.Msg> list = AbugramInbox.list();
        int bubbleColor = getThemedColor(Theme.key_chat_inBubble);
        int textColor = getThemedColor(Theme.key_chat_messageTextIn);
        int timeColor = getThemedColor(Theme.key_chat_inTimeText);
        int linkColor = getThemedColor(Theme.key_chat_messageLinkIn);
        int serviceBg = getThemedColor(Theme.key_chat_serviceBackground);
        int serviceText = getThemedColor(Theme.key_chat_serviceText);

        if (list.isEmpty()) {
            col.addView(pill(context, "Hozircha xabar yo'q", serviceBg, serviceText), centered());
        }
        int lastDay = -1;
        for (AbugramInbox.Msg m : list) {
            long ms = m.created < 100000000000L ? m.created * 1000L : m.created;
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(ms);
            int day = c.get(Calendar.YEAR) * 1000 + c.get(Calendar.DAY_OF_YEAR);
            if (day != lastDay) {
                lastDay = day;
                Calendar now = Calendar.getInstance();
                String label = (now.get(Calendar.YEAR) * 1000 + now.get(Calendar.DAY_OF_YEAR) == day) ? "Bugun" : DateFormat.format("d-MMMM", new Date(ms)).toString();
                col.addView(pill(context, label, serviceBg, serviceText), centered());
            }

            LinearLayout b = new LinearLayout(context);
            b.setOrientation(LinearLayout.VERTICAL);
            b.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(7), AndroidUtilities.dp(10), AndroidUtilities.dp(5));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(bubbleColor);
            bg.setCornerRadii(new float[]{dp(18), dp(18), dp(18), dp(18), dp(18), dp(18), dp(5), dp(5)});
            b.setBackground(bg);
            if (m.title != null && !m.title.isEmpty()) {
                TextView title = new TextView(context);
                title.setText(m.title);
                title.setTextColor(linkColor);
                title.setTypeface(Typeface.DEFAULT_BOLD);
                title.setTextSize(15);
                b.addView(title);
            }
            TextView body = new TextView(context);
            body.setText(m.body);
            body.setTextColor(textColor);
            body.setLinkTextColor(linkColor);
            body.setTextSize(16);
            linkify(body);
            b.addView(body);
            TextView time = new TextView(context);
            time.setText(DateFormat.format("HH:mm", new Date(ms)));
            time.setTextColor(timeColor);
            time.setTextSize(12);
            time.setGravity(Gravity.END);
            b.addView(time, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.topMargin = AndroidUtilities.dp(4);
            lp.rightMargin = AndroidUtilities.dp(56);
            col.addView(b, lp);
            if (m.url != null && !m.url.isEmpty()) {
                final String bubbleUrl = m.url;
                b.setOnClickListener(v -> Browser.openUrl(getParentActivity(), bubbleUrl)); // a tap on the message opens its link
            }

            if (m.url != null && !m.url.isEmpty()) {
                TextView btn = new TextView(context);
                btn.setText(m.btn != null && !m.btn.isEmpty() ? m.btn : "Ochish");
                btn.setTextColor(serviceText);
                btn.setTypeface(Typeface.DEFAULT_BOLD);
                btn.setGravity(Gravity.CENTER);
                btn.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(9), AndroidUtilities.dp(14), AndroidUtilities.dp(9));
                GradientDrawable bb = new GradientDrawable();
                bb.setColor(serviceBg);
                bb.setCornerRadius(dp(12));
                btn.setBackground(bb);
                final String url = m.url;
                btn.setOnClickListener(v -> Browser.openUrl(getParentActivity(), url));
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
                blp.topMargin = AndroidUtilities.dp(3);
                blp.rightMargin = AndroidUtilities.dp(56);
                col.addView(btn, blp);
            }
        }
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
        AbugramInbox.markRead();
        return fragmentView;
    }

    /**
     * Links in a message open like in any chat: web addresses, t.me links (inside the app) and @usernames; the text is
     * still selectable-free so a tap on plain text does nothing.
     */
    private void linkify(TextView body) {
        CharSequence text = body.getText();
        android.text.SpannableString sp = new android.text.SpannableString(text);
        Linkify.addLinks(sp, Linkify.WEB_URLS);
        java.util.regex.Matcher mm = java.util.regex.Pattern.compile("(?<![\\w/.])@([A-Za-z][A-Za-z0-9_]{3,31})").matcher(text);
        while (mm.find()) {
            sp.setSpan(new android.text.style.URLSpan("https://t.me/" + mm.group(1)), mm.start(), mm.end(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        for (android.text.style.URLSpan u : sp.getSpans(0, sp.length(), android.text.style.URLSpan.class)) {
            final String url = u.getURL();
            int a = sp.getSpanStart(u), e = sp.getSpanEnd(u);
            sp.removeSpan(u);
            sp.setSpan(new android.text.style.ClickableSpan() {
                @Override
                public void onClick(View widget) {
                    Browser.openUrl(getParentActivity(), url);
                }
            }, a, e, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        body.setText(sp);
        body.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
    }

    private static TextView pill(Context context, String text, int bg, int fg) {
        TextView t = new TextView(context);
        t.setText(text);
        t.setTextColor(fg);
        t.setTextSize(14);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(4), AndroidUtilities.dp(10), AndroidUtilities.dp(4));
        GradientDrawable d = new GradientDrawable();
        d.setColor(bg);
        d.setCornerRadius(AndroidUtilities.dp(13));
        t.setBackground(d);
        return t;
    }

    private static LinearLayout.LayoutParams centered() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        lp.topMargin = AndroidUtilities.dp(10);
        lp.bottomMargin = AndroidUtilities.dp(4);
        return lp;
    }
}
