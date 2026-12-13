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

    /** Adds every starter medicine that is not already in the library (matched by name). Returns how many were added. */
    suspend fun addMissing(ctx: Context, dao: AppDao): Int {
        val have = dao.allProductsOnce().filter { !it.archived }.map { it.name.trim().lowercase() }.toSet()
        var added = 0
        for (it in items) {
            if (it.name.lowercase() in have) continue
            val file = "starter_${it.picture}.jpg"
            val target = Photos.file(ctx, file)
            try {
                if (!target.exists()) ctx.assets.open("starter/${it.picture}.jpg").use { src -> target.outputStream().use { out -> src.copyTo(out) } }
            } catch (_: Exception) { }
            dao.insertProduct(Product(name = it.name, description = it.description, photoPath = if (target.exists()) file else null))
            added++
        }
        return added
    }
}
