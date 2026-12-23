/*
 * Copyright (C) 2026 piko <https://github.com/crimera/piko>
 *
 * See the included NOTICE file for GPLv3 §7(b) terms that apply to this code.
 */

package app.morphe.extension.twitter.patches.webcreatetweet;

import java.io.IOException;
import java.util.List;

import okhttp3.Interceptor;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/** Installed on every OkHttp client. Only CreateTweet and CreateNoteTweet are rewritten. */
public final class WebCreateTweetInterceptor implements Interceptor {
    /**
     * Called at the start of OkHttpClient(Builder), before the client copies the interceptor list.
     * Failures stay inside this method so client construction cannot take the app down.
     */
    public static void install(OkHttpClient.Builder builder) {
        try {
            if (builder == null) return;
            List<Interceptor> interceptors = builder.interceptors();
            for (Interceptor interceptor : interceptors) {
                if (interceptor instanceof WebCreateTweetInterceptor) return;
            }
            interceptors.add(new WebCreateTweetInterceptor());
        } catch (Throwable ignored) {
            // A client that cannot take the interceptor still has to be created.
        }
    }

    @Override
    public Response intercept(Chain chain) throws IOException {
        Request request = chain.request();
        Request rewritten = null;
        try {
            rewritten = WebCreateTweetPatch.rewrite(request);
        } catch (Throwable ignored) {
            rewritten = null;
        }
        return chain.proceed(rewritten != null ? rewritten : request);
    }
}
