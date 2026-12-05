package com.pasha.skincare.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import com.pasha.skincare.R

/** Maps a body part's icon (an emoji today) to its painted picture, if there is one. */
object BodyIcons {
    fun resFor(icon: String): Int? = when {
        icon.startsWith("👁") -> R.drawable.bp_eyes
        icon.startsWith("✋") -> R.drawable.bp_hands
        icon.startsWith("🦶") -> R.drawable.bp_feet
        else -> null
    }

    /** A picture you chose yourself for a body part you added (saved as photo:filename). */
    fun photoName(icon: String): String? = if (icon.startsWith("photo:")) icon.removePrefix("photo:") else null

    fun isPicture(icon: String): Boolean = resFor(icon) != null || photoName(icon) != null

    /** The icon as text for places that can only show text (menus). Pictures show nothing. */
    fun textOnly(icon: String): String = if (isPicture(icon)) "" else icon
}

@Composable
fun BodyIcon(icon: String, size: Dp, fontSize: TextUnit, whiteCircle: Boolean = true) {
    val res = BodyIcons.resFor(icon)
    val photo = BodyIcons.photoName(icon)
    if (photo != null) {
        PhotoThumb(photo, size)
    } else if (res != null) {
        val base = Modifier.size(size).clip(CircleShape)
        Image(
            painterResource(res), contentDescription = null,
            modifier = if (whiteCircle) base.background(Color.White) else base,
        )
    } else {
        Text(icon, fontSize = fontSize)
    }
}
