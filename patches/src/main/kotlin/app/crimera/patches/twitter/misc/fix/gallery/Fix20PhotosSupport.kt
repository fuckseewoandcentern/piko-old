/*
 * Copyright (C) 2026 piko <https://github.com/crimera/piko>
 *
 * See the included NOTICE file for GPLv3 §7(b) terms that apply to this code.
 */

package app.crimera.patches.twitter.misc.fix.gallery

import app.crimera.patches.twitter.misc.settings.checkCompatibilityPatch
import app.crimera.patches.twitter.utils.Constants.COMPATIBILITY_X
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val GALLERY_PACKAGE = "Lcom/twitter/app/gallery/"
private const val SPARSE_ARRAY = "Landroid/util/SparseArray;"
private const val DISPOSABLE = "Lio/reactivex/disposables/b;"
private const val IMAGE_VIEW = "Lcom/twitter/media/ui/fresco/FrescoMediaImageView;"

@Suppress("unused")
val fix20PhotosSupportPatch = patch(
    name = "Fix 20 photos support",
    description = "Fix the issue where photos turn black in gallery for posts containing more than 4 images. " +
            "This patch does not increase the limit for posting.",
) {
    compatibleWith(COMPATIBILITY_X)
    category("Old patches")
    dependsOn(checkCompatibilityPatch)
    execute {
        var adapterType: String? = null
        var sparseField: String? = null
        var recycleMethod: com.android.tools.smali.dexlib2.iface.Method? = null

        classDefForEach { classDef ->
            if (!classDef.type.startsWith(GALLERY_PACKAGE)) return@classDefForEach
            val method = classDef.methods.firstOrNull { it.name == "onViewRecycled" } ?: return@classDefForEach
            val field = classDef.fields.firstOrNull { it.type == SPARSE_ARRAY } ?: return@classDefForEach
            if (adapterType != null) throw PatchException("Multiple gallery adapters found")
            adapterType = classDef.type
            sparseField = field.name
            recycleMethod = method
        }

        val adapter = adapterType ?: throw PatchException("Gallery adapter not found")
        val sparse = sparseField ?: throw PatchException("Gallery photo mapping not found")
        val onViewRecycled = recycleMethod ?: throw PatchException("Gallery recycle method not found")

        var photoType: String? = null
        var imageField: String? = null
        var disposableField: String? = null
        classDefForEach { classDef ->
            if (!classDef.type.startsWith(GALLERY_PACKAGE)) return@classDefForEach
            val image = classDef.fields.firstOrNull { it.type == IMAGE_VIEW } ?: return@classDefForEach
            val disposable = classDef.fields.firstOrNull { it.type == DISPOSABLE } ?: return@classDefForEach
            if (photoType != null) throw PatchException("Multiple gallery photo holders found")
            photoType = classDef.type
            imageField = image.name
            disposableField = disposable.name
        }

        val photo = photoType ?: throw PatchException("Gallery photo holder not found")
        val image = imageField ?: throw PatchException("Gallery photo image field not found")
        val disposable = disposableField ?: throw PatchException("Gallery photo disposable not found")

        var cleanupMethod: String? = null
        classDefForEach { classDef ->
            if (classDef.type != photo) return@classDefForEach
            classDef.methods.forEach { method ->
                if (method.returnType != "V" || method.parameterTypes.isNotEmpty()) return@forEach
                val instructions = method.implementation?.instructions?.toList() ?: return@forEach
                val readsImage = instructions.any {
                    val field = (it as? ReferenceInstruction)?.reference as? FieldReference
                    field?.definingClass == photo && field.name == image
                }
                val disposes = instructions.any {
                    val called = (it as? ReferenceInstruction)?.reference as? MethodReference
                    called?.definingClass == DISPOSABLE && called.name == "dispose"
                }
                val removesViews = instructions.any {
                    val called = (it as? ReferenceInstruction)?.reference as? MethodReference
                    called?.name == "removeAllViews"
                }
                if (readsImage && !disposes && !removesViews) {
                    if (cleanupMethod != null) throw PatchException("Multiple gallery photo cleanup methods found")
                    cleanupMethod = method.name
                }
            }
        }

        val cleanup = cleanupMethod ?: throw PatchException("Gallery photo cleanup method not found")
        val recycle = onViewRecycled
        val mutableRecycle = mutableClassDefBy(adapter).methods.first {
            it.name == recycle.name && it.parameterTypes == recycle.parameterTypes
        }

        mutableRecycle.addInstructions(
            0,
            """
            instance-of v0, p1, $photo
            if-eqz v0, :original_non_photo
            move-object v0, p1
            check-cast v0, $photo
            invoke-virtual {v0}, $photo->$cleanup()V
            iget-object v0, v0, $photo->$disposable:$DISPOSABLE
            invoke-virtual {v0}, $DISPOSABLE->e()V
            iget-object v0, p0, $adapter->$sparse:$SPARSE_ARRAY
            :remove_photo_mapping
            invoke-virtual {v0, p1}, $SPARSE_ARRAY->indexOfValue(Ljava/lang/Object;)I
            move-result p0
            if-ltz p0, :photo_done
            invoke-virtual {v0, p0}, $SPARSE_ARRAY->removeAt(I)V
            goto :remove_photo_mapping
            :photo_done
            return-void
            :original_non_photo
            nop
            """
        )
    }
}
