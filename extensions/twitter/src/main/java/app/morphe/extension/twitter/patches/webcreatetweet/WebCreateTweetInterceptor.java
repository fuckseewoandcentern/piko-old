/*
 * Copyright (C) 2026 piko <https://github.com/crimera/piko>
 *
 * See the included NOTICE file for GPLv3 §7(b) terms that apply to this code.
 */

package app.morphe.extension.twitter.patches.webcreatetweet;

import java.io.IOException;

import okhttp3.Interceptor;
import okhttp3.Request;
import okhttp3.Response;

/** Installed on every OkHttp client. Only CreateTweet and CreateNoteTweet are rewritten. */
public final class WebCreateTweetInterceptor implements Interceptor {
    @Override
    public Response intercept(Chain chain) throws IOException {
        Request request = chain.request();
        Request rewritten = WebCreateTweetPatch.rewrite(request);
        return chain.proceed(rewritten != null ? rewritten : request);
    }
}
