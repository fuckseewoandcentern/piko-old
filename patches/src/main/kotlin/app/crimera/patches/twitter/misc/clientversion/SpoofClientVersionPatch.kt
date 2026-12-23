/*
 * Copyright (C) 2026 piko <https://github.com/crimera/piko>
 *
 * See the included NOTICE file for GPLv3 §7(b) terms that apply to this code.
 */

package app.crimera.patches.twitter.misc.clientversion

import app.crimera.patches.twitter.misc.extension.sharedExtensionPatch
import app.crimera.patches.twitter.misc.settings.checkCompatibilityPatch
import app.crimera.patches.twitter.utils.Constants.COMPATIBILITY_X
import app.crimera.patches.twitter.utils.Constants.PATCHES_DESCRIPTOR
import app.morphe.patcher.Fingerprint
import app.morphe.patcher.InstructionLocation
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.methodCall
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.intOption
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.packageMetadata
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.stringOption
import app.morphe.patcher.string
import app.morphe.patcher.util.returnEarly
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.StringReference

private const val EXTENSION_CLASS_DESCRIPTOR = "$PATCHES_DESCRIPTOR/clientversion/SpoofClientVersionPatch;"

// Client headers are built by the legacy header builder (com.twitter.network on 11.69.0 and 12.19.1).
private object LegacyClientHeaderBuilderFingerprint : Fingerprint(
    definingClass = "Lcom/twitter/network/",
    returnType = "V",
    parameters = listOf("Ljava/net/URI;", "Lcom/twitter/util/user/UserIdentifier;", "Lcom/twitter/network/"),
    filters = listOf(
        string("User-Agent"),
        methodCall(name = "toString", location = InstructionLocation.MatchAfterWithin(2)),
        string("X-Twitter-Client-Version"),
        string(packageMetadata.versionName, location = InstructionLocation.MatchAfterWithin(4)),
    ),
)

@Suppress("unused")
val spoofClientVersionPatch =
    patch(
        name = "Spoof client version",
        description = "Reports a newer app version for the whole client, so servers that refuse old versions " +
            "see the reported version on every request.",
    ) {
        compatibleWith(COMPATIBILITY_X)
        category("Old patches")
        dependsOn(sharedExtensionPatch, checkCompatibilityPatch)

        val spoofedVersion by stringOption(
            key = "spoofedVersion",
            default = "12.44.0-prod.01",
            title = "Reported version name",
            description = "Version name the client reports instead of the app's own.",
            required = true,
        )

        val spoofedVersionCode by intOption(
            key = "spoofedVersionCode",
            default = 312440001,
            title = "Reported version code",
            description = "Version code the client reports. It must belong to the reported version name.",
            required = true,
        )

        execute {
            val version = spoofedVersion!!
            val versionCode = spoofedVersionCode!!
            val realVersion = packageMetadata.versionName

            // 1. Extension values come from the patch options.
            Fingerprint(definingClass = EXTENSION_CLASS_DESCRIPTOR, name = "version").method
                .returnEarly(version)
            Fingerprint(definingClass = EXTENSION_CLASS_DESCRIPTOR, name = "versionCode").method
                .returnEarly(versionCode)

            // 2. Every request that goes through the legacy header builder reports the spoofed version.
            LegacyClientHeaderBuilderFingerprint.let {
                it.method.apply {
                    // Insert from the bottom up so earlier indices stay valid.

                    // "X-Twitter-Client-Version" header
                    val versionIndex = it.instructionMatches.last().index
                    val versionRegister = it.instructionMatches.last().getInstruction<OneRegisterInstruction>().registerA
                    addInstructions(
                        versionIndex + 1,
                        """
                        const-string v$versionRegister, "$version"
                        """
                    )

                    // "User-Agent" header
                    val userAgentMoveResultIndex = it.instructionMatches[1].index + 1
                    val userAgentRegister = getInstruction<OneRegisterInstruction>(userAgentMoveResultIndex).registerA
                    addInstructions(
                        userAgentMoveResultIndex + 1,
                        """
                        invoke-static {v$userAgentRegister}, $EXTENSION_CLASS_DESCRIPTOR->userAgent(Ljava/lang/String;)Ljava/lang/String;
                        move-result-object v$userAgentRegister
                        """
                    )
                }
            }

            // 3. The user agent builder and the other client-info getters report the same version.
            var replacedVersionStrings = 0
            var hookedUserAgents = 0
            classDefForEach { classDef ->
                if (classDef.type == "Lcom/twitter/app/settings/AboutActivity;") return@classDefForEach

                val buildsUserAgent = classDef.methods.any { method ->
                    method.implementation?.instructions?.any { instruction ->
                        val string = ((instruction as? ReferenceInstruction)?.reference as? StringReference)?.string
                        string == "TwitterAndroid" || string?.startsWith("/$realVersion (") == true
                    } == true
                }

                classDef.methods.forEach methodLoop@{ method ->
                    val implementation = method.implementation ?: return@methodLoop
                    val mutableMethod by lazy {
                        mutableClassDefBy(classDef.type).methods.first {
                            it.name == method.name &&
                                it.returnType == method.returnType &&
                                it.parameterTypes == method.parameterTypes
                        }
                    }

                    implementation.instructions.forEachIndexed { index, instruction ->
                        if (instruction.opcode != Opcode.CONST_STRING && instruction.opcode != Opcode.CONST_STRING_JUMBO) {
                            return@forEachIndexed
                        }
                        val current = ((instruction as ReferenceInstruction).reference as StringReference).string
                        val replacement = when (current) {
                            realVersion -> version
                            "/$realVersion (" -> "/$version ("
                            else -> null
                        } ?: return@forEachIndexed
                        val register = (instruction as OneRegisterInstruction).registerA
                        mutableMethod.replaceInstruction(index, "const-string v$register, \"$replacement\"")
                        replacedVersionStrings++
                    }

                    if (buildsUserAgent && method.name == "toString" && method.returnType == "Ljava/lang/String;" && method.parameterTypes.isEmpty()) {
                        mutableMethod.instructions.withIndex()
                            .filter { it.value.opcode == Opcode.RETURN_OBJECT }
                            .reversed()
                            .forEach { (index, instruction) ->
                                val register = (instruction as OneRegisterInstruction).registerA
                                mutableMethod.addInstructions(
                                    index,
                                    """
                                    invoke-static {v$register}, $EXTENSION_CLASS_DESCRIPTOR->userAgent(Ljava/lang/String;)Ljava/lang/String;
                                    move-result-object v$register
                                    """,
                                )
                            }
                        hookedUserAgents++
                    }
                }
            }

            if (replacedVersionStrings == 0) throw PatchException("Client version strings not found")
            if (hookedUserAgents == 0) throw PatchException("Legacy user agent builder not found")
        }
    }
