package com.fridgefirst.app.cloud

import com.fridgefirst.app.data.ActivityLog
import com.fridgefirst.app.data.FoodItem
import com.fridgefirst.app.data.Repository
import com.fridgefirst.app.data.ShoppingItem
import org.json.JSONObject

/*
 * Pure sync rules (no Firebase), shared by CloudSync and the unit tests.
 *
 * The app keeps working on its local AppState exactly as before. After every local change we diff the
 * old and new state and write only what changed; snapshots from the cloud replace the lists wholesale.
 * photoPath is this phone's file and never leaves the device; photoRef is the shared Cloud Storage path.
 */

data class Diff<T>(val upserts: List<T>, val deletes: List<T>) {
    val isEmpty: Boolean get() = upserts.isEmpty() && deletes.isEmpty()
}

fun <T> diffBy(old: List<T>, new: List<T>, id: (T) -> String, same: (T, T) -> Boolean = { a, b -> a == b }): Diff<T> {
    val before = old.associateBy(id)
    val after = new.associateBy(id)
    return Diff(
        upserts = new.filter { n -> before[id(n)]?.let { !same(it, n) } ?: true },
        deletes = old.filter { id(it) !in after },
    )
}

/** Local-only fields don't count as a change worth uploading. */
fun sameForCloud(a: FoodItem, b: FoodItem): Boolean = a.copy(photoPath = null) == b.copy(photoPath = null)

fun diffFoods(old: List<FoodItem>, new: List<FoodItem>) = diffBy(old, new, { it.id }, ::sameForCloud)
fun diffShopping(old: List<ShoppingItem>, new: List<ShoppingItem>) = diffBy(old, new, { it.id })
/** Logs are append-only, so only additions and removals matter. */
fun diffLogs(old: List<ActivityLog>, new: List<ActivityLog>) = diffBy(old, new, { it.id }) { _, _ -> true }

/**
 * Cloud foods → what this phone shows. Keeps the local photo file when it is the same picture,
 * otherwise uses an already-downloaded copy ([cachedPhoto]) or leaves it null until the download finishes.
 */
fun mergeRemoteFoods(remote: List<FoodItem>, local: List<FoodItem>, cachedPhoto: (String) -> String?): List<FoodItem> {
    val mine = local.associateBy { it.id }
    return remote.map { r ->
        val l = mine[r.id]
        val path = when {
            r.photoRef == null -> l?.photoPath?.takeIf { l.photoRef == null } // not uploaded yet: keep our own file
            l?.photoRef == r.photoRef && l.photoPath != null -> l.photoPath
            else -> cachedPhoto(r.photoRef)
        }
        r.copy(photoPath = path)
    }.sortedBy { it.addedAt }
}

/** Firestore returns documents in id order; show the shopping list in the order items were added. */
fun orderShopping(remote: List<ShoppingItem>, local: List<ShoppingItem>): List<ShoppingItem> {
    val pos = local.withIndex().associate { (i, s) -> s.id to i }
    return remote.sortedWith(compareBy<ShoppingItem> { it.createdAt }.thenBy { pos[it.id] ?: Int.MAX_VALUE })
}

// ---------- Firestore document <-> model, reusing the backup JSON format so both stay in step

private fun JSONObject.asMap(): Map<String, Any?> = keys().asSequence().associateWith { get(it) }

fun FoodItem.toDoc(): Map<String, Any?> = Repository.foodJson(this).apply { remove("photo") }.asMap()
fun ShoppingItem.toDoc(): Map<String, Any?> = Repository.shopJson(this).asMap()
fun ActivityLog.toDoc(): Map<String, Any?> = Repository.logJson(this).asMap()

fun foodFromDoc(m: Map<String, Any?>): FoodItem? = runCatching { Repository.food(JSONObject(m)) }.getOrNull()
fun shoppingFromDoc(m: Map<String, Any?>): ShoppingItem? = runCatching { Repository.shop(JSONObject(m)) }.getOrNull()
fun logFromDoc(m: Map<String, Any?>): ActivityLog? = runCatching { Repository.log(JSONObject(m)) }.getOrNull()
