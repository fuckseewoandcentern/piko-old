/*
 * Copyright (C) 2026 piko <https://github.com/crimera/piko>
 *
 * See the included NOTICE file for GPLv3 §7(b) terms that apply to this code.
 */

package app.morphe.extension.twitter.patches.webreply;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import java.lang.reflect.Method;

import app.morphe.extension.twitter.settings.Settings;

/**
 * Opens the x.com reply composer in a web view when the setting is on.
 * New posts, quotes, edits, and drafts stay on the native composer.
 */
public final class WebReply {
    private static final String COMPOSER_ACTIVITY = "com.twitter.composer.ComposerActivity";

    private WebReply() {}

    /**
     * Called at the end of ComposerActivity.onCreate.
     * Returns true only when a reply web view was opened and the native composer should close.
     */
    public static boolean intercept(Activity activity) {
        try {
            if (activity == null || !COMPOSER_ACTIVITY.equals(activity.getClass().getName())) {
                return false;
            }
            if (!enabled(activity)) return false;

            Intent intent = activity.getIntent();
            if (intent == null) return false;
            if (intent.hasExtra("quoted_tweet")) return false;
            if (intent.getLongExtra("edit_tweet_id", -1L) > 0L) return false;
            if (intent.getLongExtra("draft_id", 0L) != 0L) return false;

            long replyId = replyIdFromTweet(intent);
            if (replyId <= 0L) replyId = intent.getLongExtra("replied_tweet_id", 0L);
            if (replyId <= 0L) replyId = replyIdFromUri(intent.getData());
            if (replyId <= 0L) return false;

            Intent web = new Intent(activity, WebReplyActivity.class);
            web.putExtra(WebReplyActivity.EXTRA_STATUS_ID, Long.toString(replyId));
            activity.startActivity(web);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean enabled(Activity activity) {
        try {
            return activity
                    .getSharedPreferences(Settings.SHARED_PREF_NAME, Context.MODE_PRIVATE)
                    .getBoolean(Settings.MISC_REPLY_IN_WEBVIEW.key, false);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static long replyIdFromTweet(Intent intent) {
        try {
            Object tweet = intent.getParcelableExtra("replied_tweet");
            if (tweet == null) return 0L;
            Method getId = tweet.getClass().getMethod("getId");
            Object value = getId.invoke(tweet);
            if (value instanceof Number) return ((Number) value).longValue();
        } catch (Throwable ignored) {
            // A missing reply parcel means this composer session is not a reply.
        }
        return 0L;
    }

    private static long replyIdFromUri(Uri data) {
        if (data == null) return 0L;
        String value = data.getQueryParameter("in_reply_to_status_id");
        if (value == null || value.isEmpty()) value = data.getQueryParameter("in_reply_to");
        if (value == null || value.isEmpty()) return 0L;
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException ignored) {
            return 0L;
        }
    }
}
