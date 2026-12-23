/*
 * Copyright (C) 2026 piko <https://github.com/crimera/piko>
 *
 * See the included NOTICE file for GPLv3 §7(b) terms that apply to this code.
 */

package app.morphe.extension.twitter.patches.webcreatetweet;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import app.morphe.extension.shared.Utils;

/** Mints x-client-transaction-id with the x.com web client's own generator. */
final class WebCreateTweetTransactionId {
    private static final Object LOCK = new Object();
    private static WebView helper;
    private static boolean pageReady;

    private WebCreateTweetTransactionId() {}

    static String mint(WebCreateTweetSession session, String path, String method) {
        synchronized (LOCK) {
            if (Looper.myLooper() == Looper.getMainLooper()) return null;
            CountDownLatch done = new CountDownLatch(1);
            AtomicReference<String> token = new AtomicReference<>();
            new Handler(Looper.getMainLooper()).post(() -> start(session, path, method, token, done));
            try {
                if (!done.await(25, TimeUnit.SECONDS)) return null;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            }
            String value = token.get();
            if (value == null || value.startsWith("ERR:") || value.length() <= 10) return null;
            return value;
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private static void start(
            WebCreateTweetSession session,
            String path,
            String method,
            AtomicReference<String> token,
            CountDownLatch done
    ) {
        try {
            Context context = Utils.getContext();
            CookieManager cookies = CookieManager.getInstance();
            cookies.setAcceptCookie(true);
            cookies.setCookie("https://x.com", "auth_token=" + session.authToken);
            cookies.setCookie("https://x.com", "ct0=" + session.ct0);
            if (session.userId != null && !session.userId.isEmpty()) {
                cookies.setCookie("https://x.com", "twid=u%3D" + session.userId);
            }
            cookies.flush();

            if (helper == null) {
                helper = new WebView(context);
                WebSettings settings = helper.getSettings();
                settings.setJavaScriptEnabled(true);
                settings.setDomStorageEnabled(true);
                settings.setUserAgentString(WebCreateTweetSession.WEB_USER_AGENT);
            }

            helper.setWebViewClient(new WebViewClient() {
                @Override
                public void onPageFinished(WebView view, String url) {
                    pageReady = true;
                    evaluate(view, path, method, token, done, 0);
                }
            });

            if (pageReady) {
                evaluate(helper, path, method, token, done, 0);
            } else {
                helper.loadUrl("https://x.com/home");
            }
        } catch (Throwable t) {
            done.countDown();
        }
    }

    private static void evaluate(
            WebView view,
            String path,
            String method,
            AtomicReference<String> token,
            CountDownLatch done,
            int attempt
    ) {
        String script = WebCreateTweetScript.SOURCE
                + ";window.__pikoXtid=null;window.__bhtTransactionId("
                + json(path) + "," + json(method)
                + ").then(function(t){window.__pikoXtid=t;}).catch(function(e){window.__pikoXtid='ERR:'+e;});";
        view.evaluateJavascript(script, ignored -> poll(view, path, method, token, done, attempt, 0));
    }

    private static void poll(
            WebView view,
            String path,
            String method,
            AtomicReference<String> token,
            CountDownLatch done,
            int attempt,
            int poll
    ) {
        view.evaluateJavascript("window.__pikoXtid", value -> {
            String decoded = unquote(value);
            if (decoded != null && !decoded.startsWith("ERR:") && decoded.length() > 10) {
                token.set(decoded);
                done.countDown();
                return;
            }
            if (decoded != null && decoded.startsWith("ERR:") && attempt < 8) {
                view.postDelayed(() -> evaluate(view, path, method, token, done, attempt + 1), 1500);
                return;
            }
            if (poll < 20) {
                view.postDelayed(() -> poll(view, path, method, token, done, attempt, poll + 1), 500);
            } else if (attempt < 8) {
                view.postDelayed(() -> evaluate(view, path, method, token, done, attempt + 1), 1500);
            } else {
                done.countDown();
            }
        });
    }

    private static String json(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static String unquote(String value) {
        if (value == null || value.equals("null")) return null;
        if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
            return value.substring(1, value.length() - 1)
                    .replace("\\\"", "\"")
                    .replace("\\\\", "\\");
        }
        return value;
    }
}
