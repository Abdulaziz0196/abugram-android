package org.telegram.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;

import java.util.ArrayList;
import java.util.Collections;

/**
 * Xabarchi "Yangiliklar": the newest post of every channel the account follows, newest first, in one feed (avatar,
 * channel name, time, text and a picture); a tap opens the post in its channel. Built from the chats the app already
 * has, so it costs no extra requests.
 */
public class AbugramNewsActivity extends BaseFragment {

    private LinearLayout list;

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle("Yangiliklar");
        actionBar.setSubtitle("obuna bo'lgan kanallaringiz");
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) finishFragment();
            }
        });

        FrameLayout root = new FrameLayout(context);
        root.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundWhite));
        ScrollView scroll = new ScrollView(context);
        list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, AndroidUtilities.dp(4), 0, AndroidUtilities.dp(80));
        scroll.addView(list, new FrameLayout.LayoutParams(-1, -2));
        root.addView(scroll, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        fragmentView = root;
        fill(context);
        return fragmentView;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (list != null && getParentActivity() != null) fill(getParentActivity());
    }

    private static final class Post {
        TLRPC.Chat chat;
        MessageObject message;
    }

    private void fill(Context context) {
        list.removeAllViews();
        MessagesController mc = getMessagesController();
        ArrayList<Post> posts = new ArrayList<>();
        for (TLRPC.Dialog d : new ArrayList<>(mc.getAllDialogs())) {
            if (d.id >= 0) continue;
            TLRPC.Chat chat = mc.getChat(-d.id);
            if (chat == null || !ChatObject.isChannelAndNotMegaGroup(chat)) continue;
            ArrayList<MessageObject> msgs = mc.dialogMessage.get(d.id);
            if (msgs == null || msgs.isEmpty() || msgs.get(0) == null || msgs.get(0).messageOwner == null) continue;
            Post p = new Post();
            p.chat = chat;
            p.message = msgs.get(0);
            posts.add(p);
        }
        Collections.sort(posts, (a, b) -> Integer.compare(b.message.messageOwner.date, a.message.messageOwner.date));

        if (posts.isEmpty()) {
            TextView empty = new TextView(context);
            empty.setText("Hozircha yangilik yo'q.\nKanallarga obuna bo'ling, ularning yangi postlari shu yerda chiqadi.");
            empty.setGravity(Gravity.CENTER);
            empty.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            empty.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
            list.addView(empty, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 80, 24, 0));
            return;
        }
        for (Post p : posts) {
            list.addView(row(context, p));
        }
    }

    private View row(Context context, Post p) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(10), AndroidUtilities.dp(14), AndroidUtilities.dp(10));
        row.setBackground(Theme.getSelectorDrawable(false));

        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        row.addView(column, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        // avatar, channel name and time on one line
        LinearLayout head = new LinearLayout(context);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        BackupImageView avatar = new BackupImageView(context);
        avatar.setRoundRadius(AndroidUtilities.dp(11));
        avatar.setForUserOrChat(p.chat, new AvatarDrawable(p.chat));
        head.addView(avatar, LayoutHelper.createLinear(22, 22, 0, 0, 8, 0));
        TextView name = new TextView(context);
        name.setText(p.chat.title);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        name.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        head.addView(name, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0f, 0, 0, 6, 0));
        TextView time = new TextView(context);
        time.setText(LocaleController.stringForMessageListDate(p.message.messageOwner.date));
        time.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        time.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
        head.addView(time, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        column.addView(head, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextView text = new TextView(context);
        text.setText(postText(p.message));
        text.setMaxLines(3);
        text.setEllipsize(TextUtils.TruncateAt.END);
        text.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        text.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        column.addView(text, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 0));

        // the post's picture (photo, video or link preview), on the right
        MessageObject m = p.message;
        if (m.photoThumbs != null && !m.photoThumbs.isEmpty()) {
            TLRPC.PhotoSize big = FileLoader.getClosestPhotoSizeWithSize(m.photoThumbs, AndroidUtilities.dp(160));
            TLRPC.PhotoSize small = FileLoader.getClosestPhotoSizeWithSize(m.photoThumbs, 40);
            if (big != null) {
                BackupImageView pic = new BackupImageView(context);
                pic.setRoundRadius(AndroidUtilities.dp(10));
                pic.setImage(ImageLocation.getForObject(big, m.photoThumbsObject), "80_80", ImageLocation.getForObject(small, m.photoThumbsObject), "80_80_b", 0, m);
                row.addView(pic, LayoutHelper.createLinear(80, 80, Gravity.CENTER_VERTICAL, 10, 0, 0, 0));
            }
        }

        final long chatId = p.chat.id;
        final int messageId = m.getId();
        row.setOnClickListener(v -> {
            Bundle args = new Bundle();
            args.putLong("chat_id", chatId);
            args.putInt("message_id", messageId);
            presentFragment(new ChatActivity(args));
        });

        LinearLayout wrap = new LinearLayout(context);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        View divider = new View(context);
        divider.setBackgroundColor(getThemedColor(Theme.key_divider));
        wrap.addView(divider, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 14, 0, 14, 0));
        return wrap;
    }

    private static CharSequence postText(MessageObject m) {
        String s = m.messageOwner.message;
        if (!TextUtils.isEmpty(s)) return s;
        if (m.isPhoto()) return "📷 Rasm";
        if (m.isVideo()) return "🎬 Video";
        if (m.isVoice()) return "🎤 Ovozli xabar";
        if (m.isMusic()) return "🎵 Musiqa";
        if (m.messageText != null) return m.messageText;
        return "";
    }
}
