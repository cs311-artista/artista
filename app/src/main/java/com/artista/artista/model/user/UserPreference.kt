package com.artista.artista.model.user

import com.artista.artista.model.artist.ArtistId
import com.artista.artista.model.artwork.ArtworkId

/**
 * Stores the user preferences used to tailor artwork recommendations.
 *
 * @property artists the artists the user wants to see more often.
 * @property type the artwork categories the user is interested in.
 * @property timePeriod the time periods the user prefers.
 * @property notifyingArtworks the artworks the user wants to be notified about when nearby. A list
 *   rather than a set because Firestore cannot store sets, but it never holds the same artwork
 *   twice: it is only written through [UserRepository.addNotifyingArtwork], whose array union
 *   ignores duplicates, and it is de-duplicated when read.
 * @author 5kyPhy, patrickmcdan
 */
data class UserPreference(
    val artists: List<ArtistId> = emptyList(),
    val type: List<String> = emptyList(),
    val timePeriod: List<String> = emptyList(),
    val notifyingArtworks: List<ArtworkId> = emptyList(),
)
