package com.example.islandgame.screens

import android.app.Activity
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.islandgame.R
import com.example.islandgame.components.GamePlay
import com.example.islandgame.data.Gems
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.times
import com.example.islandgame.components.Booster
import com.example.islandgame.popups.LevelCompletePopup
import com.example.islandgame.popups.PreLevelPopup
import com.example.islandgame.components.TopNavbarGameplay
import com.example.islandgame.data.BoostStore
import com.example.islandgame.data.levels
import com.example.islandgame.repository.LevelProgressRepo
import com.example.islandgame.sounds.SoundManager
import kotlinx.coroutines.launch
import io.github.vinceglb.confettikit.compose.ConfettiKit
import io.github.vinceglb.confettikit.core.Angle
import io.github.vinceglb.confettikit.core.Party
import io.github.vinceglb.confettikit.core.Position
import io.github.vinceglb.confettikit.core.Spread
import io.github.vinceglb.confettikit.core.emitter.Emitter
import io.github.vinceglb.confettikit.core.models.Size
import kotlin.time.Duration.Companion.seconds
import androidx.compose.ui.unit.Dp
import com.example.islandgame.ads.InterstitialAdManager
import com.example.islandgame.ads.RewardedAdManager
import com.example.islandgame.repository.KeyRepo
import com.example.islandgame.sounds.MusicManager
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun GameScreen(
    levelNumber: Int,
    onHomeClick: () -> Unit,
    onLevelClick: () -> Unit,
    onNextLevelClick: (Booster?) -> Unit,
    levelProgressRepo: LevelProgressRepo,
    soundManager: SoundManager,
    startingBooster: Booster?,
    boosterstore: BoostStore,
    keyRepo: KeyRepo,
    interstitialAdManager: InterstitialAdManager,
    rewardedAdManager: RewardedAdManager,
    musicManager: MusicManager

) {
    val levelConfig = levels.first { it.levelNumber == levelNumber }
    val engine = remember(levelNumber, startingBooster) { GamePlay(levelConfig = levelConfig, startingBooster = startingBooster) }
    var progressSaved by remember { mutableStateOf(false) }
    var showPrelevelPopup by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var selectedBooster by remember { mutableStateOf<Booster?>(null) }
    var bombShockwave by remember { mutableFloatStateOf(0f) }
    var bombFadeOut by remember { mutableStateOf(false) }
    var showConfetti by remember { mutableStateOf(false) }
    var processedKeys by remember { mutableIntStateOf(0) }
    val context = LocalContext.current

    val idleTransition = rememberInfiniteTransition(
        label = "gemIdleAnimation"
    )

    val idlePhase by idleTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.2831855f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = 2200,
                easing = LinearEasing
            )
        ),
        label = "gemIdlePhase"
    )

    var particlePositions by remember {
        mutableStateOf<Set<Pair<Int, Int>>>(emptySet())
    }

    val particleProgress = remember {
        Animatable(1f)
    }


    LaunchedEffect(engine.collectedKeys) {
        while (processedKeys < engine.collectedKeys) {
            keyRepo.addKey()
            processedKeys++
        }
    }

    LaunchedEffect(engine.usedBomb) {
        if(engine.usedBomb){
            boosterstore.consume(Booster.BOMB)
        }
    }
    LaunchedEffect(engine.usedPotion) {
        if(engine.usedPotion){
            boosterstore.consume(Booster.POTION)
        }
    }
    LaunchedEffect(engine.usedDiamond) {
        if(engine.usedDiamond){
            boosterstore.consume(Booster.DIAMOND)
        }
    }
    LaunchedEffect(engine.isLevelCompleted) {
        if(engine.isLevelCompleted){
            showConfetti = true
        }

        if (!progressSaved && engine.isLevelCompleted) {
            val stars = engine.getStars()
            levelProgressRepo.saveStars(
                levelNumber = levelNumber,
                stars = stars
            )
            progressSaved = true

            if(levelNumber % 3 == 0){
                val activity = context as? Activity

                if(activity != null){
                    interstitialAdManager.showAd(
                        activity = activity,
                        musicManager = musicManager
                    )
                }
            }
        }
    }

    LaunchedEffect(engine) {
        snapshotFlow {
            engine.matchedGems.toSet()
        }.collect { matched ->

            if (matched.isNotEmpty()) {

                particlePositions = matched

                scope.launch {
                    particleProgress.snapTo(0f)

                    particleProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = 420,
                            easing = LinearEasing
                        )
                    )

                    particlePositions = emptySet()
                }
            }
        }
    }

    val progress = (
            engine.targetCount.toFloat()/engine.targetRequired.toFloat()
            ).coerceIn(0f,1f)

    val stars = when {
        progress >= 1f -> 3
        progress >= 0.50f -> 2
        progress >= 0.30f -> 1
        else -> 0
    }

    Scaffold(
        topBar = {
            TopNavbarGameplay(
                score = engine.score,
                targetGem = engine.targetGem,
                targetRequired = engine.targetRequired,
                targetCount = engine.targetCount,
                movesLeft = engine.movesLeft,
                starProgress = progress,
                stars = stars,
            )
        },


//        bottomBar = {
//            GameBottomNavbar(
//                modifier = Modifier.fillMaxWidth()
//            )
//        }

    ) { innerPadding ->

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.game_bg),
                contentDescription = "Game Background",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            val cellSize = 40.dp
            val cellSpacing = 4.dp
            val cellStep = cellSize + cellSpacing

            val cellStepPx = with(LocalDensity.current) {
                cellStep.toPx()
            }

            Box(
                modifier = Modifier
                    .size(
                        width = (cellSize * engine.columns) +
                                (cellSpacing * (engine.columns - 1)) +
                                16.dp,
                        height = (cellSize * engine.rows) +
                                (cellSpacing * (engine.rows - 1)) +
                                16.dp
                    )
                    .background(
                        Color(0xFF1A252F),
                        shape = RoundedCornerShape(16.dp)
                    )
                    .padding(8.dp)
                    .pointerInput(engine) {
                        var dragStart = Offset.Zero
                        var dragTotal = Offset.Zero

                        detectDragGestures(
                            onDragStart = { offset ->
                                dragStart = offset
                                dragTotal = Offset.Zero
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                dragTotal += dragAmount
                            },
                            onDragEnd = {
                                val fromCol = (dragStart.x / cellStepPx).toInt()
                                val fromRow = (dragStart.y / cellStepPx).toInt()

                                if (
                                    fromRow in 0 until engine.rows &&
                                    fromCol in 0 until engine.columns
                                ) {
                                    val toRow: Int
                                    val toCol: Int

                                    if (abs(dragTotal.x) > abs(dragTotal.y)) {
                                        toRow = fromRow
                                        toCol = fromCol + if (dragTotal.x > 0) 1 else -1
                                    } else {
                                        toCol = fromCol
                                        toRow = fromRow + if (dragTotal.y > 0) 1 else -1
                                    }

                                    if (
                                        toRow in 0 until engine.rows &&
                                        toCol in 0 until engine.columns &&
                                        dragTotal != Offset.Zero
                                    ) {
                                        scope.launch {
                                            engine.swipeGem(
                                                fromRow = fromRow,
                                                fromCol = fromCol,
                                                toRow = toRow,
                                                toCol = toCol
                                            )
                                        }
                                    }
                                }
                            }
                        )
                    }
            ) {


                for (row in 0 until engine.rows) {
                    for (col in 0 until engine.columns) {

                        Box(
                            modifier = Modifier
                                .size(cellSize)
                                .offset(
                                    x = col * cellStep,
                                    y = row * cellStep
                                )
                                .background(
                                    Color(0xFF1A252F),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable(
                                    enabled = !engine.isAnimating
                                ) {
                                    scope.launch {
                                        engine.selectGem(row, col)
                                    }
                                }
                        )
                    }
                }

                for (row in 0 until engine.rows) {
                    for (col in 0 until engine.columns) {

                        val position = Pair(row, col)
                        val isBombPosition =
                            engine.bombPosition == position && !engine.usedBomb
                        val isDiamondPosition =
                            engine.diamondPosition == position && !engine.usedDiamond
                        val isPotionPosition =
                            engine.potionPosition == position && !engine.usedPotion

                        val swap = engine.swappingGems


                        val isFirst = swap?.first == position
                        val isSecond = swap?.second == position

                        val gem = when {
                            isFirst -> engine.boardState[swap!!.first.first][swap.first.second]
                            isSecond -> engine.boardState[swap!!.second.first][swap.second.second]
                            else -> engine.boardState[row][col]
                        }

                        if (gem == Gems.Empty || isBombPosition || isDiamondPosition || isPotionPosition) {
                            continue
                        }

                        val targetRow = when {
                            isFirst -> swap!!.second.first
                            isSecond -> swap!!.first.first
                            else -> row
                        }

                        val targetCol = when {
                            isFirst -> swap!!.second.second
                            isSecond -> swap!!.first.second
                            else -> col
                        }

                        val animatedX by animateDpAsState(
                            targetValue = targetCol * cellStep,
                            animationSpec = tween(
                                durationMillis = 250
                            ),
                            label = "gemX"
                        )

                        val fallDistance = engine.fallingGems[position] ?: 0

                        val fallOffset = remember(
                            engine.cascadeAnimationKey,
                            position
                        ) {
                            Animatable(
                                initialValue = -(cellStep * fallDistance),
                                typeConverter = Dp.VectorConverter
                            )
                        }

                        LaunchedEffect(
                            engine.cascadeAnimationKey,
                            position
                        ) {
                            if (fallDistance > 0) {
                                fallOffset.animateTo(
                                    targetValue = 0.dp,
                                    animationSpec = tween(
                                        durationMillis = 450,
                                        easing = FastOutSlowInEasing
                                    )
                                )
                            }
                        }

                        val animatedY = targetRow * cellStep + fallOffset.value

                        val isShaking = position in engine.shakingGems

                        val shakeOffset by animateDpAsState(
                            targetValue = if (isShaking) 4.dp else 0.dp,
                            animationSpec = keyframes {
                                durationMillis = 250
                                0.dp at 0
                                (-4).dp at 50
                                4.dp at 100
                                (-3).dp at 150
                                2.dp at 200
                                0.dp at 250
                            },
                            label = "gemShake"
                        )

                        val isSelected =
                            engine.selectedGem == position

                        val isMatched =
                            position in engine.matchedGems

                        val idleWave = sin(
                            idlePhase + (row * 0.75f) + (col * 0.55f)
                        )

                        val idleRotation = idleWave * 1.2f

                        val idleScaleX = 1f + (idleWave * 0.012f)
                        val idleScaleY = 1f - (idleWave * 0.012f)

                        val matchScale by animateFloatAsState(
                            targetValue = if (isMatched) 0f else 1f,
                            animationSpec = keyframes {
                                durationMillis = 300

                                1f at 0
                                1.25f at 100 using FastOutSlowInEasing
                                1.1f at 150 using FastOutSlowInEasing
                                0f at 300 using FastOutSlowInEasing
                            },
                            label = "matchScale"
                        )

                        val matchAlpha by animateFloatAsState(
                            targetValue = if (isMatched) 0f else 1f,
                            animationSpec = tween(
                                durationMillis = 300,
                                easing = FastOutSlowInEasing
                            ),
                            label = "matchAlpha"
                        )

                        Image(
                            painter = painterResource(
                                id = gem.drawableId
                            ),
                            contentDescription = null,
                            modifier = Modifier
                                .size(cellSize)
                                .offset(
                                    x = animatedX + shakeOffset,
                                    y = animatedY
                                )
                                .padding(4.dp)
                                .alpha(matchAlpha)
                                .scale(matchScale)
                                .graphicsLayer {
                                    rotationZ = idleRotation
                                    scaleX = idleScaleX
                                    scaleY = idleScaleY
                                }
                                .border(
                                    width = if (isSelected) 2.dp else 0.dp,
                                    color = if (isSelected)
                                        Color.White
                                    else
                                        Color.Transparent,
                                    shape = RoundedCornerShape(8.dp)
                                )
                        )
                    }
                }

                if (particlePositions.isNotEmpty()) {

                    Canvas(
                        modifier = Modifier.fillMaxSize()
                    ) {

                        val progress = particleProgress.value

                        val particleColors = listOf(
                            Color.White,
                            Color(0xFFFFD54F),
                            Color(0xFF80DEEA),
                            Color(0xFFFFAB91)
                        )

                        particlePositions.forEach { (row, col) ->

                            val centerX =
                                col * cellStep.toPx() +
                                        cellSize.toPx() / 2

                            val centerY =
                                row * cellStep.toPx() +
                                        cellSize.toPx() / 2

                            val center = Offset(centerX, centerY)

                            repeat(8) { index ->

                                val angle =
                                    index * 0.7853982f +
                                            (row + col) * 0.13f

                                val distance =
                                    28.dp.toPx() * progress

                                val particleX =
                                    kotlin.math.cos(angle) * distance

                                val particleY =
                                    kotlin.math.sin(angle) * distance

                                val particlePosition = Offset(
                                    center.x + particleX,
                                    center.y + particleY
                                )

                                val alpha =
                                    (1f - progress).coerceIn(0f, 1f)

                                val particleSize =
                                    (3.5f - progress * 1.5f).dp.toPx()

                                // Particle trail
                                drawLine(
                                    color = particleColors[index % particleColors.size]
                                        .copy(alpha = alpha * 0.6f),
                                    start = Offset(
                                        center.x + particleX * 0.65f,
                                        center.y + particleY * 0.65f
                                    ),
                                    end = particlePosition,
                                    strokeWidth = 1.5.dp.toPx()
                                )

                                // Particle itself
                                drawCircle(
                                    color = particleColors[index % particleColors.size]
                                        .copy(alpha = alpha),
                                    radius = particleSize,
                                    center = particlePosition
                                )
                            }
                        }
                    }
                }

                engine.bombPosition?.let { (bombRow, bombCol) ->

                    if (!engine.usedBomb) {

                        Image(
                            painter = painterResource(id = R.drawable.bomb),
                            contentDescription = "Bomb booster",
                            modifier = Modifier
                                .size(cellSize)
                                .offset(
                                    x = bombCol * cellStep,
                                    y = bombRow * cellStep
                                )
                                .clickable(
                                    enabled = !engine.isAnimating && !engine.usedBomb
                                ) {
                                    scope.launch {
                                        engine.useBombAtPosition()
                                    }
                                }
                            )
                        }
                    }
                LaunchedEffect(engine.isBombExplode) {
                    if (engine.isBombExplode) {

                        bombFadeOut = false
                        bombShockwave = 0f

                        animate(
                            initialValue = 0f,
                            targetValue = 1f,
                            animationSpec = tween(
                                durationMillis = 350,
                                easing = FastOutSlowInEasing
                            )
                        ) { value, _ ->
                            bombShockwave = value
                        }

                        // Shockwave finish
                        bombShockwave = 0f
                        bombFadeOut = true
                    }
                }

                engine.diamondPosition?.let { (diamondRow, diamondCol) ->
                    if (!engine.usedDiamond) {
                        Image(
                            painter = painterResource(id = R.drawable.diamond),
                            contentDescription = "Diamond booster",
                            modifier = Modifier
                                .size(cellSize)
                                .offset(
                                    x = diamondCol * cellStep,
                                    y = diamondRow * cellStep
                                )
                                .clickable(
                                    enabled = !engine.isAnimating && !engine.usedDiamond
                                ) {
                                    engine.selectBooster(Booster.DIAMOND)
                                }
                        )
                    }
                }

                engine.potionPosition?.let { (potionRow, potionCol) ->
                    if (!engine.usedPotion) {
                        Image(
                            painter = painterResource(id = R.drawable.potion),
                            contentDescription = "Potion booster",
                            modifier = Modifier
                                .size(cellSize)
                                .offset(
                                    x = potionCol * cellStep,
                                    y = potionRow * cellStep
                                )
                                .clickable(
                                    enabled = !engine.isAnimating && !engine.usedPotion
                                ) {
                                    scope.launch {
                                        engine.usePotion(
                                            row = potionRow,
                                            col = potionCol
                                        )
                                    }
                                }
                        )
                    }
                }

                if(engine.isBombExplode){

                    engine.bombPosition?.let { (bombRow, bombCol) ->

                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                        ) {

                            val centerX =
                                8.dp.toPx() +
                                        bombCol * cellStep.toPx() +
                                        cellSize.toPx() / 2

                            val centerY =
                                8.dp.toPx() +
                                        bombRow * cellStep.toPx() +
                                        cellSize.toPx() / 2

                            val maxRadius =
                                cellStep.toPx() * 3.5f

                            val radius =
                                bombShockwave * maxRadius

                            val alpha =
                                (1f - bombShockwave).coerceIn(0f,1f)

                            // Outer shockwave
                            drawCircle(
                                color = Color.White.copy(alpha = alpha),
                                radius = radius,
                                center = Offset(centerX, centerY),
                                style = Stroke(
                                    width = 5.dp.toPx()
                                )
                            )

                            // Inner glow
                            drawCircle(
                                color = Color.White.copy(
                                    alpha = alpha * 0.25f
                                ),
                                radius = radius * 0.65f,
                                center = Offset(centerX, centerY)
                            )
                        }
                    }
                }




            if (engine.isLevelCompleted) {
                LevelCompletePopup(
                    onHomeClick = { onHomeClick() },
                    onLevelClick = { onLevelClick() },
                    onNextLevelClick = { showPrelevelPopup = true },
                    score = engine.score,
                    stars = engine.getStars(),
                    targetRequired = engine.targetRequired
                )
            }
        }
    }
        if (showConfetti) {
            ConfettiKit(
                modifier = Modifier.fillMaxSize(),
                parties = listOf(
                    Party(
                        timeToLive = 5000,
                        maxSpeed = 30f,
                        damping = 0.9f,
                        speed = 10f,
                        angle = Angle.RIGHT - 45,
                        spread = Spread.WIDE,
                        colors = listOf(
                            0XE13700,
                            0xFFFC31,
                            0xFFFC31,
                            0x337CA0),
                        emitter = Emitter(duration = 5.seconds).perSecond(30),
                        position = Position.Relative(0.0, 0.5),
                        size = listOf(Size.SMALL, Size.MEDIUM, Size.LARGE),
                    ),

                    Party(
                        timeToLive = 5000,
                        maxSpeed = 30f,
                        damping = 0.9f,
                        speed = 10f,
                        angle = Angle.LEFT + 45,
                        spread = Spread.WIDE,
                        colors = listOf(0XE13700,
                            0x3EC300,
                            0xFFFC31,
                            0x337CA0),
                        emitter = Emitter(duration = 5.seconds).perSecond(30),
                        position = Position.Relative(1.0, 0.5),
                        size = listOf(Size.SMALL, Size.MEDIUM, Size.LARGE),
                    )
                )
            )
        }

        if (showPrelevelPopup){
            val nextLevelNumber = levelNumber + 1
            val nextLevelConfig = levels.firstOrNull {
                it.levelNumber == nextLevelNumber
            }

            if(nextLevelConfig != null){
                PreLevelPopup(
                    levelConfig = nextLevelConfig,
                    stars = 0,
                    onDismiss = {showPrelevelPopup = false},
                    selectedBooster = selectedBooster,
                    onBoosterSelected = { booster ->
                        selectedBooster = booster
                    },
                    onPlayClick = {
                        showPrelevelPopup = false
                        onNextLevelClick(selectedBooster)
                    },
                    soundManager = soundManager,
                    boosterstore = boosterstore,
                    rewardedAdManager = rewardedAdManager,
                    musicManager = musicManager
                )
            }
        }
    }
}
