// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.model.friends

import com.artista.artista.model.error.AppException
import com.artista.artista.model.error.translateFirestoreErrors
import com.artista.artista.model.user.UserId
import com.artista.artista.model.user.requireValidUserId
import com.artista.artista.resources.C
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.tasks.await

/**
 * Stores the friends of the signed-in user in their Firestore subcollection, one document per
 * friend, named after the friend's user id: `Users/{uid}/friends/{friendId}`.
 *
 * A subcollection rather than a list in the user's profile, because the profile is readable by any
 * signed-in user and is rewritten as a whole when saved, which could drop a friend added meanwhile.
 *
 * @param db Firestore database used to store the friends
 * @param auth Firebase Authentication used to identify the signed-in user
 * @author hixeum
 */
class FriendRepositoryFirestore(
    private val db: FirebaseFirestore = Firebase.firestore,
    private val auth: FirebaseAuth = Firebase.auth,
) : FriendRepository {

  /**
   * Adds a user to the friends of the signed-in user, unless they already are one.
   *
   * @param friendId identifier of the user to add
   * @throws AppException.InvalidInput if [friendId] is not a valid user id, or is the signed-in
   *   user's own id
   * @throws AppException.AlreadyExists if the user already is a friend of the signed-in user
   * @throws AppException.Unauthorized if no user is authenticated
   * @throws AppException if Firestore cannot complete the write
   */
  override suspend fun addFriend(friendId: UserId): Unit = translateFirestoreErrors {
    requireValidUserId(friendId)
    val userId = currentUserId()
    if (friendId == userId) throw AppException.InvalidInput("Users cannot add themselves")
    val document = friendDocument(userId, friendId)
    // A transaction, so that the check and the write cannot be split by an add of the same friend
    // from another device: writing over an existing friend would change when they were added.
    val added =
        db.runTransaction { transaction ->
              if (transaction.get(document).exists()) {
                false
              } else {
                transaction.set(
                    document,
                    mapOf(
                        // Repeats the document id, so the friend can be read from the data alone,
                        // as the saved artworks do.
                        "uid" to friendId,
                        // Lets the friend list show the most recent friends first.
                        ADDED_AT_FIELD to FieldValue.serverTimestamp(),
                    ),
                )
                true
              }
            }
            .await()
    if (!added) throw AppException.AlreadyExists("This user already is a friend")
  }

  /**
   * Checks whether a user is a friend of the signed-in user.
   *
   * @param friendId identifier of the user to check
   * @return whether the user is a friend of the signed-in user
   * @throws AppException.InvalidInput if [friendId] is not a valid user id
   * @throws AppException.Unauthorized if no user is authenticated
   * @throws AppException if Firestore cannot complete the read
   */
  override suspend fun isFriend(friendId: UserId): Boolean = translateFirestoreErrors {
    requireValidUserId(friendId)
    friendDocument(currentUserId(), friendId).get().await().exists()
  }

  /**
   * Lists the friends of the signed-in user, the most recently added first.
   *
   * @return the ids of the friends, empty if the signed-in user has none
   * @throws AppException.Unauthorized if no user is authenticated
   * @throws AppException if Firestore cannot complete the query
   */
  override suspend fun getFriends(): List<UserId> = translateFirestoreErrors {
    friendsCollection(currentUserId())
        .orderBy(ADDED_AT_FIELD, Query.Direction.DESCENDING)
        .get()
        .await()
        .documents
        // The document id is the friend's id, so the data does not even need to be read.
        .map { it.id }
  }

  /**
   * Removes a user from the friends of the signed-in user. Removing someone who is not a friend
   * changes nothing.
   *
   * The removal needs the server: offline, it fails after Firestore's retries, within seconds,
   * rather than being stored for later.
   *
   * @param friendId identifier of the user to remove
   * @throws AppException.InvalidInput if [friendId] is not a valid user id
   * @throws AppException.Unauthorized if no user is authenticated
   * @throws AppException.Network if the server cannot be reached, e.g. offline
   * @throws AppException if Firestore cannot complete the deletion
   */
  override suspend fun removeFriend(friendId: UserId): Unit = translateFirestoreErrors {
    requireValidUserId(friendId)
    val document = friendDocument(currentUserId(), friendId)
    // A transaction rather than a plain delete: offline, a delete only completes once the server
    // confirms it, so it would wait until the device is back online, while a transaction fails.
    // Failing also means nothing is left queued to remove the friend later, after the user was told
    // the removal failed.
    db.runTransaction { transaction ->
          if (transaction.get(document).exists()) transaction.delete(document)
        }
        .await()
  }

  /** Returns the authenticated user's id, or rejects access when signed out. */
  private fun currentUserId(): UserId =
      auth.currentUser?.uid?.takeIf(String::isNotBlank)
          ?: throw AppException.Unauthorized("A signed-in user is required to access friends")

  /** Returns the friends subcollection of the given user. */
  private fun friendsCollection(userId: UserId) =
      db.collection(C.Constants.USER_COLLECTION_PATH)
          .document(userId)
          .collection(C.Constants.FRIENDS_COLLECTION_PATH)

  /** Returns the document of a friend in the friends subcollection of the given user. */
  private fun friendDocument(userId: UserId, friendId: UserId) =
      friendsCollection(userId).document(friendId)

  private companion object {
    /** Field holding the server time a friend was added, by which the friends are sorted. */
    const val ADDED_AT_FIELD = "addedAt"
  }
}
