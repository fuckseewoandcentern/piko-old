/*
 * Copyright (C) 2026 piko <https://github.com/crimera/piko>
 *
 * See the included NOTICE file for GPLv3 §7(b) terms that apply to this code.
 */

package app.crimera.patches.twitter.misc.webreply

import app.crimera.patches.twitter.misc.settings.settingsPatch
import app.crimera.patches.twitter.utils.Constants.COMPATIBILITY_X
import app.crimera.patches.twitter.utils.Constants.PATCHES_DESCRIPTOR
import app.crimera.patches.twitter.utils.enableSettings
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import com.android.tools.smali.dexlib2.Opcode
import org.w3c.dom.Element

private const val COMPOSER_ACTIVITY = "Lcom/twitter/composer/ComposerActivity;"
private const val WEB_REPLY = "$PATCHES_DESCRIPTOR/webreply/WebReply;"
private const val WEB_REPLY_ACTIVITY = "app.morphe.extension.twitter.patches.webreply.WebReplyActivity"

@Suppress("unused")
val webReplyPatch =
    patch(
        name = "Reply in web view",
        description = "Opens replies in the x.com web composer. Turn it on in Misc settings.",
    ) {
        compatibleWith(COMPATIBILITY_X)
        category("Old patches")
        dependsOn(settingsPatch)

        execute {
            val composer = mutableClassDefBy(COMPOSER_ACTIVITY)
            val host =
                mutableClassDefBy(composer.superclass ?: throw PatchException("Composer activity has no superclass"))
            val onCreate =
                host.methods.firstOrNull { method ->
                    method.name == "onCreate" &&
                        method.parameterTypes == listOf("Landroid/os/Bundle;")
                } ?: throw PatchException("Composer host onCreate not found")

            val returnIndex = onCreate.instructions.indexOfLast { it.opcode == Opcode.RETURN_VOID }
            if (returnIndex < 0) throw PatchException("Composer host onCreate has no return")

            // v0 is the host method's only local register, and it is free at the return.
            onCreate.addInstructions(
                returnIndex,
                """
                invoke-static { p0 }, $WEB_REPLY->intercept(Landroid/app/Activity;)Z
                move-result v0
                if-eqz v0, :piko_reply_continue
                invoke-virtual { p0 }, Landroid/app/Activity;->finish()V
                return-void
                :piko_reply_continue
                nop
                """.trimIndent(),
            )

            document("AndroidManifest.xml").use { document ->
                val application = document.getElementsByTagName("application").item(0) as Element
                val activity = document.createElement("activity")
                activity.setAttribute("android:name", WEB_REPLY_ACTIVITY)
                activity.setAttribute("android:exported", "false")
                activity.setAttribute("android:theme", "@android:style/Theme.DeviceDefault.NoActionBar")
                activity.setAttribute("android:configChanges", "keyboardHidden|orientation|screenSize")
                activity.setAttribute("android:windowSoftInputMode", "adjustResize")
                application.appendChild(activity)
            }

            enableSettings("replyInWebView")
        }
    }
