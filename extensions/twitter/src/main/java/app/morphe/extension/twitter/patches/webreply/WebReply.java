/*
 * Copyright (C) 2026 piko <https://github.com/crimera/piko>
 *
 * See the included NOTICE file for GPLv3 §7(b) terms that apply to this code.
 */

package app.morphe.extension.twitter.patches.webreply;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;

import app.morphe.extension.twitter.Utils;
import app.morphe.extension.twitter.settings.Settings;

/** Opens the x.com reply composer in a web view when the setting is on. */
public final class WebReply {
    private static final String COMPOSER_ACTIVITY = "com.twitter.composer.ComposerActivity";

    private WebReply() {}

    /**
     * Called at the end of the composer host activity's onCreate.
     * Returns true when the native composer should close because the web reply opened.
     */
    public static boolean intercept(Activity activity) {
        try {
            if (activity == null || !COMPOSER_ACTIVITY.equals(activity.getClass().getName())) {
                return false;
            }
            if (!Boolean.TRUE.equals(Utils.getBooleanPref(Settings.MISC_REPLY_IN_WEBVIEW))) {
                return false;
            }

            Intent intent = activity.getIntent();
            if (intent == null || intent.hasExtra("quoted_tweet")) return false;
            if (intent.getLongExtra("draft_id", 0L) != 0L) return false;

            long replyId = intent.getLongExtra("replied_tweet_id", 0L);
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
