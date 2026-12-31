package com.dparadox.hibiki.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dparadox.hibiki.R
import com.dparadox.hibiki.data.CompanionChoice
import com.dparadox.hibiki.data.CompanionStore
import com.dparadox.hibiki.data.DesignIdentity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar

/** Facial expression shown beside the greeting. */
enum class CompanionExpression { HAPPY, SHY, ANGRY }

/**
 * Expression for a time of day: happy through the day, shy and soft
 * in the evening/night, and a cute angry pout deep at night
 * (23:00-03:59) scolding Master for staying up late.
 */
fun expressionForHour(hour: Int): CompanionExpression = when (hour) {
    in 4..15 -> CompanionExpression.HAPPY
    in 16..22 -> CompanionExpression.SHY
    else -> CompanionExpression.ANGRY // 23, 0..3
}

/** Next expression when the greeting face is tapped. */
fun CompanionExpression.next(): CompanionExpression = when (this) {
    CompanionExpression.HAPPY -> CompanionExpression.SHY
    CompanionExpression.SHY -> CompanionExpression.ANGRY
    CompanionExpression.ANGRY -> CompanionExpression.HAPPY
}

/** One companion character: display name, series and face artwork. */
data class CompanionCharacter(
    val choice: CompanionChoice,
    val name: String,
    val shortName: String,
    val series: String,
    @DrawableRes val faceRes: Int,
    @DrawableRes val happyRes: Int,
    @DrawableRes val shyRes: Int,
    @DrawableRes val angryRes: Int,
    @DrawableRes val poseRes: Int,
    val voiceGreeting: String,
    /**
     * Face centre in the pose artwork as a fraction of its height
     * (0 = top). The wide Waifu widget crops the tall pose to its
     * own aspect around this point, so the face stays in frame
     * instead of a blind top/centre crop. Estimated per character
     * from the pose images (faces sit in the upper third).
     */
    val poseFocalY: Float = 0.32f
) {
    @DrawableRes
    fun faceResFor(expression: CompanionExpression): Int = when (expression) {
        CompanionExpression.HAPPY -> happyRes
        CompanionExpression.SHY -> shyRes
        CompanionExpression.ANGRY -> angryRes
    }
}

/** All companion characters, in selector / auto-rotation order. */
val COMPANION_CHARACTERS: List<CompanionCharacter> = listOf(
    CompanionCharacter(
        CompanionChoice.NEZUKO, "Nezuko Kamado", "Nezuko",
        "Demon Slayer", R.drawable.companion_nezuko,
        R.drawable.companion_nezuko_happy,
        R.drawable.companion_nezuko_shy,
        R.drawable.companion_nezuko_angry,
        R.drawable.companion_nezuko_pose,
        "Mmph, Master~",
        poseFocalY = 0.37f
    ),
    CompanionCharacter(
        CompanionChoice.MITSURI, "Mitsuri Kanroji", "Mitsuri",
        "Demon Slayer", R.drawable.companion_mitsuri,
        R.drawable.companion_mitsuri_happy,
        R.drawable.companion_mitsuri_shy,
        R.drawable.companion_mitsuri_angry,
        R.drawable.companion_mitsuri_pose,
        "Master, Master!",
        poseFocalY = 0.36f
    ),
    CompanionCharacter(
        CompanionChoice.SHINOBU, "Shinobu Kocho", "Shinobu",
        "Demon Slayer", R.drawable.companion_shinobu,
        R.drawable.companion_shinobu_happy,
        R.drawable.companion_shinobu_shy,
        R.drawable.companion_shinobu_angry,
        R.drawable.companion_shinobu_pose,
        "Ara ara, Master~",
        poseFocalY = 0.31f
    ),
    CompanionCharacter(
        CompanionChoice.HINATA, "Hinata Hyuga", "Hinata",
        "Naruto", R.drawable.companion_hinata,
        R.drawable.companion_hinata_happy,
        R.drawable.companion_hinata_shy,
        R.drawable.companion_hinata_angry,
        R.drawable.companion_hinata_pose,
        "Welcome back, Master",
        poseFocalY = 0.32f
    ),
    CompanionCharacter(
        CompanionChoice.MARIN, "Marin Kitagawa", "Marin",
        "My Dress-Up Darling", R.drawable.companion_marin,
        R.drawable.companion_marin_happy,
        R.drawable.companion_marin_shy,
        R.drawable.companion_marin_angry,
        R.drawable.companion_marin_pose,
        "Yo, Master!",
        poseFocalY = 0.29f
    ),
    CompanionCharacter(
        CompanionChoice.ROXY, "Roxy Migurdia", "Roxy",
        "Mushoku Tensei", R.drawable.companion_roxy,
        R.drawable.companion_roxy_happy,
        R.drawable.companion_roxy_shy,
        R.drawable.companion_roxy_angry,
        R.drawable.companion_roxy_pose,
        "Welcome home, Master",
        poseFocalY = 0.32f
    ),
    CompanionCharacter(
        CompanionChoice.REM, "Rem", "Rem",
        "Re:Zero", R.drawable.companion_rem,
        R.drawable.companion_rem_happy,
        R.drawable.companion_rem_shy,
        R.drawable.companion_rem_angry,
        R.drawable.companion_rem_pose,
        "Welcome home, Master",
        poseFocalY = 0.27f
    ),
    CompanionCharacter(
        CompanionChoice.RAM, "Ram", "Ram",
        "Re:Zero", R.drawable.companion_ram,
        R.drawable.companion_ram_happy,
        R.drawable.companion_ram_shy,
        R.drawable.companion_ram_angry,
        R.drawable.companion_ram_pose,
        "Hmph. Welcome, Master",
        poseFocalY = 0.26f
    ),
    CompanionCharacter(
        CompanionChoice.MIKU, "Hatsune Miku", "Miku",
        "Vocaloid", R.drawable.companion_miku,
        R.drawable.companion_miku_happy,
        R.drawable.companion_miku_shy,
        R.drawable.companion_miku_angry,
        R.drawable.companion_miku_pose,
        "Miku Miku ni shite ageru, Master~",
        poseFocalY = 0.18f
    ),
    CompanionCharacter(
        CompanionChoice.TETO, "Kasane Teto", "Teto",
        "UTAU", R.drawable.companion_teto,
        R.drawable.companion_teto_happy,
        R.drawable.companion_teto_shy,
        R.drawable.companion_teto_angry,
        R.drawable.companion_teto_pose,
        "Baguette and beats, Master!",
        poseFocalY = 0.18f
    ),
    CompanionCharacter(
        CompanionChoice.NERU, "Akita Neru", "Neru",
        "Vocaloid", R.drawable.companion_neru,
        R.drawable.companion_neru_happy,
        R.drawable.companion_neru_shy,
        R.drawable.companion_neru_angry,
        R.drawable.companion_neru_pose,
        "Hmph, one song, Master.",
        poseFocalY = 0.18f
    )
)

/** Per-character headphone logo artwork (in-app + launcher alias). */
@DrawableRes
fun logoResFor(character: CompanionCharacter): Int = when (character.choice) {
    CompanionChoice.NEZUKO -> R.drawable.logo_nezuko
    CompanionChoice.MITSURI -> R.drawable.logo_mitsuri
    CompanionChoice.SHINOBU -> R.drawable.logo_shinobu
    CompanionChoice.HINATA -> R.drawable.logo_hinata
    CompanionChoice.MARIN -> R.drawable.logo_marin
    CompanionChoice.ROXY -> R.drawable.logo_roxy
    CompanionChoice.REM -> R.drawable.logo_rem
    CompanionChoice.RAM -> R.drawable.logo_ram
    CompanionChoice.MIKU -> R.drawable.logo_miku
    CompanionChoice.TETO -> R.drawable.logo_teto
    CompanionChoice.NERU -> R.drawable.logo_neru
    CompanionChoice.AUTO -> R.drawable.hibiki_logo
}

/** How long each character stays in Auto mode before rotating. */
private const val AUTO_ROTATE_MINUTES = 5L

/**
 * The character Auto mode shows at [nowMillis]: rotates every
 * [AUTO_ROTATE_MINUTES] minutes, derived from wall-clock time so it
 * is stable across recompositions and differs between app opens,
 * without ever flickering mid-screen.
 */
fun autoCompanion(nowMillis: Long = System.currentTimeMillis()): CompanionCharacter {
    val bucket = nowMillis / (AUTO_ROTATE_MINUTES * 60_000L)
    val index = ((bucket % COMPANION_CHARACTERS.size) +
        COMPANION_CHARACTERS.size).toInt() % COMPANION_CHARACTERS.size
    return COMPANION_CHARACTERS[index]
}

/** Resolves a stored [CompanionChoice] to the character to display. */
fun resolveCompanion(
    choice: CompanionChoice,
    nowMillis: Long = System.currentTimeMillis()
): CompanionCharacter =
    if (choice == CompanionChoice.AUTO) {
        autoCompanion(nowMillis)
    } else {
        COMPANION_CHARACTERS.first { it.choice == choice }
    }

/**
 * The companion to show right now, as Compose state. A pinned
 * character never changes; in Auto mode a light timer wakes at the
 * next rotation boundary so the face crossfades to the next
 * character every few minutes while the screen is visible.
 */
@Composable
fun rememberCurrentCompanion(): CompanionCharacter {
    val context = LocalContext.current
    LaunchedEffect(Unit) { CompanionStore.init(context) }
    val choice by CompanionStore.choice.collectAsState()
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(choice) {
        if (choice != CompanionChoice.AUTO) return@LaunchedEffect
        while (true) {
            val now = System.currentTimeMillis()
            nowMillis = now
            val bucketMs = AUTO_ROTATE_MINUTES * 60_000L
            // Sleep until just past the next rotation boundary.
            delay(bucketMs - (now % bucketMs) + 250L)
        }
    }
    return resolveCompanion(choice, nowMillis)
}

/**
 * Time-of-day expression as Compose state; wakes at the next hour
 * boundary so the face follows the clock while the screen is open.
 */
@Composable
fun rememberTimeExpression(): CompanionExpression {
    var hour by remember {
        androidx.compose.runtime.mutableIntStateOf(
            Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        )
    }
    LaunchedEffect(Unit) {
        while (true) {
            val now = Calendar.getInstance()
            hour = now.get(Calendar.HOUR_OF_DAY)
            val msToNextHour = (60 - now.get(Calendar.MINUTE)) * 60_000L -
                now.get(Calendar.SECOND) * 1_000L -
                now.get(Calendar.MILLISECOND) + 250L
            delay(msToNextHour.coerceAtLeast(1_000L))
        }
    }
    return expressionForHour(hour)
}

/**
 * Circular companion face with a soft ring. With [animated] it
 * gently floats and tilts in a slow loop (used beside the greeting);
 * static elsewhere (selector, drawer, terms, empty states).
 * Character changes crossfade instead of snapping.
 */
@Composable
fun CompanionFace(
    character: CompanionCharacter,
    size: Dp,
    modifier: Modifier = Modifier,
    animated: Boolean = false,
    ringWidth: Dp = 2.dp,
    expression: CompanionExpression? = null,
    onTap: (() -> Unit)? = null,
    /**
     * Settings companion picker only: the picker must show the
     * real faces to choose from even in the Blazify identity.
     * Everywhere else Blazify shows a neutral music avatar -
     * that identity carries no waifu art (0.5.81).
     */
    forceCharacter: Boolean = false
) {
    // Small springy bounce when tapped (greeting face cycles
    // expression). Remembered before the Blazify branch so the
    // composition order never changes between identities.
    val bounce = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    if (!forceCharacter &&
        LocalDesignIdentity.current == DesignIdentity.BLAZIFY
    ) {
        Box(
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .border(
                    width = ringWidth,
                    color = MaterialTheme.colorScheme.primary
                        .copy(alpha = 0.45f),
                    shape = CircleShape
                )
                .then(
                    if (onTap != null) {
                        Modifier.clickable(
                            interactionSource =
                                remember { MutableInteractionSource() },
                            indication = null
                        ) { onTap() }
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = androidx.compose.ui.Alignment.Center
        ) {
            Icon(
                Icons.Filled.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(size * 0.5f)
            )
        }
        return
    }
    // Only the greeting face animates; static faces (selector grid,
    // drawer, terms) run no infinite transition at all. The
    // [animated] flag is fixed per call site, so this branch is stable.
    var floatY = 0f
    var tilt = 0f
    if (animated) {
        val transition = rememberInfiniteTransition(label = "companionFloat")
        val floatAnim by transition.animateFloat(
            initialValue = -3f,
            targetValue = 3f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "companionFloatY"
        )
        val tiltAnim by transition.animateFloat(
            initialValue = -2f,
            targetValue = 2f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "companionTilt"
        )
        floatY = floatAnim
        tilt = tiltAnim
    }

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer { scaleX = bounce.value; scaleY = bounce.value }
            .then(
                if (onTap != null) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        onTap()
                        scope.launch {
                            bounce.snapTo(0.82f)
                            bounce.animateTo(
                                1f,
                                spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                )
                            )
                        }
                    }
                } else {
                    Modifier
                }
            )
            .then(
                if (animated) {
                    Modifier
                        .offset(y = floatY.dp)
                        .graphicsLayer { rotationZ = tilt }
                } else {
                    Modifier
                }
            )
    ) {
        Crossfade(
            targetState = expression?.let { character.faceResFor(it) }
                ?: character.faceRes,
            animationSpec = tween(durationMillis = 600),
            label = "companionCrossfade"
        ) { faceRes ->
            Image(
                painter = painterResource(faceRes),
                contentDescription = character.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
                    .border(
                        width = ringWidth,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                        shape = CircleShape
                    )
            )
        }
    }
}
