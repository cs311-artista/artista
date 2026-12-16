// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
package com.artista.artista.model.user

import com.artista.artista.model.artwork.ArtworkId
import com.artista.artista.model.error.AppException
import com.artista.artista.model.error.toAppException
import com.artista.artista.model.error.translateFirestoreErrors
import com.artista.artista.resources.C
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await

/**
 * Firestore-backed implementation of the user repository.
 *
 * Every operation runs through [translateFirestoreErrors], so Firestore failures reach callers as
 * [AppException] and ViewModels never depend on Firebase.
 *
 * @param db the Firestore instance used to persist user profiles
 * @param collectionPath the Firestore collection containing the user profiles
 * @author krfpn
 * @author Copilot (223556219+Copilot@users.noreply.github.com)
 */
class UserRepositoryFirestore(
    private val db: FirebaseFirestore,
    private val collectionPath: String = C.Constants.USER_COLLECTION_PATH,
) : UserRepository {
  /**
   * Creates a user profile using the user's authentication UID as the document ID.
   *
   * @param user the user profile to store
   * @throws AppException.AlreadyExists if a profile already uses this UID
   * @throws AppException if Firestore cannot write the profile
   */
  override suspend fun createUser(user: User): Unit = translateFirestoreErrors {
    // Using the authentication UID as the document ID keeps Auth and Firestore identities aligned.
    val documentReference = db.collection(collectionPath).document(user.uid)
    val document = documentReference.get().await()
    if (document.exists()) {
      throw AppException.AlreadyExists("User '${user.uid}' already exists")
    }

    // Only create the profile after confirming that the UID is not already stored.
    documentReference.set(user.toFirestoreData()).await()
  }

  /**
   * Retrieves a user profile by its unique identifier.
   *
   * @param userId the unique identifier of the user to retrieve
   * @return the stored user profile
   * @throws AppException.InvalidInput if [userId] is not a valid user id, see [requireValidUserId]
   * @throws AppException.NotFound if the document does not exist
   * @throws AppException.InvalidData if the document is malformed
   * @throws AppException if Firestore cannot read the document
   */
  override suspend fun getUser(userId: String): User = translateFirestoreErrors {
    // The id can come from a friend code typed by a user, so it must not reach the path unchecked.
    requireValidUserId(userId)
    // Awaiting the Task keeps Firestore asynchronous without blocking the calling coroutine.
    val document = db.collection(collectionPath).document(userId).get().await()

    if (!document.exists()) {
      throw AppException.NotFound("User '$userId' was not found")
    }

    documentToUser(document)
  }

  /**
   * Updates an existing user profile.
   *
   * @param userId the unique identifier of the user to update
   * @param newValue the replacement user profile
   * @throws AppException.InvalidInput if [userId] differs from the UID of [newValue]
   * @throws AppException.NotFound if the user does not exist
   * @throws AppException if Firestore cannot update the profile
   */
  override suspend fun updateUser(userId: String, newValue: User): Unit = translateFirestoreErrors {
    if (userId != newValue.uid) {
      throw AppException.InvalidInput("User ID does not match the replacement profile")
    }

    // Check existence first because set() would otherwise create a missing user document.
    val document = db.collection(collectionPath).document(userId).get().await()
    if (!document.exists()) {
      throw AppException.NotFound("User '$userId' was not found")
    }

    db.collection(collectionPath).document(userId).set(newValue.toFirestoreData()).await()
  }

  /**
   * Saves only the username of a user profile, creating the profile when it does not exist yet.
   *
   * @param userId the unique identifier of the user to rename
   * @param userName the new username
   * @throws AppException if Firestore refuses or cannot complete the write
   * @author Timz3rr
   */
  override suspend fun updateUsername(userId: UserId, userName: String): Unit =
      translateFirestoreErrors {
        // No read first: offline, reading a profile missing from the local cache fails, while a
        // write alone is queued and sent once the connection returns. The merge keeps the other
        // fields, such as the preferences.
        // The UID is written on every rename because, when the profile is missing from the local
        // cache, Firestore's local copy holds only the fields written here, and getUser needs the
        // UID to read it. The security rules also require it if this write creates the profile,
        // for example after its creation at sign-in failed.
        db.collection(collectionPath)
            .document(userId)
            .set(mapOf("uid" to userId, "userName" to userName), SetOptions.merge())
            .await()
      }

  /**
   * Waits for Firestore to confirm the username, including metadata-only acknowledgements.
   *
   * @param userId the unique identifier of the user
   * @return the confirmed username, or null if the user has no username
   * @throws AppException if Firestore cannot continue observing the profile
   */
  override suspend fun awaitUsernameSync(userId: UserId): String? =
      observeUsernameSnapshots(userId).first { !it.isFromCache && !it.hasPendingWrites }.userName

  private fun observeUsernameSnapshots(userId: UserId): Flow<UsernameSyncSnapshot> = callbackFlow {
    val registration =
        db.collection(collectionPath).document(userId).addSnapshotListener(
            MetadataChanges.INCLUDE
        ) { snapshot, exception ->
          toUsernameSnapshot(snapshot, exception).sendTo(this)
        }

    awaitClose { registration.remove() }
  }

  /**
   * Updates the picture URL and its owner on an existing user profile.
   *
   * Both fields are written in one update, so a reader never observes a URL whose owner still
   * claims the provider, which the next sign-in would use to replace it. The write cannot revert a
   * name or a preference saved by another screen while it is in flight.
   *
   * The document is read first, as [updateUser] and [deleteUser] do, because the security rule of a
   * user compares `request.resource.data.uid`: on a document that does not exist, a field-only
   * update leaves that key out, so the rule denies the write and Firestore reports
   * PERMISSION_DENIED. The caller would then receive [AppException.Unauthorized] instead of the
   * [AppException.NotFound] it needs to tell "this user has no profile" from "this user could not
   * be read".
   *
   * @param userId the unique identifier of the user to update
   * @param photoUrl the URL of the picture to store
   * @param photoSource what set the picture, stored next to it
   * @throws IllegalArgumentException if [photoSource] is [PhotoSource.UNKNOWN]
   * @throws AppException.NotFound if the user does not exist
   * @throws AppException if Firestore cannot update the profile
   * @author timo-by
   */
  override suspend fun updatePhotoUrl(
      userId: String,
      photoUrl: String,
      photoSource: PhotoSource,
  ): Unit {
    require(photoSource != PhotoSource.UNKNOWN) {
      "UNKNOWN describes what was read; it cannot be written"
    }
    translateFirestoreErrors {
      // Check existence first because update() on a missing document is denied by the rules
      // rather than reported as missing.
      val document = db.collection(collectionPath).document(userId).get().await()
      if (!document.exists()) {
        throw AppException.NotFound("User '$userId' was not found")
      }
      // Both fields in one write: a URL whose source still claims the provider owns it would be
      // replaced at the next sign-in, which is the very bug the source exists to prevent.
      // The name of the constant is stored rather than the enum, so that the document stays
      // readable by anything that is not this app, and by the rules.
      document.reference
          .update(mapOf("photoUrl" to photoUrl, "photoSource" to photoSource.name))
          .await()
    }
  }

  /**
   * Adds an artwork to the artworks a user is notified about, creating the profile when it does not
   * exist yet.
   *
   * The backend applies the array union to what it stores, so two devices adding different artworks
   * at the same time both land, and adding the same artwork twice leaves a single entry.
   *
   * @param userId the unique identifier of the user to edit
   * @param artworkId the identifier of the artwork to be notified about
   * @throws AppException.InvalidInput if [artworkId] is blank
   * @throws AppException if Firestore refuses or cannot complete the write
   */
  override suspend fun addNotifyingArtwork(userId: UserId, artworkId: ArtworkId): Unit =
      translateFirestoreErrors {
        requireArtworkId(artworkId)
        writeNotifyingArtworks(userId, FieldValue.arrayUnion(artworkId))
      }

  /**
   * Removes an artwork from the artworks a user is notified about.
   *
   * Removing an artwork that is not in the list is not an error: the backend simply finds nothing
   * to remove.
   *
   * @param userId the unique identifier of the user to edit
   * @param artworkId the identifier of the artwork to stop being notified about
   * @throws AppException.InvalidInput if [artworkId] is blank
   * @throws AppException if Firestore refuses or cannot complete the write
   */
  override suspend fun removeNotifyingArtwork(userId: UserId, artworkId: ArtworkId): Unit =
      translateFirestoreErrors {
        requireArtworkId(artworkId)
        writeNotifyingArtworks(userId, FieldValue.arrayRemove(artworkId))
      }

  /**
   * Applies an array change to the notifying artworks of a user, and nothing else.
   *
   * No read comes first, like in [updateUsername]: offline, a write alone is queued, while the read
   * of a profile missing from the local cache fails. The merge reaches only the nested field
   * `preference.notifyingArtworks`, so the name, the picture and the other preferences are kept.
   * The UID is written for the same reasons as in [updateUsername]: the security rules require it
   * if this write creates the profile, and [getUser] needs it to read what the cache holds.
   *
   * @param userId the unique identifier of the user to edit
   * @param change the array union or array removal to apply
   */
  private suspend fun writeNotifyingArtworks(userId: UserId, change: FieldValue) {
    db.collection(collectionPath)
        .document(userId)
        .set(
            mapOf("uid" to userId, "preference" to mapOf("notifyingArtworks" to change)),
            SetOptions.merge(),
        )
        .await()
  }

  /**
   * Rejects an artwork identifier that cannot be stored.
   *
   * @param artworkId the identifier to check
   * @throws AppException.InvalidInput if [artworkId] is blank
   */
  private fun requireArtworkId(artworkId: ArtworkId) {
    if (artworkId.isBlank()) throw AppException.InvalidInput("Artwork uid is blank")
  }

  /**
   * Deletes a user profile.
   *
   * @param userId the unique identifier of the user to delete
   * @throws AppException.NotFound if the user does not exist
   * @throws AppException if Firestore cannot delete the profile
   */
  override suspend fun deleteUser(userId: String): Unit = translateFirestoreErrors {
    // Check existence first because Firestore delete() succeeds for a missing document.
    val document = db.collection(collectionPath).document(userId).get().await()
    if (!document.exists()) {
      throw AppException.NotFound("User '$userId' was not found")
    }
    // Reuse the reference from the verified snapshot instead of creating a new reference.
    document.reference.delete().await()
  }

  /**
   * Converts a Firestore document into a `User`.
   *
   * @param document the Firestore document to convert
   * @return the `user` represented by the document
   * @throws AppException.InvalidData if required fields are missing or fields have invalid types
   */
  private fun documentToUser(document: DocumentSnapshot): User {
    // The UID is required because it is the stable identity shared with Firebase Authentication.
    val uid =
        document.getString("uid")
            ?: throw AppException.InvalidData("User document '${document.id}' is missing its UID")

    // A missing preference field means no preference chosen yet: a profile created by
    // updateUsername, or Firestore's local copy of a rename queued offline, only holds the UID and
    // the name. Preferences are stored as a nested map, so any other present value is malformed.
    val preferenceData =
        when (val value = document.get("preference")) {
          null -> emptyMap<String, Any>()
          is Map<*, *> -> value
          else ->
              throw AppException.InvalidData(
                  "User document '${document.id}' has invalid preferences"
              )
        }

    // Validate every stored preference item before exposing it as a typed domain list.
    fun readStringList(fieldName: String): List<String> {
      // An absent preference means that the user has not selected any values for that category.
      val value = preferenceData[fieldName] ?: return emptyList()
      val values =
          value as? List<*>
              ?: throw AppException.InvalidData(
                  "User document '${document.id}' has an invalid '$fieldName' preference"
              )
      return values.map { item ->
        // Reject malformed values instead of allowing untyped Firestore data into the domain model.
        item as? String
            ?: throw AppException.InvalidData(
                "User document '${document.id}' has a non-string '$fieldName' preference"
            )
      }
    }

    /**
     * Reads the picture URL stored on the document.
     *
     * The field is read by hand: getString() casts blindly, and its failure would escape as a plain
     * RuntimeException, which translateFirestoreErrors does not translate, since it only handles
     * FirebaseFirestoreException.
     *
     * @return the picture URL of the document, or `null` when it has none
     * @author timo-by
     */
    fun readPhotoUrl(): String? =
        when (val value = document.get("photoUrl")) {
          // Documents written before the picture existed have no such field, and must keep loading:
          // no migration is needed.
          null -> null
          // A blank URL is no picture, so it is exposed as none rather than as an empty address.
          is String -> value.takeIf { it.isNotBlank() }
          // Anything else carries nothing displayable. The picture is cosmetic, while the name
          // and the preferences are not, and the app could not repair the value: the refresh
          // that would overwrite it reads the profile first. An unreadable picture is read as
          // no picture, not as a reason to hide the whole profile.
          else -> null
        }

    /**
     * Reads what set the picture stored on the document.
     *
     * Read by hand for the same reason as the URL: a value that is not one of the known constants
     * carries nothing usable, and must not reach the domain model as an exception.
     *
     * @return the source of the picture; provider-owned when the document names none, which is what
     *   a profile written before the source existed means, and unknown when it names a source this
     *   build does not recognise, so that the provider refresh leaves it alone
     * @author timo-by
     */
    fun readPhotoSource(): PhotoSource =
        when (val value = document.get("photoSource")) {
          // Absent on every profile written before the source existed, and on Firestore's local
          // copy of a rename queued offline: naming no source means the provider owns the picture.
          null -> PhotoSource.PROVIDER
          is String -> PhotoSource.entries.firstOrNull { it.name == value } ?: PhotoSource.UNKNOWN
          // Cosmetic, like the URL: an unreadable source is read as unknown rather than as
          // provider-owned, so that no later refresh takes a picture it cannot interpret as its
          // own.
          else -> PhotoSource.UNKNOWN
        }

    return User(
        uid = uid,
        // A username is optional in the domain model, so a missing field remains null.
        userName = document.getString("userName"),
        preference =
            UserPreference(
                artists = readStringList("artists"),
                type = readStringList("type"),
                timePeriod = readStringList("timePeriod"),
                // De-duplicated because a document edited by hand could hold an artwork twice, and
                // the limit on notifying artworks must count it once.
                notifyingArtworks = readStringList("notifyingArtworks").distinct(),
            ),
        photoUrl = readPhotoUrl(),
        photoSource = readPhotoSource(),
    )
  }
}

/**
 * Converts a user profile into the document stored in Firestore.
 *
 * The keys are written by hand rather than letting Firestore serialize the object by reflection:
 * the release build obfuscates property names, so reflection would store fields such as `a` and
 * `b`, and the security rules, which require the `uid` field, would deny the write. The keys mirror
 * the ones `documentToUser` reads.
 *
 * @return the profile as Firestore-compatible maps, lists and scalar values
 * @author krfpn
 */
internal fun User.toFirestoreData(): Map<String, Any?> =
    mapOf(
        "uid" to uid,
        "userName" to userName,
        "preference" to
            mapOf(
                "artists" to preference.artists,
                "type" to preference.type,
                "timePeriod" to preference.timePeriod,
                "notifyingArtworks" to preference.notifyingArtworks,
            ),
        "photoUrl" to photoUrl,
        // The name of the constant, as updatePhotoUrl writes it, so the rules can read it.
        "photoSource" to photoSource.name,
    )

/**
 * Firestore metadata used internally to wait for a server-confirmed username.
 *
 * @property userName the username in this snapshot, or null if no name is stored
 * @property isFromCache whether this snapshot has not yet been confirmed by the server
 * @property hasPendingWrites whether Firestore still has local writes for this document
 * @author patrickmcdan
 */
internal data class UsernameSyncSnapshot(
    val userName: String?,
    val isFromCache: Boolean,
    val hasPendingWrites: Boolean,
)

/**
 * Converts one Firestore listener callback into the snapshot to emit or the error to close with.
 *
 * Firestore documents that exactly one of the two arguments is non-null. The case where both are
 * null is handled anyway, so a broken contract ends the flow instead of waiting forever.
 *
 * @param snapshot the document snapshot delivered by the listener, if any
 * @param exception the error delivered by the listener, if any
 * @return the username snapshot, or a failure holding the [AppException] to close the flow with
 * @author patrickmcdan
 */
internal fun toUsernameSnapshot(
    snapshot: DocumentSnapshot?,
    exception: FirebaseFirestoreException?,
): Result<UsernameSyncSnapshot> =
    when {
      exception != null -> Result.failure(exception.toAppException())
      snapshot == null ->
          Result.failure(AppException.Unknown("Firestore returned an empty username snapshot"))
      else ->
          Result.success(
              UsernameSyncSnapshot(
                  userName = snapshot.getString("userName"),
                  isFromCache = snapshot.metadata.isFromCache,
                  hasPendingWrites = snapshot.metadata.hasPendingWrites(),
              )
          )
    }

/**
 * Sends a successful username snapshot to a channel or closes it with the failure.
 *
 * @param channel the channel receiving the snapshot or failure
 * @author patrickmcdan, Copilot
 */
internal fun Result<UsernameSyncSnapshot>.sendTo(channel: SendChannel<UsernameSyncSnapshot>) {
  onSuccess { channel.trySend(it) }.onFailure { channel.close(it) }
}
