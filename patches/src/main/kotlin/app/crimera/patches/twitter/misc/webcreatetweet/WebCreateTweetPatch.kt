/*
 * Copyright (C) 2026 piko <https://github.com/crimera/piko>
 *
 * See the included NOTICE file for GPLv3 §7(b) terms that apply to this code.
 */

package app.crimera.patches.twitter.misc.webcreatetweet

import app.crimera.patches.twitter.misc.extension.sharedExtensionPatch
import app.crimera.patches.twitter.misc.settings.checkCompatibilityPatch
import app.crimera.patches.twitter.utils.Constants.COMPATIBILITY_X
import app.crimera.patches.twitter.utils.Constants.PATCHES_DESCRIPTOR
import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch

private const val INTERCEPTOR = "$PATCHES_DESCRIPTOR/webcreatetweet/WebCreateTweetInterceptor;"

// Every client, including Builder.build() and the no-arg constructor, goes through this constructor.
// The builder is p1, so the hook does not need a free local register.
private object OkHttpClientConstructorFingerprint : Fingerprint(
    definingClass = "Lokhttp3/OkHttpClient;",
    name = "<init>",
    parameters = listOf("Lokhttp3/OkHttpClient\$Builder;"),
)

@Suppress("unused")
val webCreateTweetPatch =
    patch(
        name = "Post with web endpoints",
        description = "Sends posts, quotes, and replies through the x.com web CreateTweet endpoint.",
    ) {
        compatibleWith(COMPATIBILITY_X)
        category("Old patches")
        dependsOn(sharedExtensionPatch, checkCompatibilityPatch)

        execute {
            OkHttpClientConstructorFingerprint.method.addInstructions(
                0,
                "invoke-static { p1 }, $INTERCEPTOR->install(Lokhttp3/OkHttpClient\$Builder;)V",
            )
        }
    }
