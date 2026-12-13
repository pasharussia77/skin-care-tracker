package com.pasha.skincare

import android.content.Context
import com.pasha.skincare.data.AppDao
import com.pasha.skincare.data.Product

/** A ready-made set of medicines with pictures, added on request. Never makes duplicates. */
object StarterMedicines {
    private data class Item(val name: String, val description: String?, val picture: String)

    private val items = listOf(
        Item("Aquaphor", "Healing Ointment", "aquaphor"),
        Item("Urea Cream", "Ebanel, 40% urea + 2% salicylic acid", "urea"),
        Item("Ammonium Lactate", "Lotion 12%", "ammonium"),
        Item("Desonide", "Cream 0.05%", "desonide"),
        Item("Triamcinolone", "Acetonide Ointment", "triamcinolone"),
        Item("Tacrolimus", "Ointment 0.1%", "tacrolimus"),
        Item("Vinegar + Water", null, "vinegar"),
    )

    val count: Int get() = items.size

    /** What happened: medicines added, and starter pictures swapped for the newer, brighter ones. */
    data class Result(val added: Int, val updated: Int)

    private const val VERSION = "v2"

    /**
     * Adds every starter medicine that is not in the library yet (matched by name), and refreshes the picture of a
     * starter medicine that still has its original starter picture. A picture the person chose is never touched.
     */
    suspend fun addMissing(ctx: Context, dao: AppDao): Result {
        val existing = dao.allProductsOnce().filter { !it.archived }
        var added = 0
        var updated = 0
        for (it in items) {
            val file = "starter_${VERSION}_${it.picture}.jpg"
            val target = Photos.file(ctx, file)
            try {
                if (!target.exists()) ctx.assets.open("starter/${it.picture}.jpg").use { src -> target.outputStream().use { out -> src.copyTo(out) } }
            } catch (_: Exception) { }
            val photo = if (target.exists()) file else null
            val have = existing.firstOrNull { p -> p.name.trim().equals(it.name, ignoreCase = true) }
            if (have == null) {
                dao.insertProduct(Product(name = it.name, description = it.description, photoPath = photo))
                added++
            } else if (photo != null && have.photoPath != photo && have.photoPath?.startsWith("starter_") == true) {
                val old = have.photoPath
                dao.updateProduct(have.copy(photoPath = photo))
                if (old != null) Photos.delete(ctx, old)
                updated++
            }
        }
        return Result(added, updated)
    }
}
