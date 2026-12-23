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
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.smali.toInstruction
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.MethodImplementationBuilder
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import org.w3c.dom.Element

private const val COMPOSER_ACTIVITY = "Lcom/twitter/composer/ComposerActivity;"
private const val WEB_REPLY = "$PATCHES_DESCRIPTOR/webreply/WebReply;"
private const val WEB_REPLY_ACTIVITY = "app.morphe.extension.twitter.patches.webreply.WebReplyActivity"
private const val BUNDLE = "Landroid/os/Bundle;"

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
            val superclass = composer.superclass ?: throw PatchException("Composer activity has no superclass")
            val existing =
                composer.methods.firstOrNull { method ->
                    method.name == "onCreate" &&
                        method.parameterTypes == listOf(BUNDLE)
                }

            // ComposerActivity inherits onCreate from the shared injected-activity base.
            // Hook only ComposerActivity so MainActivity and every other screen stay untouched.
            if (existing != null) {
                val returnIndex = existing.instructions.indexOfLast { it.opcode == Opcode.RETURN_VOID }
                if (returnIndex < 0) throw PatchException("Composer onCreate has no return")
                existing.addInstructions(returnIndex, interceptInstructions("p0"))
            } else {
                // Registers: v0 result, v1 this, v2 saved state.
                val implementation =
                    MethodImplementationBuilder(3).apply {
                        addInstruction("invoke-super {v1, v2}, $superclass->onCreate($BUNDLE)V".toInstruction())
                        addInstruction("return-void".toInstruction())
                    }.methodImplementation
                val added =
                    MutableMethod(
                        ImmutableMethod(
                            composer.type,
                            "onCreate",
                            listOf(ImmutableMethodParameter(BUNDLE, null, null)),
                            "V",
                            AccessFlags.PUBLIC.value,
                            emptySet(),
                            emptySet(),
                            implementation,
                        ),
                    )
                added.addInstructions(1, interceptInstructions("v1"))
                composer.methods.add(added)
            }

            document("AndroidManifest.xml").use { document ->
                val application = document.getElementsByTagName("application").item(0) as Element
                val activity = document.createElement("activity")
                activity.setAttribute("android:name", WEB_REPLY_ACTIVITY)
                activity.setAttribute("android:exported", "false")
                activity.setAttribute("android:excludeFromRecents", "true")
                activity.setAttribute("android:noHistory", "true")
                activity.setAttribute("android:finishOnTaskLaunch", "true")
                activity.setAttribute("android:theme", "@android:style/Theme.DeviceDefault.NoActionBar")
                activity.setAttribute("android:configChanges", "keyboardHidden|orientation|screenSize")
                activity.setAttribute("android:windowSoftInputMode", "adjustResize")
                application.appendChild(activity)
            }

            enableSettings("replyInWebView")
        }
    }

private fun interceptInstructions(activityRegister: String) =
    """
    invoke-static { $activityRegister }, $WEB_REPLY->intercept(Landroid/app/Activity;)Z
    move-result v0
    if-eqz v0, :piko_reply_continue
    invoke-virtual { $activityRegister }, Landroid/app/Activity;->finish()V
    :piko_reply_continue
    nop
    """.trimIndent()
