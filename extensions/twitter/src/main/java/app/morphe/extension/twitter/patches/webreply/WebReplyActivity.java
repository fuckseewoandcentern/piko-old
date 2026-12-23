/*
 * Copyright (C) 2026 piko <https://github.com/crimera/piko>
 *
 * See the included NOTICE file for GPLv3 §7(b) terms that apply to this code.
 */

package app.morphe.extension.twitter.patches.webreply;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import app.morphe.extension.shared.ResourceUtils;

/**
 * Reply composer hosted on x.com, matching NeoFreeBird's reply-in-web-view flow.
 * The app's CookieManager already holds the logged-in web session.
 */
public final class WebReplyActivity extends Activity {
    public static final String EXTRA_STATUS_ID = "status_id";

    private static final String CAPTURE_SCRIPT =
            "(function(){"
                    + "if(window.__pikoReplyHook)return;window.__pikoReplyHook=true;"
                    + "var save=function(j){try{if(j&&j.data){"
                    + "var r=(j.data.create_tweet&&j.data.create_tweet.tweet_results&&j.data.create_tweet.tweet_results.result)||"
                    + "(j.data.notetweet_create&&j.data.notetweet_create.tweet_results&&j.data.notetweet_create.tweet_results.result);"
                    + "if(r&&r.rest_id)sessionStorage.setItem('__pikoNewReply',String(r.rest_id));}}catch(e){}};"
                    + "var isCreate=function(u){return typeof u==='string'&&u.indexOf('CreateTweet')!==-1;};"
                    + "var of=window.fetch;"
                    + "if(of){window.fetch=function(){var a=arguments;var u=(a[0]&&a[0].url)||a[0];"
                    + "return of.apply(this,a).then(function(res){try{if(isCreate(u))res.clone().json().then(save).catch(function(){});}catch(e){}return res;});};}"
                    + "var oo=XMLHttpRequest.prototype.open;var os=XMLHttpRequest.prototype.send;"
                    + "XMLHttpRequest.prototype.open=function(m,u){this.__pikoURL=u;return oo.apply(this,arguments);};"
                    + "XMLHttpRequest.prototype.send=function(){var x=this;try{if(isCreate(x.__pikoURL)){"
                    + "x.addEventListener('load',function(){try{save(JSON.parse(x.responseText));}catch(e){}});}}"
                    + "catch(e){}return os.apply(this,arguments);};"
                    + "})();";

    private static final String READ_SCRIPT =
            "(function(){var v=sessionStorage.getItem('__pikoNewReply')||'';"
                    + "sessionStorage.removeItem('__pikoNewReply');return v;})();";

    private WebView webView;
    private boolean dismissing;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            String statusId = getIntent() != null ? getIntent().getStringExtra(EXTRA_STATUS_ID) : null;
            if (statusId == null || statusId.isEmpty()) {
                finish();
                return;
            }

            CookieManager cookies = CookieManager.getInstance();
            cookies.setAcceptCookie(true);

            webView = new WebView(this);
            cookies.setAcceptThirdPartyCookies(webView, true);
            WebSettings settings = webView.getSettings();
            settings.setJavaScriptEnabled(true);
            settings.setDomStorageEnabled(true);
            settings.setDatabaseEnabled(true);
            webView.setBackgroundColor(Color.WHITE);
            webView.setWebViewClient(new ReplyClient());

            FrameLayout root = new FrameLayout(this);
            root.addView(
                    webView,
                    new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            setContentView(root);

            webView.loadUrl("https://x.com/intent/tweet?in_reply_to=" + Uri.encode(statusId));
        } catch (Throwable ignored) {
            // A WebView failure must close this screen instead of taking down the client.
            finish();
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }

    private void finishReply(String replyId) {
        if (dismissing) return;
        dismissing = true;
        if (replyId == null || replyId.isEmpty()) {
            finish();
            return;
        }
        new AlertDialog.Builder(this)
                .setMessage(ResourceUtils.getString("piko_reply_sent"))
                .setPositiveButton(
                        ResourceUtils.getString("piko_reply_open"),
                        (dialog, which) -> {
                            openReply(replyId);
                            finish();
                        })
                .setNegativeButton(ResourceUtils.getString("piko_reply_dismiss"), (dialog, which) -> finish())
                .setOnCancelListener(dialog -> finish())
                .show();
    }

    private void openReply(String replyId) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse("twitter://status?id=" + replyId));
            intent.setPackage(getPackageName());
            startActivity(intent);
        } catch (Throwable ignored) {
            // The reply is already posted; failing to open it is not fatal.
        }
    }

    private final class ReplyClient extends WebViewClient {
        @Override
        public void onPageFinished(WebView view, String url) {
            view.evaluateJavascript(CAPTURE_SCRIPT, null);
            maybeFinish(url);
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, String url) {
            maybeFinish(url);
            return false;
        }

        private void maybeFinish(String url) {
            if (dismissing || url == null) return;
            Uri uri = Uri.parse(url);
            String path = uri.getPath();
            if (path == null || !path.equals("/home")) return;
            dismissing = true;
            webView.evaluateJavascript(
                    READ_SCRIPT,
                    value -> {
                        dismissing = false;
                        finishReply(unquote(value));
                    });
        }
    }

    private static String unquote(String value) {
        if (value == null || value.equals("null")) return "";
        if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
            return value.substring(1, value.length() - 1).replace("\\\"", "\"").replace("\\\\", "\\");
        }
        return value;
    }
}
