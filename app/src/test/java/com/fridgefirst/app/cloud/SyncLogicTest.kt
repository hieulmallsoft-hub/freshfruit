package com.fridgefirst.app.cloud

import com.fridgefirst.app.data.ActivityLog
import com.fridgefirst.app.data.Category
import com.fridgefirst.app.data.FoodItem
import com.fridgefirst.app.data.LogType
import com.fridgefirst.app.data.ShoppingItem
import com.fridgefirst.app.data.Storage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SyncLogicTest {
    private val day = LocalDate.of(2026, 12, 8)
    private fun food(id: String, name: String = id, photo: String? = null, ref: String? = null, added: Long = 0) = FoodItem(
        id = id, name = name, category = Category.DAIRY, quantity = 1.0, unit = "pcs",
        purchaseDate = day, expiryDate = day.plusDays(3), storage = Storage.FRIDGE,
        photoPath = photo, photoRef = ref, emoji = "🥛", addedAt = added,
    )

    @Test fun diffFindsAddsChangesAndDeletes() {
        val a = food("a"); val b = food("b"); val c = food("c")
        val d = diffFoods(listOf(a, b), listOf(a, b.copy(quantity = 2.0), c))
        assertEquals(listOf("b", "c"), d.upserts.map { it.id })
        assertTrue(d.deletes.isEmpty())
        assertEquals(listOf("a"), diffFoods(listOf(a, b), listOf(b)).deletes.map { it.id })
    }

    @Test fun localPhotoPathAloneIsNotAChange() {
        val a = food("a", ref = "households/h/photos/x.jpg")
        assertTrue(diffFoods(listOf(a), listOf(a.copy(photoPath = "/data/x.jpg"))).isEmpty)
    }

    @Test fun logsOnlySyncAdditionsAndRemovals() {
        val l = ActivityLog(id = "1", type = LogType.ADDED, itemName = "Milk", emoji = "🥛", detail = "1 L", timestamp = 1)
        assertTrue(diffLogs(listOf(l), listOf(l.copy(detail = "changed"))).isEmpty)
        assertEquals(1, diffLogs(emptyList(), listOf(l)).upserts.size)
    }

    @Test fun mergeKeepsOwnPhotoAndUsesCacheForOthers() {
        val mine = food("a", photo = "/local/a.jpg", ref = "r/a")
        val notUploaded = food("b", photo = "/local/b.jpg")
        val local = listOf(mine, notUploaded)
        val remote = listOf(
            mine.copy(photoPath = null),
            notUploaded.copy(photoPath = null),
            food("c", ref = "r/c", added = 5),
            food("d", ref = "r/d", added = 6),
        )
        val merged = mergeRemoteFoods(remote, local) { ref -> if (ref == "r/c") "/cache/c.jpg" else null }.associateBy { it.id }
        assertEquals("/local/a.jpg", merged["a"]!!.photoPath)
        assertEquals("/local/b.jpg", merged["b"]!!.photoPath)
        assertEquals("/cache/c.jpg", merged["c"]!!.photoPath)
        assertNull(merged["d"]!!.photoPath) // downloads later
    }

    @Test fun photoReplacedOnAnotherPhoneIsNotKept() {
        val local = listOf(food("a", photo = "/local/old.jpg", ref = "r/old"))
        val remote = listOf(food("a", ref = "r/new"))
        assertNull(mergeRemoteFoods(remote, local) { null }.single().photoPath)
    }

    @Test fun shoppingKeepsAddedOrder() {
        val x = ShoppingItem(id = "x", name = "X", category = Category.OTHER, createdAt = 30)
        val y = ShoppingItem(id = "y", name = "Y", category = Category.OTHER, createdAt = 10)
        val z = ShoppingItem(id = "z", name = "Z", category = Category.OTHER, createdAt = 20)
        assertEquals(listOf("y", "z", "x"), orderShopping(listOf(x, y, z), emptyList()).map { it.id })
    }

    @Test fun firestoreDocRoundTripDropsLocalPath() {
        val f = food("a", photo = "/local/a.jpg", ref = "r/a").opened(day)
        val doc = f.toDoc()
        assertTrue("photo" !in doc)
        val back = foodFromDoc(doc)!!
        assertEquals(f.copy(photoPath = null), back)
        val s = ShoppingItem(name = "Eggs", category = Category.EGGS, quantity = 2, createdAt = 42)
        assertEquals(s, shoppingFromDoc(s.toDoc()))
    }
}
