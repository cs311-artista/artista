// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.model.user

import com.artista.artista.model.error.AppException

/**
 * Characters a user id may contain. Firebase Authentication ids are letters and digits, at most 128
 * of them; underscores and hyphens are accepted for the ids of mock users.
 *
 * An allowlist rather than a list of forbidden characters, so that nothing that changes a Firestore
 * path, such as `/`, `.` or `..`, can slip through.
 */
private val USER_ID_PATTERN = Regex("^[A-Za-z0-9_-]{1,128}$")

/**
 * Ids Firestore reserves for itself, such as `__name__`. Allowed by [USER_ID_PATTERN] because of
 * the underscores, so they are rejected separately.
 */
private val RESERVED_ID_PATTERN = Regex("^__.*__$")

/**
 * Checks that a user id can safely be used as a Firestore document id.
 *
 * Ids typed or pasted by users, such as friend codes, end up in a document path. Without this
 * check, an id containing `/` would read another document than intended, and one that is not a
 * valid document id would make Firestore throw an error that crashes the app.
 *
 * @param userId the id to check
 * @throws AppException.InvalidInput if [userId] is empty, too long, contains other characters than
 *   letters, digits, `_` and `-`, or has the `__name__` form Firestore reserves
 * @author hixeum
 */
fun requireValidUserId(userId: String) {
  // The id is not repeated in the message: it may be anything a user pasted.
  if (!USER_ID_PATTERN.matches(userId) || RESERVED_ID_PATTERN.matches(userId)) {
    throw AppException.InvalidInput("Invalid user id")
  }
}
