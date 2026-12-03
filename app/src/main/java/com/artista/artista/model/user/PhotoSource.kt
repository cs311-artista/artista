// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
package com.artista.artista.model.user

/**
 * Records what last set the picture of a profile, so that a reader knows whether it may replace it.
 *
 * The identity provider reports its picture again on every sign-in. Without this record, the
 * picture a user chose from an artwork would be replaced by the provider's own at the next session
 * restore, and nothing afterwards could tell the two apart: both are only a URL.
 *
 * @author timo-by
 */
enum class PhotoSource {

  /**
   * The picture reported by the identity provider.
   *
   * It is also what a profile written before this enum existed is read as, which keeps the refresh
   * of the Google picture working on every account without a migration.
   */
  PROVIDER,

  /**
   * An artwork the user picked as their picture.
   *
   * The provider never replaces it: the choice was deliberate, and only the user changes it.
   */
  ARTWORK,

  /**
   * A source this build does not recognise, read from a document that names one it does not know.
   *
   * A newer build, or a hand-edited document, may record a choice this one cannot interpret. It is
   * kept apart from [PROVIDER] so that the provider refresh, which replaces a provider-owned
   * picture, leaves the picture alone. That only protects the picture: a whole-profile save
   * ([UserRepository.createUser], [UserRepository.updateUser]) serialises this source back as
   * `UNKNOWN`, replacing the original name, so a newer build can no longer read the choice.
   * [UserRepository.updatePhotoUrl] never writes this value.
   */
  UNKNOWN,
}
