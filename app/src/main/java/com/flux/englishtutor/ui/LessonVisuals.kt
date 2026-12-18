/*
 * Visual identity of a lesson: its icon and the tint of its category, shown as a tile.
 * HOW: Catalog lessons name a category and an icon key (assets/lessons.json); lessons created by
 * voice have neither and share one icon in the brand colors. Icon keys are Material Symbols names.
 */
package com.flux.englishtutor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AssignmentReturn
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Architecture
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.CarRepair
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.Luggage
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.RateReview
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.WavingHand
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.flux.englishtutor.lesson.Lesson

/** The catalog's icon keys and their icons. */
internal val LESSON_ICONS: Map<String, ImageVector> = mapOf(
    "forum" to Icons.Rounded.Forum,
    "newspaper" to Icons.Rounded.Newspaper,
    "balance" to Icons.Rounded.Balance,
    "waving_hand" to Icons.Rounded.WavingHand,
    "family_restroom" to Icons.Rounded.FamilyRestroom,
    "schedule" to Icons.Rounded.Schedule,
    "event" to Icons.Rounded.Event,
    "directions" to Icons.Rounded.Directions,
    "train" to Icons.Rounded.Train,
    "hotel" to Icons.Rounded.Hotel,
    "park" to Icons.Rounded.Park,
    "flight" to Icons.Rounded.Flight,
    "luggage" to Icons.Rounded.Luggage,
    "local_cafe" to Icons.Rounded.LocalCafe,
    "restaurant" to Icons.Rounded.Restaurant,
    "shopping_bag" to Icons.Rounded.ShoppingBag,
    "phone_in_talk" to Icons.Rounded.PhoneInTalk,
    "local_hospital" to Icons.Rounded.LocalHospital,
    "assignment_return" to Icons.AutoMirrored.Rounded.AssignmentReturn,
    "apartment" to Icons.Rounded.Apartment,
    "car_repair" to Icons.Rounded.CarRepair,
    "groups" to Icons.Rounded.Groups,
    "work" to Icons.Rounded.Work,
    "headset_mic" to Icons.Rounded.HeadsetMic,
    "slideshow" to Icons.Rounded.Slideshow,
    "architecture" to Icons.Rounded.Architecture,
    "payments" to Icons.Rounded.Payments,
    "rate_review" to Icons.Rounded.RateReview,
)

/** A category's tile colors: container and content, for the light and for the dark theme. */
internal class CategoryTint(val container: Color, val content: Color, val darkContainer: Color, val darkContent: Color)

/** The catalog's categories and their tints: muted, distinct hues that sit beside the brand palette. */
internal val CATEGORY_TINTS: Map<String, CategoryTint> = mapOf(
    "everyday" to CategoryTint(Color(0xFFD7EFDF), Color(0xFF24613D), Color(0xFF1E4A31), Color(0xFFA8D9B8)),
    "travel" to CategoryTint(Color(0xFFD6E6F7), Color(0xFF1F5A8A), Color(0xFF1A4166), Color(0xFFA9CDF0)),
    "services" to CategoryTint(Color(0xFFF6E6C8), Color(0xFF7A5410), Color(0xFF5A3F0C), Color(0xFFEBC98A)),
    "work" to CategoryTint(Color(0xFFE4E0F5), Color(0xFF4A3F8C), Color(0xFF362E66), Color(0xFFC9C1F2)),
    "discussion" to CategoryTint(Color(0xFFF8DDD4), Color(0xFF8C3B24), Color(0xFF6B2C1A), Color(0xFFF2B9A6)),
)

/**
 * WHAT: A 48dp rounded tile with the lesson's icon in its category tint.
 * HOW: A lesson without a known category or icon (created by voice) gets the shared icon in the
 * primary container colors. The tint follows the system dark setting, like the app theme.
 */
@Composable
fun LessonTile(lesson: Lesson, modifier: Modifier = Modifier) {
    val tint = lesson.category?.let { CATEGORY_TINTS[it] }
    val dark = isSystemInDarkTheme()
    val container = when {
        tint == null -> MaterialTheme.colorScheme.primaryContainer
        dark -> tint.darkContainer
        else -> tint.container
    }
    val content = when {
        tint == null -> MaterialTheme.colorScheme.onPrimaryContainer
        dark -> tint.darkContent
        else -> tint.content
    }
    Box(
        modifier = modifier
            .size(48.dp)
            .background(container, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = lesson.icon?.let { LESSON_ICONS[it] } ?: Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = content,
        )
    }
}
