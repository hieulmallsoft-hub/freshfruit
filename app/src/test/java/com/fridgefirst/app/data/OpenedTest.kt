package com.fridgefirst.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import java.time.LocalDate

class OpenedTest {
    private val today = LocalDate.of(2026, 12, 8)

    private fun item(name: String, category: Category, expiresIn: Long) = FoodItem(
        name = name, category = category, quantity = 1.0, unit = "pcs",
        purchaseDate = today, expiryDate = today.plusDays(expiresIn), storage = Storage.FRIDGE,
    )

    @Test fun shelfLifeByName() {
        assertEquals(5, afterOpeningDays("Fresh Milk", Category.DAIRY))
        assertEquals(7, afterOpeningDays("Sữa chua Vinamilk", Category.DAIRY))   // longest keyword beats "sữa"
        assertEquals(5, afterOpeningDays("Bánh mì sandwich", Category.BAKERY))   // "bánh mì" beats "mì"
        assertEquals(180, afterOpeningDays("Tomato ketchup", Category.CONDIMENTS))
        assertEquals(60, afterOpeningDays("Mayonnaise", Category.CONDIMENTS))
        assertEquals(30, afterOpeningDays("Strawberry jam", Category.CONDIMENTS))
    }

    @Test fun notApplicable() {
        assertNull(afterOpeningDays("Eggs", Category.EGGS))
        assertNull(afterOpeningDays("Ice Cream", Category.FROZEN))
        assertNull(afterOpeningDays("Lettuce", Category.VEGETABLES))
        assertNull(afterOpeningDays("Táo", Category.FRUITS))
    }

    @Test fun categoryFallback() {
        assertEquals(2, afterOpeningDays("Cá hồi", Category.SEAFOOD))
        assertEquals(90, afterOpeningDays("Some sauce brand", Category.CONDIMENTS))
    }

    @Test fun openingShortensExpiry() {
        val milk = item("Milk", Category.DAIRY, expiresIn = 20).opened(today)
        assertEquals(today, milk.openedDate)
        assertEquals(today.plusDays(5), milk.expiryDate)
        assertEquals(today.plusDays(20), milk.sealedExpiry)
    }

    @Test fun openingNeverExtendsExpiry() {
        val milk = item("Milk", Category.DAIRY, expiresIn = 2).opened(today)
        assertEquals(today.plusDays(2), milk.expiryDate)
    }

    @Test fun undoRestoresPackageDate() {
        val original = item("Milk", Category.DAIRY, expiresIn = 20)
        val back = original.opened(today).unopened()
        assertNull(back.openedDate)
        assertNull(back.sealedExpiry)
        assertEquals(original.expiryDate, back.expiryDate)
    }

    @Test fun openingTwiceKeepsFirstDate() {
        val once = item("Milk", Category.DAIRY, expiresIn = 20).opened(today)
        assertSame(once, once.opened(today.plusDays(3)))
    }

    @Test fun eggsCannotBeOpened() {
        val eggs = item("Eggs", Category.EGGS, expiresIn = 20)
        assertSame(eggs, eggs.opened(today))
    }

    @Test fun freezerItemsAreNotTimed() {
        val chicken = item("Chicken breast", Category.MEAT, expiresIn = 60).copy(storage = Storage.FREEZER)
        assertNull(chicken.afterOpeningDays)
        assertSame(chicken, chicken.opened(today))
    }

    @Test fun backupRoundTrip() {
        val milk = item("Milk", Category.DAIRY, expiresIn = 20).opened(today)
        val restored = Repository.fromJson(Repository.toJson(AppState(foods = listOf(milk)))).foods.single()
        assertEquals(milk.openedDate, restored.openedDate)
        assertEquals(milk.sealedExpiry, restored.sealedExpiry)
        assertEquals(milk.expiryDate, restored.expiryDate)
    }
}
