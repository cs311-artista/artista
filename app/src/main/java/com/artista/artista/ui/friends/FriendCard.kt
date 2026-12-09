// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.ui.friends

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import com.artista.artista.R
import com.artista.artista.ui.components.RemoteImage
import com.artista.artista.ui.theme.ArtistaColors
import com.artista.artista.ui.theme.ArtistaTheme
import com.artista.artista.ui.theme.Dimensions
import kotlin.math.sqrt

/** Content of the corner slot of a [FriendCard], usually one of [FriendCardActions]. */
typealias FriendCardAction = @Composable () -> Unit

/**
 * Outlined card showing a user's profile picture and name, used wherever the app lists other users,
 * such as friends and friend search results.
 *
 * An optional [action], typically an add or remove button, is centered on the card's border at its
 * rounded top-end corner, half outside the card. Room for that slot is always kept, with or without
 * an action, so that cards in a list stay aligned whichever of them carries a button.
 *
 * The card has no outer margin of its own: a list places it with
 * [Dimensions.friendCardListHorizontalPadding], so that it is narrower than the search bar.
 *
 * @param modifier modifier applied to the card, e.g. to give each card of a list its own test tag.
 * @param name the user's display name, or null when they have not chosen one; a blank or missing
 *   name is replaced by a generic label.
 * @param photoUrl link of the user's profile picture, or null to show the placeholder.
 * @param action content of the corner slot, sized [Dimensions.friendCardActionSize], or null for no
 *   action. Use one of [FriendCardActions], so that the same action looks the same everywhere.
 * @param cardSemantics extra semantics of the picture and name, which screen readers read as one
 *   item, e.g. accessibility actions offered on every card of a list.
 * @param onClick invoked when the user taps the picture or the name, e.g. to open that user's
 *   profile, or null to keep the card inert. The [action] keeps its own click.
 * @author hixeum
 */
@Composable
fun FriendCard(
    modifier: Modifier = Modifier,
    name: String?,
    photoUrl: String?,
    action: FriendCardAction? = null,
    cardSemantics: SemanticsPropertyReceiver.() -> Unit = {},
    onClick: (() -> Unit)? = null,
) {
  val displayedName = displayedName(name)
  val actionOverhang = actionSlotOverhang()
  val cardShape = RoundedCornerShape(Dimensions.cornerRadiusMedium)

  Box(modifier = modifier.fillMaxWidth()) {
    Surface(
        modifier =
            Modifier.fillMaxWidth()
                .padding(top = actionOverhang, end = actionOverhang)
                // Clipped first so the ripple follows the rounded card rather than its bounds.
                .clip(cardShape)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                // Picture and name are read as one item; the action stays a separate button.
                .semantics(mergeDescendants = true, properties = cardSemantics)
                .testTag(FriendCardTestTags.CARD),
        shape = cardShape,
        color = MaterialTheme.colorScheme.surface,
        // Outlined as in the mocks, so each user stands out as a separate item in the list.
        border = BorderStroke(Dimensions.standardStrokeWidth, MaterialTheme.colorScheme.outline),
    ) {
      Row(
          modifier = Modifier.padding(Dimensions.friendCardContentPadding),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        RemoteImage(
            imageUrl = photoUrl,
            contentDescription =
                stringResource(R.string.friend_card_picture_description, displayedName),
            contentScale = ContentScale.Crop,
            imageTestTag = FriendCardTestTags.PICTURE,
            fallbackTestTag = FriendCardTestTags.PICTURE_PLACEHOLDER,
            modifier =
                Modifier.size(Dimensions.friendCardPictureSize)
                    // Clipped before the background so the placeholder fills the circle.
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            fallback = { fallbackModifier ->
              // The name next to it already identifies the user, so the icon is not announced.
              Icon(
                  imageVector = Icons.Outlined.Person,
                  contentDescription = null,
                  modifier = fallbackModifier,
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            },
        )
        Spacer(modifier = Modifier.width(Dimensions.friendCardPictureNameSpacing))
        Text(
            text = displayedName,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
      }
    }
    // The slot grows in and shrinks away rather than popping, e.g. when edit mode starts or ends,
    // or once a user is added. AnimatedContent keeps showing the old action while it shrinks away,
    // which a plain check of the current action could not do.
    AnimatedContent(
        targetState = action,
        modifier = Modifier.align(Alignment.TopEnd),
        transitionSpec = {
          (fadeIn() + scaleIn()) togetherWith (fadeOut() + scaleOut()) using null
        },
        // Only appearing and disappearing animate: a new action replacing another, e.g. the same
        // button rebuilt on recomposition, is shown at once.
        contentKey = { it != null },
        label = "friendCardAction",
    ) { shownAction ->
      if (shownAction != null) {
        // A button bigger than the slot, such as an IconButton with its 48dp touch target, is still
        // drawn at the slot size; its touch area extends beyond it, so it stays easy to tap.
        Box(
            modifier =
                Modifier.size(Dimensions.friendCardActionSize)
                    // Opaque backdrop in the card's color: icons with see-through parts, such as
                    // the
                    // plus cut out of AddCircle, would otherwise let the border show through them.
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .testTag(FriendCardTestTags.ACTION),
            contentAlignment = Alignment.Center,
        ) {
          shownAction()
        }
      }
    }
  }
}

/**
 * Actions offered in the corner slot of a [FriendCard], kept in one place so that every screen
 * shows the same icon, color and description for the same action.
 *
 * @author hixeum
 */
object FriendCardActions {

  /**
   * Green plus, to add the user of the card to the friends, as in the adding mocks.
   *
   * @param name the user's name, as given to the card, to describe the button to screen readers
   * @param onClick callback invoked when the button is tapped
   * @return the action to pass to the card
   */
  fun add(name: String?, onClick: () -> Unit): FriendCardAction = {
    val color =
        if (MaterialTheme.colorScheme.background.luminance() < 0.5f)
            ArtistaColors.FriendAddActionDark
        else ArtistaColors.FriendAddAction
    ActionButton(
        icon = Icons.Filled.AddCircle,
        description = stringResource(R.string.friend_card_add, displayedName(name)),
        color = color,
        onClick = onClick,
    )
  }

  /**
   * Red cross, to remove the user of the card from the friends, as in the removal mocks.
   *
   * @param name the user's name, as given to the card, to describe the button to screen readers
   * @param onClick callback invoked when the button is tapped
   * @return the action to pass to the card
   */
  fun remove(name: String?, onClick: () -> Unit): FriendCardAction = {
    ActionButton(
        icon = Icons.Filled.Cancel,
        description = stringResource(R.string.friend_card_remove, displayedName(name)),
        color = MaterialTheme.colorScheme.error,
        onClick = onClick,
    )
  }

  /**
   * Icon button filling the corner slot.
   *
   * @param icon icon of the button
   * @param description description read by screen readers
   * @param color tint of the icon
   * @param onClick callback invoked when the button is tapped
   */
  @Composable
  private fun ActionButton(
      icon: ImageVector,
      description: String,
      color: Color,
      onClick: () -> Unit,
  ) {
    IconButton(onClick = onClick) {
      // Fills the slot: an icon keeps its default 24dp otherwise.
      Icon(
          imageVector = icon,
          contentDescription = description,
          modifier = Modifier.fillMaxSize(),
          tint = color,
      )
    }
  }
}

/**
 * Name shown for a user, shared by the card, its actions and the screens talking about the user, so
 * that all name the user the same way. A blank name carries no information, as on the profile
 * screen.
 *
 * @param name the user's name, or null when they have not chosen one
 * @return the name, or a generic label when it is missing or blank
 */
@Composable
internal fun displayedName(name: String?): String =
    name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.friend_card_unnamed)

/**
 * How far the action slot sticks out above and beyond the card, so that its center lies on the
 * card's border, halfway along the rounded top-end corner.
 *
 * The corner is a quarter circle, so its middle is not the corner of the card's bounding box but
 * lies inside it, on the diagonal. The border is drawn inside the shape, so the line the slot is
 * centered on is a quarter circle of radius `r - w / 2` around the point `(r, r)` from the corner,
 * where `r` is the corner radius and `w` the border width. Its middle is at `r - (r - w / 2) / √2`
 * from the corner along each axis, about 6.6dp with the current values.
 *
 * @return the distance by which the slot exceeds the card's top and end edges
 */
internal fun actionSlotOverhang(): Dp {
  val radius = Dimensions.cornerRadiusMedium
  val borderMiddleRadius = radius - Dimensions.standardStrokeWidth / 2
  val insetFromCorner = radius - borderMiddleRadius / sqrt(2f)
  return Dimensions.friendCardActionSize / 2 - insetFromCorner
}

/**
 * Provides stable semantics test tags for the parts of a [FriendCard].
 *
 * Every card of a list uses the same tags; tests tell cards apart by the tag the screen applies
 * through the card's modifier, or by the user's name.
 *
 * @author hixeum
 */
object FriendCardTestTags {
  const val CARD = "friend_card"
  const val PICTURE = "friend_card_picture"
  const val PICTURE_PLACEHOLDER = "friend_card_picture_placeholder"
  const val ACTION = "friend_card_action"
}

/** Previews a friend card with an action and one without, as they appear in a list. */
@Preview(showBackground = true)
@Composable
internal fun FriendCardPreview() {
  ArtistaTheme {
    Column(modifier = Modifier.padding(horizontal = Dimensions.friendCardListHorizontalPadding)) {
      FriendCard(
          name = "Ivan Shishkin",
          photoUrl = null,
          action = FriendCardActions.add(name = "Ivan Shishkin", onClick = {}),
      )
      FriendCard(
          name = "Claude Monet",
          photoUrl = null,
          action = FriendCardActions.remove(name = "Claude Monet", onClick = {}),
      )
      FriendCard(name = "Berthe Morisot", photoUrl = null)
    }
  }
}
