/*
 * Copyright (C) 2026 piko <https://github.com/crimera/piko>
 *
 * See the included NOTICE file for GPLv3 §7(b) terms that apply to this code.
 */

package app.morphe.extension.twitter.patches.clientversion;

import java.util.regex.Pattern;

@SuppressWarnings("unused")
public class SpoofClientVersionPatch {
    private static final Pattern USER_AGENT_VERSION = Pattern.compile("^TwitterAndroid/[^ ]+ \\(\\d+-");

    // The patch replaces these values with its options.
    private static String version() {
        return "12.44.0-prod.01";
    }

    private static int versionCode() {
        return 312440001;
    }

    /** Injection point: Replaces the version name and version code in a user agent. */
    public static String userAgent(String userAgent) {
        if (userAgent == null) return null;
        return USER_AGENT_VERSION.matcher(userAgent)
            .replaceFirst("TwitterAndroid/" + version() + " (" + versionCode() + "-");
    }
}
