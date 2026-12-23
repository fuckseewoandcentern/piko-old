/*
 * Copyright (C) 2026 piko <https://github.com/crimera/piko>
 *
 * See the included NOTICE file for GPLv3 §7(b) terms that apply to this code.
 */

package app.morphe.extension.twitter.patches.webcreatetweet;

import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import app.morphe.extension.shared.Utils;
import okhttp3.HttpUrl;
import okhttp3.Request;

/**
 * Rewrites native CreateTweet / CreateNoteTweet calls onto the x.com web endpoint,
 * matching NeoFreeBird's web posting path. Replies and quotes use the same mutation.
 */
public final class WebCreateTweetPatch {
    private static final String WEB_BEARER =
            "Bearer AAAAAAAAAAAAAAAAAAAAANRILgAAAAAAnNwIzUejRCOuH5E6I8xnZz4puTs%3D1Zv7ttfk8LF81IUq16cHjhLTvJu4FA33AGWWjCpTnA";
    private static final String CREATE_NOTE_TWEET_QUERY_ID = "SZfgMjZCY6hPBEzJ4h0K9Q";
    private static final String[] STRIPPED_HEADERS = {
            "Authorization",
            "authorization",
            "X-Twitter-Client-DeviceID",
            "X-Twitter-Client-Version",
            "X-Twitter-Client",
            "X-Twitter-API-Version",
            "X-Twitter-Client-Limit-Ad-Tracking",
            "X-B3-TraceId",
            "Timezone",
            "kdt",
            "X-Client-UUID",
            "Host",
    };

    private static long lastToastAt;

    private WebCreateTweetPatch() {}

    static Request rewrite(Request request) {
        if (request == null) return null;
        HttpUrl url = request.url();
        if (url == null) return null;
        String path = url.encodedPath();
        if (path == null || !isCreateTweetPath(path)) return null;
        if (url.host().equals("x.com") && path.startsWith("/i/api/") && request.header("x-client-transaction-id") != null) {
            return null;
        }

        String postingUserId = userIdFromAuthorization(request.header("Authorization"));
        WebCreateTweetSession session = WebCreateTweetSession.resolve(postingUserId);
        if (session == null) {
            toast("No web login cookies for posting. Open x.com once in the app, then try again.");
            return null;
        }

        HttpUrl webUrl = webUrl(url, path);
        String transactionPath = transactionPath(webUrl.encodedPath());
        String transactionId = WebCreateTweetTransactionId.mint(session, transactionPath, request.method());
        if (transactionId == null) {
            toast("Could not create the web posting token.");
            return null;
        }

        Request.Builder builder = request.newBuilder().url(webUrl);
        for (String header : STRIPPED_HEADERS) builder.removeHeader(header);
        builder.header("authorization", WEB_BEARER);
        builder.header("x-twitter-auth-type", "OAuth2Session");
        builder.header("x-twitter-active-user", "yes");
        builder.header("x-csrf-token", session.ct0);
        builder.header("Cookie", session.cookieHeader());
        builder.header("x-client-transaction-id", transactionId);
        return builder.build();
    }

    private static boolean isCreateTweetPath(String path) {
        return path.endsWith("/CreateTweet") || path.endsWith("/CreateNoteTweet");
    }

    private static HttpUrl webUrl(HttpUrl url, String path) {
        HttpUrl.Builder builder = url.newBuilder().scheme("https").host("x.com");
        if (path.endsWith("/CreateNoteTweet")) {
            builder.encodedPath("/i/api/graphql/" + CREATE_NOTE_TWEET_QUERY_ID + "/CreateNoteTweet");
        } else if (!path.startsWith("/i/api/")) {
            int graphql = path.indexOf("/graphql/");
            builder.encodedPath("/i/api" + path.substring(graphql));
        }
        return builder.build();
    }

    /** The web generator expects the client path, without the /i/api prefix. */
    private static String transactionPath(String path) {
        if (path.startsWith("/i/api/")) return path.substring("/i/api".length());
        return path;
    }

    private static String userIdFromAuthorization(String authorization) {
        if (authorization == null) return null;
        String marker = "oauth_token=\"";
        int start = authorization.indexOf(marker);
        if (start < 0) return null;
        start += marker.length();
        int end = authorization.indexOf('"', start);
        if (end < 0) return null;
        String token = authorization.substring(start, end);
        int dash = token.indexOf('-');
        return dash < 0 ? token : token.substring(0, dash);
    }

    private static void toast(String message) {
        try {
            long now = System.currentTimeMillis();
            if (now - lastToastAt < 30000) return;
            lastToastAt = now;
            new Handler(Looper.getMainLooper()).post(() -> {
                try {
                    android.content.Context context = Utils.getContext();
                    if (context != null) Toast.makeText(context, message, Toast.LENGTH_LONG).show();
                } catch (Throwable ignored) {
                    // Startup can reach a request before the application context exists.
                }
            });
        } catch (Throwable ignored) {
            // A missing looper must not fail the request.
        }
    }
}
