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

private object OkHttpClientBuildFingerprint : Fingerprint(
    definingClass = "Lokhttp3/OkHttpClient\$Builder;",
    name = "build",
    returnType = "Lokhttp3/OkHttpClient;",
    parameters = listOf(),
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
            // Builder.build() has one local register, which is free at the start of the method.
            OkHttpClientBuildFingerprint.method.addInstructions(
                0,
                """
                new-instance v0, $INTERCEPTOR
                invoke-direct {v0}, $INTERCEPTOR-><init>()V
                invoke-virtual {p0, v0}, Lokhttp3/OkHttpClient${'$'}Builder;->addInterceptor(Lokhttp3/Interceptor;)Lokhttp3/OkHttpClient${'$'}Builder;
                """,
            )
        }
    }
