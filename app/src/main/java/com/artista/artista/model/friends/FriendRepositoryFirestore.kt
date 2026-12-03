// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.model.friends

import com.artista.artista.model.error.AppException
import com.artista.artista.model.error.translateFirestoreErrors
import com.artista.artista.model.user.UserId
import com.artista.artista.resources.C
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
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
   * Adds a user to the friends of the signed-in user.
   *
   * @param friendId identifier of the user to add
   * @throws AppException.InvalidInput if [friendId] is blank or is the signed-in user's own id
   * @throws AppException.Unauthorized if no user is authenticated
   * @throws AppException if Firestore cannot complete the write
   */
  override suspend fun addFriend(friendId: UserId): Unit = translateFirestoreErrors {
    requireFriendId(friendId)
    val userId = currentUserId()
    if (friendId == userId) throw AppException.InvalidInput("Users cannot add themselves")
    friendDocument(userId, friendId)
        .set(
            mapOf(
                // Repeats the document id, so the friend can be read from the data alone, as the
                // saved artworks do.
                "uid" to friendId,
                // Lets the friend list show the most recent friends first.
                "addedAt" to FieldValue.serverTimestamp(),
            )
        )
        .await()
  }

  /**
   * Checks whether a user is a friend of the signed-in user.
   *
   * @param friendId identifier of the user to check
   * @return whether the user is a friend of the signed-in user
   * @throws AppException.InvalidInput if [friendId] is blank
   * @throws AppException.Unauthorized if no user is authenticated
   * @throws AppException if Firestore cannot complete the read
   */
  override suspend fun isFriend(friendId: UserId): Boolean = translateFirestoreErrors {
    requireFriendId(friendId)
    friendDocument(currentUserId(), friendId).get().await().exists()
  }

  /** Returns the authenticated user's id, or rejects access when signed out. */
  private fun currentUserId(): UserId =
      auth.currentUser?.uid?.takeIf(String::isNotBlank)
          ?: throw AppException.Unauthorized("A signed-in user is required to access friends")

  /** Rejects a friend id that cannot be used as a Firestore document id. */
  private fun requireFriendId(friendId: UserId) {
    if (friendId.isBlank()) throw AppException.InvalidInput("Friend uid is blank")
  }

  /** Returns the document of a friend in the friends subcollection of the given user. */
  private fun friendDocument(userId: UserId, friendId: UserId) =
      db.collection(C.Constants.USER_COLLECTION_PATH)
          .document(userId)
          .collection(C.Constants.FRIENDS_COLLECTION_PATH)
          .document(friendId)
}
