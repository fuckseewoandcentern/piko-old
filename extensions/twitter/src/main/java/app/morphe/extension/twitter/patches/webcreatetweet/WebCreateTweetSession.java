/*
 * Copyright (C) 2026 piko <https://github.com/crimera/piko>
 *
 * See the included NOTICE file for GPLv3 §7(b) terms that apply to this code.
 */

package app.morphe.extension.twitter.patches.webcreatetweet;

import android.webkit.CookieManager;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Web cookies used by the x.com CreateTweet endpoint. */
final class WebCreateTweetSession {
    static final String WEB_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36";

    final String authToken;
    final String ct0;
    final String userId;

    private WebCreateTweetSession(String authToken, String ct0, String userId) {
        this.authToken = authToken;
        this.ct0 = ct0;
        this.userId = userId;
    }

    static WebCreateTweetSession resolve(String postingUserId) {
        String cookies = readCookies();
        String authToken = cookieValue(cookies, "auth_token");
        String ct0 = cookieValue(cookies, "ct0");
        String userId = userIdFromTwid(cookieValue(cookies, "twid"));
        if (userId == null || userId.isEmpty()) userId = postingUserId;
        if (authToken == null || authToken.isEmpty()) return null;
        if (ct0 == null || ct0.isEmpty()) {
            ct0 = fetchCt0(authToken);
            if (ct0 == null || ct0.isEmpty()) return null;
            cookies = readCookies();
            String refreshedUser = userIdFromTwid(cookieValue(cookies, "twid"));
            if (refreshedUser != null && !refreshedUser.isEmpty()) userId = refreshedUser;
        }
        return new WebCreateTweetSession(authToken, ct0, userId == null ? "" : userId);
    }

    String cookieHeader() {
        StringBuilder cookie = new StringBuilder();
        cookie.append("auth_token=").append(authToken);
        cookie.append("; ct0=").append(ct0);
        if (userId != null && !userId.isEmpty()) {
            cookie.append("; twid=u%3D").append(userId);
        }
        return cookie.toString();
    }

    private static String readCookies() {
        try {
            CookieManager manager = CookieManager.getInstance();
            StringBuilder all = new StringBuilder();
            appendCookie(all, manager.getCookie("https://x.com"));
            appendCookie(all, manager.getCookie("https://twitter.com"));
            appendCookie(all, manager.getCookie("https://api.x.com"));
            appendCookie(all, manager.getCookie("https://api.twitter.com"));
            return all.toString();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void appendCookie(StringBuilder all, String cookie) {
        if (cookie == null || cookie.isEmpty()) return;
        if (all.length() > 0) all.append("; ");
        all.append(cookie);
    }

    static String cookieValue(String cookies, String name) {
        if (cookies == null) return null;
        String[] parts = cookies.split(";");
        String prefix = name + "=";
        for (String part : parts) {
            String trimmed = part.trim();
            if (trimmed.startsWith(prefix)) return trimmed.substring(prefix.length());
        }
        return null;
    }

    private static String userIdFromTwid(String twid) {
        if (twid == null || twid.isEmpty()) return null;
        String decoded = twid.replace("%3D", "=").replace("%3d", "=");
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < decoded.length(); i++) {
            char c = decoded.charAt(i);
            if (c >= '0' && c <= '9') digits.append(c);
        }
        return digits.length() == 0 ? null : digits.toString();
    }

    private static String fetchCt0(String authToken) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL("https://x.com/").openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(15000);
            connection.setRequestProperty("Cookie", "auth_token=" + authToken);
            connection.setRequestProperty("User-Agent", WEB_USER_AGENT);
            connection.getResponseCode();
            String ct0 = cookieFromResponse(connection, "ct0");
            if (ct0 != null) {
                CookieManager manager = CookieManager.getInstance();
                manager.setCookie("https://x.com", "ct0=" + ct0);
                manager.flush();
            }
            return ct0;
        } catch (IOException ignored) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static String cookieFromResponse(HttpURLConnection connection, String name) {
        Map<String, List<String>> headers = connection.getHeaderFields();
        if (headers == null) return null;
        for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
            if (entry.getKey() == null || !entry.getKey().equalsIgnoreCase("Set-Cookie")) continue;
            for (String header : entry.getValue()) {
                if (header == null) continue;
                String lower = header.toLowerCase(Locale.ROOT);
                String prefix = name.toLowerCase(Locale.ROOT) + "=";
                if (!lower.startsWith(prefix)) continue;
                int end = header.indexOf(';');
                return end < 0 ? header.substring(name.length() + 1) : header.substring(name.length() + 1, end);
            }
        }
        return cookieValue(CookieManager.getInstance().getCookie("https://x.com"), name);
    }
}
