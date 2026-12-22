package com.example.canto

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val SCREEN_FADE_OUT_MS = 1500
const val SCREEN_FADE_IN_MS = 500

data class PlayerUiState(
    val story: StoryFolder,
    val currentAudioName: String,
    val currentIndex: Int,
    val audioCount: Int,
    val isPlaying: Boolean,
    val info: PlayerInfo = PlayerInfo.Track,
    /** Ordre de lecture (indices des pistes) et rang de la piste en cours dans cet ordre. */
    val order: List<Int> = emptyList(),
    val orderPosition: Int = 0,
    /** Position dans la piste en cours, en millisecondes (relue par le compteur quand il affiche un temps). */
    val position: () -> Long = { 0L },
    /** Durée de chaque piste en millisecondes (vide tant qu'elles ne sont pas lues, -1 si inconnue). */
    val trackDurationsMs: List<Long> = emptyList()
)

/** Ce qu'affiche le compteur du lecteur ; un appui passe au suivant. */
enum class PlayerInfo { Track, TrackTime, AlbumTime, Remaining }

data class UpdateUiState(
    val currentVersion: String = "",
    val availableVersion: String? = null,
    val isBusy: Boolean = false,
    val message: String = ""
)

data class SettingsUiState(
    val batteryLevel: Int,
    /** Place occupée sur le stockage des histoires, en %, ou -1 si inconnue. */
    val storageUsedPercent: Int,
    val brightness: Float,
    val volume: Int,
    val volumeLimit: Int,
    val screenOffDelaySeconds: Int,
    val normalizeVolume: Boolean,
    val maxVolume: Int,
    val storiesRoots: List<StorageLocator.StoriesRoot>,
    val musicRoots: List<StorageLocator.StoriesRoot>,
    val kiosk: KioskUiState,
    /** Kiosque suspendu quelques minutes (barre et notifications d'Android accessibles). */
    val kioskPaused: Boolean = false,
    val pinEnabled: Boolean,
    val needsAllFilesAccess: Boolean,
    val wifiUrl: String?,
    val bluetooth: BluetoothUiState,
    val wifi: WifiUiState,
    val update: UpdateUiState,
    val info: String,
    val sleepTimerMinutes: Int = AppSettings.DEFAULT_SLEEP_TIMER_MINUTES,
    /** Minutes restantes (0 = attente de la fin de la piste), null si la minuterie ne tourne pas. */
    val sleepMinutesLeft: Int? = null,
    val sleepWaitTrackEnd: Boolean = true,
    val sleepPowerOff: Boolean = false,
    val wifiAutoOff: Boolean = true,
    val bluetoothAutoOff: Boolean = true,
    val musicShuffle: Boolean = false,
    val musicRepeat: Boolean = false
)

interface SettingsActions {
    fun hasPin(): Boolean
    fun isPinEnabled(): Boolean
    fun onTogglePin()
    fun onRemoveDeviceOwner()
    fun onPauseKiosk()
    fun onResumeKiosk()
    fun checkPin(pin: String): Boolean
    fun savePin(pin: String)
    fun onBrightnessChange(value: Float)
    fun onVolumeChange(value: Int)
    fun onVolumeLimitChange(value: Int)
    fun onScreenOffDelayChange(seconds: Int)
    fun onToggleNormalize()
    fun onRescan()
    fun onRequestAllFilesAccess()
    fun onToggleWifi()
    /** Allume ou coupe le Bluetooth. */
    fun onBluetoothToggle()
    fun onBluetoothScan()
    fun onBluetoothConnect(address: String)
    fun onBluetoothDisconnect(address: String)
    fun onOpenBluetoothSettings()
    fun onWifiToggle()
    fun onWifiScan()
    /** [password] null : réseau ouvert ou déjà enregistré. */
    fun onWifiConnect(ssid: String, password: String?)
    fun onCheckUpdate()
    fun onInstallUpdate()
    fun onPowerOff()
    fun onExitApp()
    fun onClose()
    fun onSleepTimerMinutesChange(minutes: Int)
    /** Lance la minuterie (une seule fois), ou l'arrête si elle tourne. */
    fun onToggleSleepTimer()
    fun onToggleSleepWaitTrackEnd()
    fun onToggleSleepPowerOff()
    fun onToggleWifiAutoOff()
    fun onToggleBluetoothAutoOff()
    fun onToggleShuffle()
    fun onToggleRepeat()
}

/** Niveaux de navigation, de gauche à droite. */
enum class NavLevel { Main, Category }

data class NavigationUiState(
    val level: NavLevel,
    val category: Category,
    val stories: List<StoryFolder>,
    val music: List<StoryFolder>,
    val isScanning: Boolean,
    val storiesMessage: String,
    val musicMessage: String,
    /** Histoire ou album chargé dans le lecteur : sa tuile est encadrée. */
    val currentStoryPath: String? = null
)

class NavigationActions(
    val onOpenCategory: (Category) -> Unit,
    val onOpenSettings: () -> Unit,
    val onSelectStory: (StoryFolder) -> Unit,
    /** Glissement vers la gauche : menu principal > rubrique > lecteur (histoire en cours). */
    val onSwipeForward: () -> Unit,
    /** Glissement vers la droite : retour au niveau précédent. */
    val onSwipeBack: () -> Unit
)

/** Actions de la barre du haut. */
class StatusBarActions(
    val onVolumeChange: (Int) -> Unit,
    /** Bouton « lecture en cours » : revenir au lecteur. */
    val onOpenPlayer: () -> Unit,
    val onToggleDarkMode: () -> Unit
)

@Composable
fun CantoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = CantoColors.Amber,
            onPrimary = CantoColors.OnAccent,
            background = CantoColors.Background,
            onBackground = CantoColors.Text,
            surface = CantoColors.Surface,
            onSurface = CantoColors.Text
        ),
        content = content
    )
}

@Composable
fun AppScreen(
    nav: NavigationUiState,
    navActions: NavigationActions,
    status: StatusBarState,
    statusActions: StatusBarActions,
    player: PlayerUiState?,
    settings: SettingsUiState?,
    settingsActions: SettingsActions,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    /** Avance (ms positif) ou recul dans la piste, par appui long sur suivant / précédent. */
    onSeek: (Int) -> Unit,
    /** Appui sur le compteur du lecteur : affichage suivant. */
    onCycleInfo: () -> Unit,
    isScreenDark: Boolean,
    onScreenWake: () -> Unit,
    resumePrompt: ResumePromptUiState? = null,
    /** true = reprendre, false = recommencer, null = fenêtre fermée. */
    onResumeChoice: (Boolean?) -> Unit = {}
) {
    // 0 = menu principal, 1 = rubrique, 2 = lecteur : sert à choisir le sens de l'animation.
    val depth = when {
        player != null -> 2
        nav.level == NavLevel.Category -> 1
        else -> 0
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CantoColors.Background)
            .horizontalSwipe(onSwipeLeft = navActions.onSwipeForward, onSwipeRight = navActions.onSwipeBack)
    ) {
        AnimatedContent(
            targetState = depth,
            transitionSpec = {
                // On avance vers la droite du parcours : le nouvel écran arrive par la droite.
                val forward = targetState > initialState
                (slideInHorizontally(tween(NAV_ANIMATION_MS)) { width -> if (forward) width else -width } togetherWith
                    slideOutHorizontally(tween(NAV_ANIMATION_MS)) { width -> if (forward) -width else width })
            },
            label = "navigation"
        ) { level ->
            when (level) {
                2 -> if (player != null) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        StatusBar(status, statusActions, Modifier.padding(start = 18.dp, end = 16.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            PlayerScreen(
                                state = player,
                                onBack = onBack,
                                onTogglePlayPause = onTogglePlayPause,
                                onPrevious = onPrevious,
                                onNext = onNext,
                                onSeek = onSeek,
                                onCycleInfo = onCycleInfo
                            )
                        }
                    }
                }
                1 -> CategoryScreen(nav, navActions)
                else -> MainMenu(status, statusActions, navActions)
            }
        }
    }

    if (settings != null) {
        SettingsOverlay(state = settings, actions = settingsActions)
    }

    if (resumePrompt != null) {
        ResumePrompt(resumePrompt, onResumeChoice)
    }

    // Écran noir par-dessus tout ; un toucher n'importe où le rallume.
    // Fondu : extinction douce, rallumage plus rapide.
    val darkness by animateFloatAsState(
        targetValue = if (isScreenDark) 1f else 0f,
        animationSpec = tween(durationMillis = if (isScreenDark) SCREEN_FADE_OUT_MS else SCREEN_FADE_IN_MS),
        label = "écran noir"
    )
    if (darkness > 0f) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = darkness))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onScreenWake
                )
        )
    }
}

private const val NAV_ANIMATION_MS = 350

/** Glissement horizontal franc (au moins 80 dp) ; les curseurs gardent leurs propres gestes. */
private fun Modifier.horizontalSwipe(onSwipeLeft: () -> Unit, onSwipeRight: () -> Unit): Modifier =
    pointerInput(Unit) {
        val threshold = 80.dp.toPx()
        var total = 0f
        detectHorizontalDragGestures(
            onDragStart = { total = 0f },
            onDragEnd = {
                when {
                    total < -threshold -> onSwipeLeft()
                    total > threshold -> onSwipeRight()
                }
            },
            onHorizontalDrag = { change, amount ->
                total += amount
                change.consume()
            }
        )
    }

/**
 * Menu principal : une tuile par rubrique, sans barre du haut. Toucher le fond (hors des tuiles)
 * ramène au lecteur si une histoire ou un album est en cours.
 */
@Composable
private fun MainMenu(status: StatusBarState, statusActions: StatusBarActions, actions: NavigationActions) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { if (status.nowPlaying != null) statusActions.onOpenPlayer() }
            ),
        contentAlignment = Alignment.Center
    ) {
        // Deux tuiles centrées, de la taille des tuiles des rubriques (3 par ligne).
        // Les réglages s'ouvrent par un glissement de gauche à droite.
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, top = 16.dp, end = 25.dp, bottom = 16.dp)
        ) {
            val tileWidth = (maxWidth - 44.dp) / 3
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally)
            ) {
                MenuTile("HISTOIRES", MenuGlyph.Stories, CantoColors.Amber, { actions.onOpenCategory(Category.Stories) }, Modifier.width(tileWidth))
                MenuTile("MUSIQUE", MenuGlyph.Music, CantoColors.Teal, { actions.onOpenCategory(Category.Music) }, Modifier.width(tileWidth))
            }
        }
    }
}

private enum class MenuGlyph { Stories, Music }

/** Proportions communes à toutes les tuiles (menu, histoires, albums). */
private const val TILE_ASPECT_RATIO = 0.85f

/** Titre de tuile : toujours la place pour 2 lignes, coupé au-delà. */
@Composable
private fun TileTitle(text: String) {
    val style = MaterialTheme.typography.titleSmall
    val twoLines = with(LocalDensity.current) { (style.lineHeight * 2).toDp() }
    Text(
        text = text,
        color = CantoColors.Text,
        style = style,
        fontWeight = FontWeight.Black,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .height(twoLines + 4.dp)
    )
}

@Composable
private fun MenuTile(label: String, glyph: MenuGlyph, color: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier = modifier.aspectRatio(TILE_ASPECT_RATIO)) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(6.dp, 6.dp)
                .background(CantoColors.Shadow)
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(CantoColors.Surface)
                .border(4.dp, CantoColors.Frame)
                .clickable(onClick = onClick)
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(color),
                contentAlignment = Alignment.Center
            ) {
                MenuIcon(glyph, Modifier.fillMaxSize(0.5f))
            }
            TileTitle(label)
        }
    }
}

@Composable
private fun MenuIcon(glyph: MenuGlyph, modifier: Modifier = Modifier) {
    val color = CantoColors.OnAccent
    Canvas(modifier = modifier.aspectRatio(1f)) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.07f
        when (glyph) {
            MenuGlyph.Stories -> {
                // Livre ouvert.
                drawPath(Path().apply {
                    moveTo(w * 0.5f, h * 0.28f); lineTo(w * 0.08f, h * 0.2f); lineTo(w * 0.08f, h * 0.78f)
                    lineTo(w * 0.5f, h * 0.86f); lineTo(w * 0.92f, h * 0.78f); lineTo(w * 0.92f, h * 0.2f); close()
                }, color, style = Stroke(stroke, join = StrokeJoin.Round))
                drawLine(color, Offset(w * 0.5f, h * 0.28f), Offset(w * 0.5f, h * 0.86f), stroke)
            }
            MenuGlyph.Music -> {
                // Double croche.
                drawCircle(color, w * 0.13f, Offset(w * 0.27f, h * 0.76f))
                drawCircle(color, w * 0.13f, Offset(w * 0.73f, h * 0.66f))
                drawLine(color, Offset(w * 0.37f, h * 0.76f), Offset(w * 0.37f, h * 0.22f), stroke)
                drawLine(color, Offset(w * 0.83f, h * 0.66f), Offset(w * 0.83f, h * 0.12f), stroke)
                drawPath(Path().apply {
                    moveTo(w * 0.37f - stroke / 2, h * 0.22f); lineTo(w * 0.83f + stroke / 2, h * 0.12f)
                    lineTo(w * 0.83f + stroke / 2, h * 0.24f); lineTo(w * 0.37f - stroke / 2, h * 0.34f); close()
                }, color)
            }
        }
    }
}

/** Rubrique : une tuile par histoire ou album, sans barre du haut ; retour au menu par glissement. */
@Composable
private fun CategoryScreen(nav: NavigationUiState, actions: NavigationActions) {
    val items = if (nav.category == Category.Music) nav.music else nav.stories
    val message = if (nav.category == Category.Music) nav.musicMessage else nav.storiesMessage

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        // Marge en bas et à droite pour que l'ombre des tuiles ne touche pas le bord.
        contentPadding = PaddingValues(start = 18.dp, top = 18.dp, end = 25.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
        horizontalArrangement = Arrangement.spacedBy(22.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        if (items.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                if (nav.isScanning) {
                    Box(modifier = Modifier.fillMaxWidth().aspectRatio(1.7f), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = CantoColors.Amber)
                    }
                } else {
                    Text(
                        message.ifBlank { "Rien ici pour l'instant." },
                        color = CantoColors.Text,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }
        }
        items(items, key = { it.path }) { story ->
            StoryTile(story = story, isCurrent = story.path == nav.currentStoryPath, onClick = { actions.onSelectStory(story) })
        }
    }
}

@Composable
private fun StoryTile(story: StoryFolder, isCurrent: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(TILE_ASPECT_RATIO)
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(6.dp, 6.dp)
                .background(CantoColors.Shadow)
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(CantoColors.Surface)
                .border(4.dp, if (isCurrent) CantoColors.Amber else CantoColors.Frame)
                .clickable(onClick = onClick)
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StoryCover(
                path = story.coverPath,
                version = story.coverVersion,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
            TileTitle(story.displayTitle().uppercase())
        }
    }
}

@Composable
private fun PlayerScreen(
    state: PlayerUiState,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Int) -> Unit,
    onCycleInfo: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 16.dp, top = 8.dp, end = 23.dp, bottom = 23.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        BrutalFrame(
            color = CantoColors.Surface,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Pochette carrée qui s'adapte à la hauteur disponible.
                    StoryCover(
                        path = state.story.coverPath,
                        version = state.story.coverVersion,
                        modifier = Modifier
                            .fillMaxHeight()
                            .aspectRatio(1f)
                            .border(2.dp, CantoColors.Frame)
                    )
                    // La bande du bas reste libre pour le compteur.
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(bottom = 52.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Text(
                            state.story.displayTitle().uppercase(),
                            color = CantoColors.Amber,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Black,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            state.currentAudioName,
                            color = CantoColors.Text,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                PlayerCounter(
                    state = state,
                    onClick = onCycleInfo,
                    modifier = Modifier.align(Alignment.BottomEnd)
                )
            }
        }

        // Grandes icônes dessinées, lisibles par un enfant.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BrutalHoldButton(CantoColors.Teal, onPrevious, { onSeek(-SEEK_STEP_MS) }, Modifier.weight(1f)) { PlayerIcon(PlayerGlyph.Previous) }
            BrutalIconButton(CantoColors.Ember, onTogglePlayPause, Modifier.weight(1f)) {
                PlayerIcon(if (state.isPlaying) PlayerGlyph.Pause else PlayerGlyph.Play)
            }
            BrutalHoldButton(CantoColors.Teal, onNext, { onSeek(SEEK_STEP_MS) }, Modifier.weight(1f)) { PlayerIcon(PlayerGlyph.Next) }
            BrutalIconButton(CantoColors.Amber, onBack, Modifier.weight(1f)) { PlayerIcon(PlayerGlyph.Home) }
        }
    }
}

/**
 * Compteur en bas à droite du lecteur. Un appui fait défiler : numéro de piste,
 * temps de la piste, temps de tout l'album.
 */
@Composable
private fun PlayerCounter(state: PlayerUiState, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val durations = state.trackDurationsMs
    val order = state.order.takeIf { it.size == state.audioCount } ?: (0 until state.audioCount).toList()
    val known = durations.size == state.audioCount && durations.all { it >= 0 }
    // Position relue deux fois par seconde, seulement quand un temps est affiché.
    val readPosition by rememberUpdatedState(state.position)
    var positionMs by remember { mutableStateOf(state.position()) }
    if (state.info != PlayerInfo.Track) {
        LaunchedEffect(state.info, state.currentIndex) {
            while (true) {
                positionMs = readPosition()
                delay(POSITION_REFRESH_MS)
            }
        }
    }
    val (caption, value) = when (state.info) {
        PlayerInfo.Track -> "PISTE" to "${state.orderPosition + 1} / ${state.audioCount}"
        PlayerInfo.TrackTime -> {
            val total = durations.getOrNull(state.currentIndex) ?: -1L
            "CETTE PISTE" to "${formatDuration(positionMs)} / ${formatDuration(total)}"
        }
        PlayerInfo.AlbumTime -> {
            val elapsed = if (known) order.take(state.orderPosition).sumOf { durations[it] } + positionMs else -1L
            "EN TOUT" to "${formatDuration(elapsed)} / ${formatDuration(if (known) durations.sum() else -1L)}"
        }
        PlayerInfo.Remaining -> {
            // Temps restant jusqu'à la fin de l'histoire ou de l'album.
            val left = if (known) order.drop(state.orderPosition).sumOf { durations[it] } - positionMs else -1L
            "IL RESTE" to formatDuration(if (known) left.coerceAtLeast(0) else -1L)
        }
    }
    Column(
        horizontalAlignment = Alignment.End,
        modifier = modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            // Zone de toucher plus grande que le texte.
            .padding(start = 16.dp, top = 12.dp)
    ) {
        Text(
            caption,
            color = CantoColors.Text.copy(alpha = 0.6f),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            value,
            color = CantoColors.Text,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Black
        )
    }
}

private const val POSITION_REFRESH_MS = 500L

/** 75 000 ms -> "1:15", 3 723 000 ms -> "1:02:03" ; durée inconnue -> "--:--". */
private fun formatDuration(ms: Long): String {
    if (ms < 0) return "--:--"
    val totalSeconds = ms / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
}

private enum class PlayerGlyph { Previous, Play, Pause, Next, Home }

@Composable
private fun PlayerIcon(glyph: PlayerGlyph) {
    Canvas(modifier = Modifier.size(40.dp)) {
        val color = CantoColors.OnAccent
        val w = size.width
        val h = size.height
        when (glyph) {
            PlayerGlyph.Previous -> drawPath(Path().apply {
                moveTo(w * 0.18f, h * 0.5f); lineTo(w * 0.78f, h * 0.15f); lineTo(w * 0.78f, h * 0.85f); close()
            }, color)
            PlayerGlyph.Play, PlayerGlyph.Next -> drawPath(Path().apply {
                moveTo(w * 0.82f, h * 0.5f); lineTo(w * 0.22f, h * 0.15f); lineTo(w * 0.22f, h * 0.85f); close()
            }, color)
            PlayerGlyph.Pause -> {
                drawRect(color, Offset(w * 0.22f, h * 0.15f), Size(w * 0.2f, h * 0.7f))
                drawRect(color, Offset(w * 0.58f, h * 0.15f), Size(w * 0.2f, h * 0.7f))
            }
            PlayerGlyph.Home -> drawPath(Path().apply {
                moveTo(w * 0.5f, h * 0.14f); lineTo(w * 0.84f, h * 0.48f); lineTo(w * 0.84f, h * 0.86f)
                lineTo(w * 0.16f, h * 0.86f); lineTo(w * 0.16f, h * 0.48f); close()
            }, color, style = Stroke(w * 0.11f, join = StrokeJoin.Round))
        }
    }
}

@Composable
fun StoryCover(path: String?, modifier: Modifier = Modifier, version: Long = 0L) {
    // Décodée hors du fil d'affichage, réduite et gardée en mémoire : le défilement ne saccade plus.
    // La clé contient la version : une pochette remplacée au même chemin est relue.
    val key = path?.let { "$it|$version" }
    val bitmap by produceState(initialValue = key?.let(CoverCache::get), key) {
        value = key?.let(CoverCache::get)
        if (value == null && path != null && key != null) value = withContext(Dispatchers.IO) { CoverCache.load(path, key) }
    }

    val image = bitmap
    if (image != null) {
        Image(
            bitmap = image,
            contentDescription = "Image de l’histoire",
            modifier = modifier,
            contentScale = ContentScale.Crop,
            colorFilter = CantoColors.CoverDuotone?.let { (dark, light) -> duotone(dark, light) }
        )
    } else {
        Surface(modifier = modifier, color = CantoColors.Secondary) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("♪", color = CantoColors.Text, style = MaterialTheme.typography.displayMedium)
            }
        }
    }
}

/** Pochettes réduites (au plus [MAX_SIZE] px) et gardées en mémoire pour un défilement fluide. */
private object CoverCache {
    private const val MAX_SIZE = 480
    private val cache = object : LruCache<String, ImageBitmap>(32 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 2
    }

    fun get(path: String): ImageBitmap? = cache.get(path)

    fun load(path: String, key: String = path): ImageBitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIZE) sample *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeFile(path, options)?.asImageBitmap()?.also { cache.put(key, it) }
    }.getOrNull()
}

/**
 * Bichromie : la luminosité de chaque pixel est projetée entre deux couleurs
 * (ombres = [dark], lumières = [light]). Aucun fichier à préparer : l'effet est calculé à l'affichage.
 */
private fun duotone(dark: Color, light: Color): ColorFilter {
    fun row(d: Float, l: Float): FloatArray {
        val k = l - d
        return floatArrayOf(0.299f * k, 0.587f * k, 0.114f * k, 0f, d * 255f)
    }
    return ColorFilter.colorMatrix(
        ColorMatrix(
            row(dark.red, light.red) + row(dark.green, light.green) + row(dark.blue, light.blue) +
                floatArrayOf(0f, 0f, 0f, 1f, 0f)
        )
    )
}

/** Histoire commencée : titre et place mémorisée ("Piste 3 · 12:34"). */
data class ResumePromptUiState(val title: String, val detail: String)

/** Fenêtre « Reprendre / Recommencer » ; toucher à côté la ferme sans rien lancer. */
@Composable
private fun ResumePrompt(state: ResumePromptUiState, onChoice: (Boolean?) -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.75f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { onChoice(null) }
            ),
        contentAlignment = Alignment.Center
    ) {
        BrutalFrame(
            color = CantoColors.Surface,
            modifier = Modifier
                .padding(12.dp)
                .widthIn(max = 520.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            state.title,
                            color = CantoColors.Text,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(state.detail, color = CantoColors.Amber, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    CloseButton { onChoice(null) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    BrutalButton("▶ REPRENDRE", CantoColors.Teal, { onChoice(true) }, Modifier.weight(1f))
                    BrutalButton("⟲ RECOMMENCER", CantoColors.Secondary, { onChoice(false) }, Modifier.weight(1f), CantoColors.Text)
                }
            }
        }
    }
}

private enum class PinStage { Create, Confirm, Enter }

/**
 * Réglages sur une seule page. Les options publiques marchent tout de suite ; les options parent sont
 * cachées : le bouton « CODE PARENT » demande le code, qui les affiche jusqu'à la fermeture.
 */
@Composable
private fun SettingsOverlay(state: SettingsUiState, actions: SettingsActions) {
    var unlocked by remember { mutableStateOf(!actions.isPinEnabled()) }
    // null : la liste des réglages ; sinon le clavier du code.
    var stage by remember { mutableStateOf<PinStage?>(null) }
    var firstPin by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf("") }
    val requestUnlock = {
        pinError = ""
        stage = if (actions.hasPin()) PinStage.Enter else PinStage.Create
    }
    val closePad = {
        pinError = ""
        stage = null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.75f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = actions::onClose
            ),
        contentAlignment = Alignment.Center
    ) {
        BrutalFrame(
            color = CantoColors.Surface,
            modifier = Modifier
                .padding(12.dp)
                // Clavier du code : panneau étroit ; réglages : large.
                .widthIn(max = if (stage == null) 680.dp else 360.dp)
                // Empêche un clic dans le panneau de fermer les réglages.
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            when (stage) {
                PinStage.Create -> PinPad(
                    title = "Nouveau code parent",
                    error = pinError,
                    onClose = closePad,
                    onComplete = { pin ->
                        firstPin = pin
                        pinError = ""
                        stage = PinStage.Confirm
                    }
                )

                PinStage.Confirm -> PinPad(
                    title = "Confirme le code",
                    error = pinError,
                    onClose = closePad,
                    onComplete = { pin ->
                        if (pin == firstPin) {
                            actions.savePin(pin)
                            pinError = ""
                            unlocked = true
                            stage = null
                        } else {
                            pinError = "Les codes ne correspondent pas"
                            stage = PinStage.Create
                        }
                    }
                )

                PinStage.Enter -> PinPad(
                    title = "Code parent",
                    error = pinError,
                    onClose = closePad,
                    onComplete = { pin ->
                        if (actions.checkPin(pin)) {
                            pinError = ""
                            unlocked = true
                            stage = null
                        } else {
                            pinError = "Code incorrect"
                        }
                    }
                )

                null -> SettingsContent(
                    state = state,
                    actions = actions,
                    unlocked = unlocked,
                    onUnlock = requestUnlock,
                    onChangePin = {
                        pinError = ""
                        stage = PinStage.Create
                    }
                )
            }
        }
    }
}

/** Clavier 3 colonnes × 4 lignes ; la touche d'effacement occupe deux cases. */
@Composable
private fun PinPad(
    title: String,
    error: String,
    onClose: () -> Unit,
    onComplete: (String) -> Unit
) {
    var pin by remember(title) { mutableStateOf("") }

    fun press(digit: Char) {
        if (pin.length >= AppSettings.PIN_LENGTH) return
        pin += digit
        if (pin.length == AppSettings.PIN_LENGTH) {
            val entered = pin
            pin = ""
            onComplete(entered)
        }
    }

    Column(
        modifier = Modifier.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = CantoColors.Text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
                Text(
                    error.ifEmpty { "●".repeat(pin.length) + "○".repeat(AppSettings.PIN_LENGTH - pin.length) },
                    color = if (error.isNotEmpty() && pin.isEmpty()) CantoColors.Warning else CantoColors.Amber,
                    style = if (error.isNotEmpty() && pin.isEmpty()) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
            CloseButton(onClose)
        }
        listOf("123", "456", "789").forEach { digits ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                digits.forEach { digit ->
                    BrutalButton(digit.toString(), CantoColors.Secondary, { press(digit) }, Modifier.weight(1f), CantoColors.Text, compact = true)
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BrutalButton("0", CantoColors.Secondary, { press('0') }, Modifier.weight(1f), CantoColors.Text, compact = true)
            BrutalButton("⌫", CantoColors.Ember, { pin = pin.dropLast(1) }, Modifier.weight(2f), compact = true)
        }
    }
}

/**
 * Une seule page, par sections. Publiques : minuterie, musique, Wi-Fi marche/arrêt, Bluetooth et enceintes,
 * mise à jour, éteindre. Le reste n'est affiché qu'une fois le code saisi (bouton « CODE PARENT » en haut).
 */
@Composable
private fun SettingsContent(
    state: SettingsUiState,
    actions: SettingsActions,
    unlocked: Boolean,
    onUnlock: () -> Unit,
    onChangePin: () -> Unit
) {
    // En-tête fixe (batterie, cadenas, fermer) ; seule la liste en dessous défile.
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Batterie ${if (state.batteryLevel >= 0) "${state.batteryLevel}%" else "?"} · " +
                    "Stockage ${if (state.storageUsedPercent >= 0) "${state.storageUsedPercent}%" else "?"} · " +
                    "version ${state.update.currentVersion}",
                color = CantoColors.Text,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (!unlocked) {
                // Cadenas : demande le code parent et affiche les options cachées.
                BrutalButton("🔒", CantoColors.Secondary, onUnlock, Modifier.width(64.dp), CantoColors.Text, compact = true)
            }
            CloseButton(actions::onClose)
        }
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {

            if (state.info.isNotEmpty()) {
                Text(state.info, color = CantoColors.Warning, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }

            SectionTitle("LECTURE ET MINUTERIE")
            PlaybackSettings(state, actions)

            if (unlocked) {
                SectionTitle("SON ET ÉCRAN")
                SoundScreenSettings(state, actions)
            }

            SectionTitle("WI-FI ET TRANSFERT")
            WifiToggle(state, actions)
            if (unlocked) WifiSettings(state, actions)

            SectionTitle("ENCEINTE")
            BluetoothSection(state.bluetooth, state.bluetoothAutoOff, actions)
            if (unlocked && state.bluetooth.isAvailable && state.bluetooth.isEnabled) BluetoothPairing(actions)

            SectionTitle("MISE À JOUR")
            UpdateSettings(state.update, actions)

            if (unlocked) {
                SectionTitle("DOSSIERS")
                FolderSettings(state, actions)

                SectionTitle("CODE ET KIOSQUE")
                CodeKioskSettings(state, actions, onChangePin)
            }

            SectionTitle("TÉLÉPHONE")
            RightButton("ÉTEINDRE", CantoColors.Ember, actions::onPowerOff)
            if (unlocked) {
                BrutalButton("QUITTER VERS ANDROID", CantoColors.Secondary, actions::onExitApp, Modifier.fillMaxWidth(), CantoColors.Text, compact = true)
            }
        }
    }
}

/** Titre de section, avec un trait au-dessus pour séparer les blocs de la liste. */
@Composable
private fun SectionTitle(text: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(CantoColors.Text.copy(alpha = 0.25f))
        )
        Text(text, color = CantoColors.Amber, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Black, maxLines = 1)
    }
}

/** "12 MIN", ou "FIN DE PISTE" quand la minuterie attend la fin de la piste en cours. */
private fun sleepLeftLabel(minutes: Int): String = if (minutes <= 0) "FIN DE PISTE" else "$minutes MIN"

/** Minuterie de veille (lancée pour une seule fois) et options de la musique. */
@Composable
private fun PlaybackSettings(state: SettingsUiState, actions: SettingsActions) {
    val choices = AppSettings.SLEEP_TIMER_CHOICES
    val choiceIndex = choices.indexOf(state.sleepTimerMinutes).coerceAtLeast(0)
    val running = state.sleepMinutesLeft != null
    SettingSlider(
        label = "MINUTERIE : ARRÊT APRÈS ${choices[choiceIndex]} MIN",
        value = choiceIndex.toFloat(),
        onValueChange = { actions.onSleepTimerMinutesChange(choices[Math.round(it).coerceIn(0, choices.lastIndex)]) },
        range = 0f..choices.lastIndex.toFloat(),
        steps = (choices.size - 2).coerceAtLeast(0)
    )
    CheckRow(
        if (running) "Minuterie lancée (reste ${sleepLeftLabel(state.sleepMinutesLeft ?: 0).lowercase()})" else "Lancer la minuterie",
        running,
        actions::onToggleSleepTimer
    )
    CheckRow("Finir la piste avant l'arrêt", state.sleepWaitTrackEnd, actions::onToggleSleepWaitTrackEnd)
    CheckRow("Éteindre le téléphone à la fin", state.sleepPowerOff, actions::onToggleSleepPowerOff)
    SectionTitle("MUSIQUE")
    CheckRow("Aléatoire", state.musicShuffle, actions::onToggleShuffle)
    CheckRow("Répéter l'album", state.musicRepeat, actions::onToggleRepeat)
}

/** Ligne d'option à cocher : toute la ligne est touchable. */
@Composable
private fun CheckRow(label: String, checked: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .background(if (checked) CantoColors.Teal else CantoColors.Background)
                .border(3.dp, if (checked) CantoColors.Teal else CantoColors.Text),
            contentAlignment = Alignment.Center
        ) {
            if (checked) {
                Text("✓", color = CantoColors.OnAccent, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
            }
        }
        Text(label, color = CantoColors.Text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun SoundScreenSettings(state: SettingsUiState, actions: SettingsActions) {
    SettingSlider(
        label = "VOLUME MAX ${state.volumeLimit}/${state.maxVolume}",
        value = state.volumeLimit.toFloat(),
        onValueChange = { actions.onVolumeLimitChange(Math.round(it)) },
        range = 1f..state.maxVolume.coerceAtLeast(2).toFloat(),
        steps = (state.maxVolume - 2).coerceAtLeast(0)
    )
    SettingSlider(
        label = "LUMINOSITÉ ${(state.brightness * 100).toInt()}%",
        value = state.brightness,
        onValueChange = actions::onBrightnessChange,
        range = AppSettings.MIN_BRIGHTNESS..AppSettings.MAX_BRIGHTNESS
    )
    val delays = AppSettings.SCREEN_OFF_DELAYS
    val delayIndex = delays.indexOf(state.screenOffDelaySeconds).coerceAtLeast(0)
    SettingSlider(
        label = "ÉCRAN NOIR APRÈS ${formatDelay(delays[delayIndex])}",
        value = delayIndex.toFloat(),
        onValueChange = { actions.onScreenOffDelayChange(delays[Math.round(it).coerceIn(0, delays.lastIndex)]) },
        range = 0f..delays.lastIndex.toFloat(),
        steps = (delays.size - 2).coerceAtLeast(0)
    )
    if (VolumeNormalizer.isAvailable) {
        CheckRow("Normaliser le volume", state.normalizeVolume, actions::onToggleNormalize)
    }
}

/** Wi-Fi marche / arrêt : accessible sans code. */
@Composable
private fun WifiToggle(state: SettingsUiState, actions: SettingsActions) {
    CheckRow("Wi-Fi", state.wifi.enabled, actions::onWifiToggle)
}

/** Wi-Fi (parent) : coupure automatique, choix du réseau (mot de passe si besoin), transfert. */
@Composable
private fun WifiSettings(state: SettingsUiState, actions: SettingsActions) {
    val wifi = state.wifi
    var passwordFor by remember { mutableStateOf<String?>(null) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    // Saisie du mot de passe seule en haut de la page : le clavier cache le bas de l'écran.
    val target = passwordFor
    if (target != null) {
        SettingsText("Mot de passe du réseau « $target » :")
        BasicTextField(
            value = password,
            onValueChange = { password = it },
            singleLine = true,
            textStyle = MaterialTheme.typography.titleMedium.copy(color = CantoColors.Text),
            cursorBrush = SolidColor(CantoColors.Amber),
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier
                .fillMaxWidth()
                .background(CantoColors.Background)
                .border(3.dp, CantoColors.Amber)
                .padding(12.dp)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            BrutalButton("ANNULER", CantoColors.Secondary, { passwordFor = null }, Modifier.weight(1f), CantoColors.Text, compact = true)
            BrutalButton(
                if (showPassword) "MASQUER" else "AFFICHER",
                CantoColors.Secondary,
                { showPassword = !showPassword },
                Modifier.weight(1f),
                CantoColors.Text,
                compact = true
            )
            BrutalButton(
                "SE CONNECTER",
                if (password.length >= 8) CantoColors.Teal else CantoColors.Secondary,
                {
                    if (password.length >= 8) {
                        actions.onWifiConnect(target, password)
                        passwordFor = null
                    }
                },
                Modifier.weight(1f),
                compact = true
            )
        }
        return
    }

    CheckRow("Couper le Wi-Fi après ${AppSettings.WIFI_AUTO_OFF_MINUTES} min", state.wifiAutoOff, actions::onToggleWifiAutoOff)

    if (!wifi.enabled) return

    BrutalButton(
        if (wifi.scanning) "RECHERCHE…" else "RECHERCHER UN RÉSEAU",
        CantoColors.Teal,
        actions::onWifiScan,
        Modifier.fillMaxWidth(),
        compact = true
    )
    if (wifi.networks.isEmpty()) {
        SettingsText(if (wifi.scanning) "Recherche des réseaux…" else "Aucun réseau dans la liste : appuie sur Rechercher.")
    }
    wifi.networks.take(MAX_WIFI_NETWORKS).forEach { network ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(network.ssid, color = CantoColors.Text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "Signal ${"▮".repeat(network.level.coerceAtLeast(1))}${"▯".repeat(4 - network.level.coerceAtLeast(1))} · " +
                        when {
                            network.connected -> "connecté"
                            network.saved -> "enregistré"
                            network.secured -> "protégé"
                            else -> "ouvert"
                        },
                    color = if (network.connected) CantoColors.Moss else CantoColors.Text.copy(alpha = 0.6f),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            if (network.connected) {
                BrutalButton("CONNECTÉ", CantoColors.Secondary, {}, Modifier.width(170.dp), CantoColors.Text, compact = true)
            } else {
                BrutalButton(
                    "CONNECTER",
                    CantoColors.Teal,
                    {
                        if (network.secured && !network.saved) {
                            password = ""
                            showPassword = false
                            passwordFor = network.ssid
                        } else {
                            actions.onWifiConnect(network.ssid, null)
                        }
                    },
                    Modifier.width(170.dp),
                    compact = true
                )
            }
        }
    }

    SettingsLabel("TRANSFERT")
    if (state.wifiUrl != null) {
        SettingsText("Sur un ordinateur ou un téléphone du même Wi-Fi, ouvre :")
        Text(state.wifiUrl, color = CantoColors.Amber, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
    } else {
        SettingsText("Ajoute, télécharge ou supprime des histoires et des albums depuis un navigateur sur le même Wi-Fi.")
    }
    BrutalButton(
        if (state.wifiUrl != null) "ARRÊTER LE TRANSFERT" else "DÉMARRER LE TRANSFERT",
        if (state.wifiUrl != null) CantoColors.Ember else CantoColors.Teal,
        actions::onToggleWifi,
        Modifier.fillMaxWidth(),
        compact = true
    )
}

private const val MAX_WIFI_NETWORKS = 12

@Composable
private fun UpdateSettings(update: UpdateUiState, actions: SettingsActions) {
    SettingsText(
        if (update.availableVersion != null) "Version ${update.currentVersion} installée, ${update.availableVersion} disponible."
        else "Version ${update.currentVersion} installée."
    )
    if (update.message.isNotEmpty()) SettingsText(update.message)
    RightButton(
        when {
            update.isBusy -> "TÉLÉCHARGEMENT…"
            update.availableVersion != null -> "INSTALLER ${update.availableVersion}"
            else -> "RECHERCHER UNE MISE À JOUR"
        },
        if (update.availableVersion != null) CantoColors.Amber else CantoColors.Teal,
        {
            when {
                update.isBusy -> Unit
                update.availableVersion != null -> actions.onInstallUpdate()
                else -> actions.onCheckUpdate()
            }
        }
    )
}

/** Petit bouton aligné à droite : un tiers de la largeur, élargi si le texte ne tient pas sur une ligne. */
@Composable
private fun RightButton(text: String, color: Color, onClick: () -> Unit) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        BrutalButton(text, color, onClick, Modifier.widthIn(min = maxWidth / 3).width(IntrinsicSize.Max), compact = true)
    }
}

@Composable
private fun FolderSettings(state: SettingsUiState, actions: SettingsActions) {
    if (state.storiesRoots.isEmpty() && state.musicRoots.isEmpty()) {
        SettingsText("Aucun dossier Histoires ni Musique trouvé.")
    }
    (state.storiesRoots + state.musicRoots).forEach { root ->
        SettingsText("${if (root.isRemovable) "Carte SD" else "Interne"} : ${root.dir.absolutePath}")
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        if (state.needsAllFilesAccess) {
            BrutalButton("AUTORISER L'ACCÈS", CantoColors.Amber, actions::onRequestAllFilesAccess, Modifier.weight(1f), compact = true)
        }
        BrutalButton("RECHERCHER", CantoColors.Teal, actions::onRescan, Modifier.weight(1f), compact = true)
    }
}

@Composable
private fun CodeKioskSettings(state: SettingsUiState, actions: SettingsActions, onChangePin: () -> Unit) {
    var confirmRemoveOwner by remember { mutableStateOf(false) }
    CheckRow(
        "Code parent",
        state.pinEnabled,
        {
            actions.onTogglePin()
            if (!state.pinEnabled && !actions.hasPin()) onChangePin()
        }
    )
    BrutalButton("CHANGER LE CODE", CantoColors.Secondary, onChangePin, Modifier.fillMaxWidth(), CantoColors.Text, compact = true)
    SettingsLabel("KIOSQUE")
    SettingsText(
        when {
            !state.kiosk.isOwner -> "Simple. Propriétaire : ${Kiosk.ADB_ENABLE}"
            state.kiosk.keyguardDisabled -> "Propriétaire, sans verrouillage Android."
            else -> "Propriétaire (un code Android empêche de retirer le verrouillage)."
        }
    )
    KioskPauseButton(state, actions)
    if (state.kiosk.isOwner) {
        BrutalButton(
            if (confirmRemoveOwner) "CONFIRMER : RETIRER LE KIOSQUE ?" else "RETIRER KIOSQUE",
            CantoColors.Ember,
            {
                if (confirmRemoveOwner) actions.onRemoveDeviceOwner()
                confirmRemoveOwner = !confirmRemoveOwner
            },
            Modifier.fillMaxWidth(),
            compact = true
        )
    }
}

/** Pause du kiosque (5 min) ou reprise immédiate. */
@Composable
private fun KioskPauseButton(state: SettingsUiState, actions: SettingsActions) {
    BrutalButton(
        if (state.kioskPaused) "KIOSQUE EN PAUSE : REPRENDRE" else "PAUSE DU KIOSQUE (5 MIN)",
        if (state.kioskPaused) CantoColors.Amber else CantoColors.Secondary,
        if (state.kioskPaused) actions::onResumeKiosk else actions::onPauseKiosk,
        Modifier.fillMaxWidth(),
        if (state.kioskPaused) CantoColors.OnAccent else CantoColors.Text,
        compact = true
    )
}

@Composable
private fun SettingSlider(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SettingsLabel(label)
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = CantoColors.Amber,
                activeTrackColor = CantoColors.Amber,
                inactiveTrackColor = CantoColors.Secondary,
                activeTickColor = CantoColors.OnAccent,
                inactiveTickColor = CantoColors.Text.copy(alpha = 0.4f)
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun BluetoothSection(state: BluetoothUiState, autoOff: Boolean, actions: SettingsActions) {
    if (state.isAvailable) {
        CheckRow("Couper le Bluetooth après ${AppSettings.BLUETOOTH_AUTO_OFF_MINUTES} min sans enceinte ni lecture", autoOff, actions::onToggleBluetoothAutoOff)
    }
    when {
        !state.isAvailable -> SettingsText("Bluetooth non disponible sur cet appareil.")
        !state.isEnabled -> {
            CheckRow("Bluetooth", false, actions::onBluetoothToggle)
        }
        else -> {
            CheckRow("Bluetooth", true, actions::onBluetoothToggle)
            if (state.speakers.isEmpty()) {
                SettingsText("Aucune enceinte. Mets l'enceinte en mode appairage puis appuie sur Rechercher.")
            }
            state.speakers.forEach { speaker ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(speaker.name, color = CantoColors.Text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            when {
                                speaker.isConnected -> "Connectée"
                                speaker.isBonded -> "Appairée"
                                else -> "Nouvelle"
                            },
                            color = if (speaker.isConnected) CantoColors.Moss else CantoColors.Text.copy(alpha = 0.6f),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    if (speaker.isConnected) {
                        BrutalButton("DÉCONNECTER", CantoColors.Secondary, { actions.onBluetoothDisconnect(speaker.address) }, Modifier.width(170.dp), CantoColors.Text, compact = true)
                    } else {
                        BrutalButton(
                            if (speaker.isBonded) "CONNECTER" else "APPAIRER",
                            CantoColors.Teal,
                            { actions.onBluetoothConnect(speaker.address) },
                            Modifier.width(170.dp),
                            compact = true
                        )
                    }
                }
            }
            BrutalButton(
                if (state.isScanning) "RECHERCHE…" else "RECHERCHER UNE ENCEINTE",
                CantoColors.Teal,
                actions::onBluetoothScan,
                Modifier.fillMaxWidth(),
                compact = true
            )
        }
    }
}

/** Association par les réglages d'Android (parent) : sort du kiosque pendant 5 min. */
@Composable
private fun BluetoothPairing(actions: SettingsActions) {
    BrutalButton("ASSOCIER (ANDROID)", CantoColors.Secondary, actions::onOpenBluetoothSettings, Modifier.fillMaxWidth(), CantoColors.Text, compact = true)
    // En mode kiosque, Android ne peut pas afficher la fenêtre du code d'association.
    SettingsText(
        "Voiture, téléphone ou appareil à code : « Associer (Android) » met le kiosque en pause 5 min. " +
            "Lancer l'association depuis l'autre appareil, puis valider le code dans la fenêtre ou la notification d'Android " +
            "(glisser depuis le haut de l'écran)."
    )
}

private fun formatDelay(seconds: Int): String = if (seconds < 60) "$seconds S" else "${seconds / 60} MIN"

@Composable
private fun SettingsLabel(text: String) {
    Text(text, color = CantoColors.Text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Black, maxLines = 1)
}

@Composable
private fun SettingsText(text: String) {
    Text(text, color = CantoColors.Text, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun CloseButton(onClose: () -> Unit) {
    Text(
        text = "×",
        color = CantoColors.Text,
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Black,
        modifier = Modifier
            .clickable(onClick = onClose)
            .padding(horizontal = 12.dp)
    )
}

@Composable
internal fun BrutalFrame(
    color: Color,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(7.dp, 7.dp)
                .background(CantoColors.Shadow)
        )
        Column(
            modifier = Modifier
                .background(color)
                .border(4.dp, CantoColors.Frame),
            content = content
        )
    }
}

@Composable
internal fun BrutalButton(
    text: String,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    textColor: Color = CantoColors.OnAccent,
    compact: Boolean = false
) {
    BrutalButtonFrame(color, onClick, modifier, if (compact) 10.dp else 14.dp, fillHeight = false) {
        Text(
            text,
            color = textColor,
            fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Bouton du lecteur : toucher = action ([onClick]), appui long = [onHold] répété tant que le doigt
 * reste posé (avance ou recul rapide dans la piste).
 */
@Composable
private fun BrutalHoldButton(
    color: Color,
    onClick: () -> Unit,
    onHold: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit
) {
    val scope = rememberCoroutineScope()
    var pressed by remember { mutableStateOf(false) }
    // Actions à jour sans relancer la détection du geste (un appui long en cours serait interrompu).
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnHold by rememberUpdatedState(onHold)
    Box(modifier = modifier.fillMaxHeight()) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(5.dp, 5.dp)
                .background(CantoColors.Shadow)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (pressed) lerp(color, CantoColors.Shadow, 0.25f) else color)
                .border(3.dp, CantoColors.Shadow)
                .pointerInput(Unit) {
                    detectTapGestures(onPress = {
                        pressed = true
                        var held = false
                        val repeat = scope.launch {
                            delay(HOLD_DELAY_MS)
                            held = true
                            while (true) {
                                currentOnHold()
                                delay(HOLD_REPEAT_MS)
                            }
                        }
                        val released = tryAwaitRelease()
                        repeat.cancel()
                        pressed = false
                        if (released && !held) currentOnClick()
                    })
                },
            contentAlignment = Alignment.Center
        ) {
            icon()
        }
    }
}

/** Appui long sur précédent / suivant : 5 s de piste toutes les 200 ms. */
private const val SEEK_STEP_MS = 5000
private const val HOLD_DELAY_MS = 450L
private const val HOLD_REPEAT_MS = 200L

@Composable
private fun BrutalIconButton(
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit
) {
    BrutalButtonFrame(color, onClick, modifier.fillMaxHeight(), 4.dp, fillHeight = true) { icon() }
}

@Composable
private fun BrutalButtonFrame(
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier,
    verticalPadding: Dp,
    fillHeight: Boolean,
    content: @Composable () -> Unit
) {
    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(5.dp, 5.dp)
                .background(CantoColors.Shadow)
        )
        Button(
            onClick = onClick,
            shape = RoundedCornerShape(0.dp),
            border = BorderStroke(3.dp, CantoColors.Shadow),
            colors = ButtonDefaults.buttonColors(containerColor = color),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = verticalPadding),
            modifier = if (fillHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth()
        ) {
            content()
        }
    }
}
