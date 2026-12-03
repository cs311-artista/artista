// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
package com.artista.artista.model.user

/**
 * Represents a registered user in the app and the preferences attached to their account.
 *
 * @property uid the unique identifier of the user.
 * @property userName the display name chosen by the user, if any.
 * @property preference the saved preferences used to personalize recommendations.
 * @property photoUrl the URL of the picture of the user, if any: the one the identity provider
 *   reports until the user picks an artwork instead.
 * @property photoSource what last set [photoUrl]. It defaults to the provider so that a profile
 *   written before the owner existed, which stores no such field, is read as provider-owned rather
 *   than rejected: no migration is needed.
 * @author 5kyPhy
 */
data class User(
    val uid: UserId,
    val userName: String? = null,
    val preference: UserPreference,
    val photoUrl: String? = null,
    val photoSource: PhotoSource = PhotoSource.PROVIDER,
)

typealias UserId = String
