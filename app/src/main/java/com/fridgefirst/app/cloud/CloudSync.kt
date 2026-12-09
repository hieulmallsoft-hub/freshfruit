package com.fridgefirst.app.cloud

import android.app.Activity
import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.fridgefirst.app.data.AppState
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.io.File
import java.security.MessageDigest
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.TimeUnit

data class CloudUser(val uid: String, val name: String, val email: String?)
data class Member(val uid: String, val name: String)

data class CloudState(
    /** False when the app was built without google-services.json: every cloud UI is hidden. */
    val available: Boolean = false,
    val user: CloudUser? = null,
    val householdId: String? = null,
    val members: List<Member> = emptyList(),
    val busy: Boolean = false,
    val error: String? = null,
)

/**
 * Account, cloud sync and family sharing on Firebase.
 *
 * Signed out (or no Firebase config) the app is exactly the offline app it was. Signed in, the household's
 * foods, shopping list and history live in Firestore (offline cache on), every phone in the household listens
 * to them, and local edits are written as per-item diffs. Photos go to Cloud Storage.
 */
class CloudSync(
    private val app: Application,
    private val scope: CoroutineScope,
    private val current: () -> AppState,
    /** Replaces state from the cloud. Must NOT write back to the cloud. */
    private val applyRemote: ((AppState) -> AppState) -> Unit,
    /** A normal local edit (it will be diffed and uploaded). */
    private val mutate: ((AppState) -> AppState) -> Unit,
) {
    val available: Boolean = FirebaseApp.getApps(app).isNotEmpty().also { if (it) useEmulatorsIfConfigured() }
    private val _state = MutableStateFlow(CloudState(available = available))
    val state: StateFlow<CloudState> = _state.asStateFlow()

    private val prefs = app.getSharedPreferences("cloud", 0)
    private val auth get() = FirebaseAuth.getInstance()
    private val db get() = FirebaseFirestore.getInstance()
    private val storage get() = FirebaseStorage.getInstance()
    private val functions get() = FirebaseFunctions.getInstance()

    /** Synchronous: Firebase restores the signed-in user from disk before the auth listener fires. */
    val signedIn: Boolean get() = available && auth.currentUser != null

    private var hid: String? = null
    private val listeners = mutableListOf<ListenerRegistration>()
    private val uploading = mutableSetOf<String>()
    private val downloading = mutableSetOf<String>()

    /** Call once the local state has been loaded, so cloud data is never overwritten by the older local file. */
    fun start() {
        if (available) {
            auth.addAuthStateListener { a ->
                val u = a.currentUser
                if (u == null) {
                    if (_state.value.user != null) disconnect(clearLocal = true)
                } else if (_state.value.user?.uid != u.uid) {
                    _state.update { it.copy(user = CloudUser(u.uid, u.displayName ?: u.email ?: "Me", u.email)) }
                    scope.launch { connect() }
                }
            }
        }
    }

    // ------------------------------------------------------------------ account

    /** Google sign-in through Credential Manager. Returns an error message, or null on success/cancel. */
    suspend fun signIn(activity: Activity): String? {
        if (!available) return "Cloud is not set up"
        val clientIdRes = app.resources.getIdentifier("default_web_client_id", "string", app.packageName)
        if (clientIdRes == 0) return "Google sign-in is not configured"
        return try {
            _state.update { it.copy(busy = true, error = null) }
            val option = GetSignInWithGoogleOption.Builder(app.getString(clientIdRes)).build()
            val result = CredentialManager.create(activity)
                .getCredential(activity, GetCredentialRequest.Builder().addCredentialOption(option).build())
            val cred = result.credential
            if (cred !is CustomCredential || cred.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                return "Unsupported sign-in"
            }
            val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
            auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
            null
        } catch (_: GetCredentialCancellationException) {
            null
        } catch (_: NoCredentialException) {
            "No Google account on this phone. Add one in Settings, or use email."
        } catch (e: Exception) {
            Log.w(TAG, "sign-in", e); authError(e)
        } finally {
            _state.update { it.copy(busy = false) }
        }
    }

    /** Email + password. Each returns an error message, or null on success. */
    suspend fun signInEmail(email: String, password: String): String? = emailAuth {
        auth.signInWithEmailAndPassword(email.trim(), password).await()
    }

    suspend fun signUpEmail(name: String, email: String, password: String): String? = emailAuth {
        val u = auth.createUserWithEmailAndPassword(email.trim(), password).await().user ?: return@emailAuth
        val n = name.trim()
        if (n.isNotEmpty()) {
            u.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(n).build()).await()
            u.getIdToken(true).await() // the server reads the name from the token
            _state.update { it.copy(user = CloudUser(u.uid, n, u.email)) }
            connect() // refreshes this member's name in the household
        }
    }

    suspend fun resetPassword(email: String): String? = emailAuth {
        auth.sendPasswordResetEmail(email.trim()).await()
    }

    private suspend fun emailAuth(block: suspend () -> Unit): String? {
        if (!available) return "Cloud is not set up"
        return try {
            _state.update { it.copy(busy = true, error = null) }
            block(); null
        } catch (e: Exception) {
            Log.w(TAG, "email auth", e); authError(e)
        } finally {
            _state.update { it.copy(busy = false) }
        }
    }

    private fun authError(e: Exception): String = when {
        e is FirebaseNetworkException -> "No internet connection"
        e is FirebaseTooManyRequestsException -> "Too many attempts. Try again in a few minutes."
        e is FirebaseAuthUserCollisionException -> "An account with this email already exists. Sign in instead."
        e is FirebaseAuthWeakPasswordException -> "Password needs at least 6 characters"
        e is FirebaseAuthInvalidCredentialsException && e.errorCode == "ERROR_INVALID_EMAIL" -> "That email doesn't look right"
        e is FirebaseAuthInvalidCredentialsException || e is FirebaseAuthInvalidUserException -> "Wrong email or password"
        e is FirebaseAuthException && e.errorCode == "ERROR_OPERATION_NOT_ALLOWED" -> "This sign-in method isn't enabled yet"
        else -> e.message ?: "Sign-in failed"
    }

    suspend fun signOut() {
        if (!available) return
        disconnect(clearLocal = true)
        auth.signOut()
        runCatching { CredentialManager.create(app).clearCredentialState(ClearCredentialStateRequest()) }
    }

    /** Deletes the account and (if nobody else uses it) the household's data. Returns an error or null. */
    suspend fun deleteAccount(): String? = call("deleteAccount").let { (_, err) ->
        if (err == null) signOut()
        err
    }

    // ------------------------------------------------------------------ family

    suspend fun createInvite(): Pair<String?, String?> {
        val (data, err) = call("createInvite")
        return (data?.get("code") as? String) to err
    }

    /** Returns an error message, or null when joined. */
    suspend fun joinHousehold(code: String, bringItems: Boolean): String? {
        val (data, err) = call("joinHousehold", mapOf("code" to code, "bringItems" to bringItems))
        val newHid = data?.get("householdId") as? String ?: return err
        attach(newHid)
        return null
    }

    suspend fun leaveHousehold(): String? {
        val (data, err) = call("leaveHousehold")
        val newHid = data?.get("householdId") as? String ?: return err
        attach(newHid)
        return null
    }

    // ------------------------------------------------------------------ assistant

    /** Asks the cloud assistant. A failure means it can't be reached; the app then answers on-device. */
    suspend fun ask(question: String, lang: String, history: List<Pair<Boolean, String>>): Result<String> {
        if (!available || hid == null) return Result.failure(IllegalStateException("offline"))
        return runCatching {
            val res = functions.getHttpsCallable("assistant").apply { setTimeout(60, TimeUnit.SECONDS) }
                .call(mapOf(
                    "question" to question, "lang" to lang, "today" to LocalDate.now().toString(),
                    "history" to history.takeLast(6).map { (u, t) -> mapOf("fromUser" to u, "text" to t) },
                )).await()
            (res.getData() as Map<*, *>)["answer"] as String
        }
    }

    // ------------------------------------------------------------------ sync

    private suspend fun connect() {
        val (data, err) = call("ensureHousehold")
        val h = data?.get("householdId") as? String
        if (h == null) { _state.update { it.copy(error = err) }; return }
        attach(h)
    }

    private fun attach(newHid: String) {
        detach()
        val lastHid = prefs.getString("hid", null)
        hid = newHid
        _state.update { it.copy(householdId = newHid, error = null) }
        val home = db.document("households/$newHid")

        // First time this phone joins any household: bring along what was already in the app.
        // After that (switching family, or another account) the cloud is the source of truth.
        if (lastHid == null) uploadAll(current())
        prefs.edit().putString("hid", newHid).apply()

        listeners += home.addSnapshotListener { snap, e ->
            if (e != null) { Log.w(TAG, "household", e); return@addSnapshotListener }
            @Suppress("UNCHECKED_CAST")
            val names = snap?.get("memberNames") as? Map<String, String> ?: emptyMap()
            val ids = (snap?.get("members") as? List<*>)?.filterIsInstance<String>() ?: emptyList()
            _state.update { it.copy(members = ids.map { id -> Member(id, names[id] ?: "Member") }) }
        }
        listeners += home.collection("foods").addSnapshotListener { snap, e ->
            if (e != null || snap == null) { e?.let { Log.w(TAG, "foods", it) }; return@addSnapshotListener }
            val remote = snap.documents.mapNotNull { d -> d.data?.let(::foodFromDoc) }
            applyRemote { s -> s.copy(foods = mergeRemoteFoods(remote, s.foods, ::cachedPhoto)) }
            remote.forEach { f -> f.photoRef?.let { if (cachedPhoto(it) == null) download(it) } }
            uploadPendingPhotos()
        }
        listeners += home.collection("shopping").addSnapshotListener { snap, e ->
            if (e != null || snap == null) return@addSnapshotListener
            val remote = snap.documents.mapNotNull { d -> d.data?.let(::shoppingFromDoc) }
            applyRemote { s -> s.copy(shopping = orderShopping(remote, s.shopping)) }
        }
        listeners += home.collection("logs").orderBy("ts", Query.Direction.DESCENDING).limit(LOG_LIMIT)
            .addSnapshotListener { snap, e ->
                if (e != null || snap == null) return@addSnapshotListener
                val remote = snap.documents.mapNotNull { d -> d.data?.let(::logFromDoc) }
                applyRemote { s -> s.copy(logs = remote) }
            }
    }

    private fun detach() {
        listeners.forEach { it.remove() }
        listeners.clear()
        hid = null
    }

    private fun disconnect(clearLocal: Boolean) {
        detach()
        prefs.edit().remove("hid").apply()
        _state.value = CloudState(available = available)
        // The data belongs to the account now, so don't leave it on a phone that signed out.
        if (clearLocal) applyRemote { s ->
            s.foods.forEach { f -> f.photoPath?.let { File(it).delete() } }
            s.copy(foods = emptyList(), shopping = emptyList(), logs = emptyList())
        }
    }

    /** Called after every local change. Writes the difference; Firestore queues it while offline. */
    fun push(old: AppState, new: AppState) {
        val h = hid ?: return
        val home = db.document("households/$h")
        val foods = diffFoods(old.foods, new.foods)
        val shopping = diffShopping(old.shopping, new.shopping)
        val logs = diffLogs(old.logs, new.logs)
        if (foods.isEmpty && shopping.isEmpty && logs.isEmpty) return

        val ops = mutableListOf<(com.google.firebase.firestore.WriteBatch) -> Unit>()
        foods.upserts.forEach { f -> ops += { b -> b.set(home.collection("foods").document(f.id), f.toDoc()) } }
        foods.deletes.forEach { f -> ops += { b -> b.delete(home.collection("foods").document(f.id)) } }
        shopping.upserts.forEach { s -> ops += { b -> b.set(home.collection("shopping").document(s.id), s.toDoc()) } }
        shopping.deletes.forEach { s -> ops += { b -> b.delete(home.collection("shopping").document(s.id)) } }
        logs.upserts.take(LOG_LIMIT.toInt()).forEach { l -> ops += { b -> b.set(home.collection("logs").document(l.id), l.toDoc()) } }
        logs.deletes.forEach { l -> ops += { b -> b.delete(home.collection("logs").document(l.id)) } }
        ops.chunked(450).forEach { chunk ->
            val batch = db.batch(); chunk.forEach { it(batch) }
            batch.commit().addOnFailureListener { Log.w(TAG, "push", it) }
        }

        // Photos no longer used by any item are removed from storage.
        val stillUsed = new.foods.mapNotNull { it.photoRef }.toSet()
        (foods.deletes.mapNotNull { it.photoRef } + foods.upserts.mapNotNull { u -> old.foods.firstOrNull { it.id == u.id }?.photoRef })
            .filter { it !in stillUsed }.distinct()
            .forEach { ref -> storage.reference.child(ref).delete().addOnFailureListener { Log.w(TAG, "photo delete", it) } }
        uploadPendingPhotos(new)
    }

    private fun uploadAll(s: AppState) {
        push(AppState(), s.copy(logs = s.logs.take(LOG_LIMIT.toInt())))
    }

    private fun uploadPendingPhotos(s: AppState = current()) {
        val h = hid ?: return
        s.foods.filter { it.photoPath != null && it.photoRef == null && it.id !in uploading }.forEach { f ->
            uploading += f.id
            scope.launch(Dispatchers.IO) {
                try {
                    val file = File(f.photoPath!!)
                    if (!file.exists()) return@launch
                    val ref = "households/$h/photos/${UUID.randomUUID()}.jpg"
                    storage.reference.child(ref).putFile(Uri.fromFile(file)).await()
                    // Remember the local copy under the cloud name too, so it is never downloaded again.
                    file.copyTo(cacheFile(ref), overwrite = true)
                    mutate { st -> st.copy(foods = st.foods.map { if (it.id == f.id && it.photoPath == f.photoPath) it.copy(photoRef = ref) else it }) }
                } catch (e: Exception) {
                    Log.w(TAG, "photo upload (will retry)", e)
                } finally {
                    uploading -= f.id
                }
            }
        }
    }

    private fun cacheFile(ref: String): File {
        val name = MessageDigest.getInstance("SHA-1").digest(ref.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(File(app.filesDir, "photos").apply { mkdirs() }, "cloud_$name.jpg")
    }

    private fun cachedPhoto(ref: String): String? = cacheFile(ref).takeIf { it.exists() }?.absolutePath

    private fun download(ref: String) {
        if (!downloading.add(ref)) return
        scope.launch(Dispatchers.IO) {
            try {
                val target = cacheFile(ref)
                val tmp = File(target.path + ".part")
                storage.reference.child(ref).getFile(tmp).await()
                tmp.renameTo(target)
                applyRemote { s -> s.copy(foods = s.foods.map { if (it.photoRef == ref && it.photoPath == null) it.copy(photoPath = target.absolutePath) else it }) }
            } catch (e: Exception) {
                Log.w(TAG, "photo download", e)
            } finally {
                downloading -= ref
            }
        }
    }

    /** Calls a Cloud Function. Returns (data, null) or (null, user-facing error). */
    private suspend fun call(name: String, data: Map<String, Any?> = emptyMap()): Pair<Map<*, *>?, String?> {
        if (!available || auth.currentUser == null) return null to "Sign in first"
        _state.update { it.copy(busy = true) }
        return try {
            val res = functions.getHttpsCallable(name).apply { setTimeout(30, TimeUnit.SECONDS) }.call(data).await()
            (res.getData() as? Map<*, *> ?: emptyMap<String, Any>()) to null
        } catch (e: FirebaseFunctionsException) {
            Log.w(TAG, name, e); null to (e.message ?: e.code.name)
        } catch (e: Exception) {
            Log.w(TAG, name, e); null to "No connection. Try again."
        } finally {
            _state.update { it.copy(busy = false) }
        }
    }

    private companion object {
        const val TAG = "CloudSync"
        const val LOG_LIMIT = 1000L
    }
}

private var emulatorsWired = false

/** Debug builds with firebase.emulatorHost in local.properties use the local Firebase emulators. Must run before first use. */
private fun useEmulatorsIfConfigured() {
    val host = com.fridgefirst.app.BuildConfig.FIREBASE_EMULATOR_HOST
    if (host.isBlank() || emulatorsWired) return
    emulatorsWired = true
    FirebaseAuth.getInstance().useEmulator(host, 9099)
    FirebaseFirestore.getInstance().useEmulator(host, 8080)
    FirebaseStorage.getInstance().useEmulator(host, 9199)
    FirebaseFunctions.getInstance().useEmulator(host, 5001)
}
