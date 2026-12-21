package com.example.islandgame.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.islandgame.data.Gems
import com.example.islandgame.data.LevelConfig
import com.example.islandgame.data.Match
import kotlinx.coroutines.delay
import kotlin.collections.List
import kotlin.collections.emptySet
import kotlin.math.abs
import kotlin.random.Random

class GamePlay(
    val levelConfig: LevelConfig,
    val startingBooster: Booster? = null,
    val rows: Int = 8,
    val columns: Int = 8,
) {

    var shakingGems by mutableStateOf<Set<Pair<Int, Int>>>(emptySet())
        private set

    var boardState by mutableStateOf(generateBoard())
    var selectedGem by mutableStateOf<Pair<Int, Int>?>(null)
    var swappingGems by mutableStateOf<Pair<Pair<Int, Int>, Pair<Int, Int>>?>(null)
        private set
    var movesLeft by mutableStateOf(levelConfig.moves)
    var score by mutableStateOf(0)
    val targetGem: Gems
        get() = levelConfig.targetGem
    var targetCount by mutableIntStateOf(0)

    var collectedKeys by mutableIntStateOf(0)
        private set
    val targetRequired: Int
        get() = levelConfig.targetRequired
    var isLevelCompleted by mutableStateOf(false)
        private set

    var isLevelFailed by mutableStateOf(false)
        private set

    var isAnimating by mutableStateOf(false)
        private set

    var matchedGems by mutableStateOf<Set<Pair<Int, Int>>>(emptySet())

    var fallingGems by mutableStateOf<Map<Pair<Int, Int>, Int>>(emptyMap())
        private set

    var cascadeAnimationKey by mutableIntStateOf(0)
        private set

    fun clearSwappingGems() {
        swappingGems = null
    }

    var usedBomb by mutableStateOf(false)
        private set

    var usedDiamond by mutableStateOf(false)
        private set

    var usedPotion by mutableStateOf(false)
        private set

    var isBombExplode by mutableStateOf(false)
        private set

    var selectedBooster by mutableStateOf<Booster?>(null)
        private set

    var bombPosition by mutableStateOf<Pair<Int,Int>?>(
        if(startingBooster == Booster.BOMB){
            Pair(
                Random.nextInt(rows),
                Random.nextInt(columns)
            )
        }else{
            null
        }
    )
        private set

    var diamondPosition by mutableStateOf<Pair<Int,Int>?>(
        if(startingBooster == Booster.DIAMOND){
            Pair(
                Random.nextInt(rows),
                Random.nextInt(columns)
            )
        }else{
            null
        }
    )
        private set

    var potionPosition by mutableStateOf<Pair<Int,Int>?>(
        if(startingBooster == Booster.POTION){
            Pair(
                Random.nextInt(rows),
                Random.nextInt(columns)
            )
        }else{
            null
        }
    )
        private set

    private fun checkLevelFailed() {
        if (
            movesLeft <= 0 &&
            !isLevelCompleted &&
            targetCount < targetRequired
        ) {
            isLevelFailed = true
            println("LEVEL FAILED")
        }
    }

    private fun generateBoard(): List<List<Gems>> {
        val board = MutableList(rows) {
            MutableList<Gems>(columns) { Gems.Empty }
        }

        val normalGems = listOf(
            Gems.Pink_Gem,
            Gems.Blue_Gem,
            Gems.Green_Gem,
            Gems.Yellow_Gem
        )

        val isCrystalBallLevel =
            levelConfig.targetGem == Gems.Crystal_Ball

        for (row in 0 until rows) {
            for (col in 0 until columns) {

                val availableGems = normalGems.filter { gem ->

                    val createsHorizontalMatch =
                        col >= 2 &&
                                board[row][col - 1] == gem &&
                                board[row][col - 2] == gem

                    val createsVerticalMatch =
                        row >= 2 &&
                                board[row - 1][col] == gem &&
                                board[row - 2][col] == gem

                    !createsHorizontalMatch && !createsVerticalMatch
                }

                board[row][col] =
                    if (isCrystalBallLevel && Random.nextFloat() < 0.10f) {
                        Gems.Crystal_Ball
                    } else {
                        availableGems.random()
                    }
            }
        }

        val emptyPositions = mutableListOf<Pair<Int, Int>>()

        for (row in 0 until rows) {
            for (col in 0 until columns) {
                if (board[row][col] != Gems.Crystal_Ball) {
                    emptyPositions.add(Pair(row, col))
                }
            }
        }

        emptyPositions.shuffle()

        for (i in 0 until minOf(levelConfig.keyCount, emptyPositions.size)) {
            val (row, col) = emptyPositions[i]
            board[row][col] = Gems.Key
        }

        return board
    }

    fun findMatches(): Set<Match> {
        val matches = mutableSetOf<Match>()

        // Horizontal matches
        for (row in 0 until rows) {
            var col = 0

            while (col < columns) {
                val gem = boardState[row][col]

                if (gem == Gems.Empty || gem == Gems.Crystal_Ball || gem == Gems.Key) {
                    col++
                    continue
                }

                var endCol = col + 1

                while (
                    endCol < columns &&
                    boardState[row][endCol] == gem
                ) {
                    endCol++
                }

                val length = endCol - col

                if (length >= 3) {
                    val positions = (col until endCol)
                        .map { currentCol ->
                            Pair(row, currentCol)
                        }
                        .toSet()

                    matches.add(
                        Match(
                            gems = positions,
                            size = positions.size
                        )
                    )
                }

                col = endCol
            }
        }

        // Vertical matches
        for (col in 0 until columns) {
            var row = 0

            while (row < rows) {
                val gem = boardState[row][col]

                if (gem == Gems.Empty || gem == Gems.Crystal_Ball) {
                    row++
                    continue
                }

                var endRow = row + 1

                while (
                    endRow < rows &&
                    boardState[endRow][col] == gem
                ) {
                    endRow++
                }

                val length = endRow - row

                if (length >= 3) {
                    val positions = (row until endRow)
                        .map { currentRow ->
                            Pair(currentRow, col)
                        }
                        .toSet()

                    matches.add(
                        Match(
                            gems = positions,
                            size = positions.size
                        )
                    )
                }

                row = endRow
            }
        }

        return matches
    }

    private fun removeMatches(matches: Set<Match>) {

        val newBoard = boardState
            .map { it.toMutableList() }
            .toMutableList()
        val positionsToRemove = mutableSetOf<Pair<Int, Int>>()

        for (match in matches) {
            positionsToRemove.addAll(match.gems)
        }

        val keysToCollect = collectAdjacentKeys(matches)

        positionsToRemove.addAll(keysToCollect)

        collectedKeys += keysToCollect.size

        if (targetGem == Gems.Crystal_Ball) {

            for (match in matches) {

                for ((row, col) in match.gems) {

                    val adjacentPositions =
                        getAdjacentPositions(row, col)

                    for (position in adjacentPositions) {

                        if (
                            boardState[position.first][position.second] ==
                            Gems.Crystal_Ball
                        ) {
                            positionsToRemove.add(position)
                        }
                    }
                }
            }
        }


        for ((row, col) in positionsToRemove) {
            newBoard[row][col] = Gems.Empty
        }

        boardState = newBoard
    }

    suspend fun useBomb(row: Int, col: Int) {
        if (isAnimating || isLevelFailed) return

        isAnimating = true

        val positionsToRemove = mutableSetOf<Pair<Int, Int>>()

        // this is the 3x3 area around the bomb
        for (r in row - 1..row + 1) {
            for (c in col - 1..col + 1) {

                if (r in 0 until rows && c in 0 until columns) {
                    positionsToRemove.add(Pair(r, c))
                }
            }
        }

        matchedGems = positionsToRemove

        isBombExplode = true
        delay(350)

        val newBoard = boardState
            .map { it.toMutableList() }
            .toMutableList()

        for ((r, c) in positionsToRemove) {
            newBoard[r][c] = Gems.Empty
        }

        targetCount += positionsToRemove.count { position ->
            boardState[position.first][position.second] == targetGem
        }

        boardState = newBoard

        matchedGems = emptySet()
        isBombExplode = false

        movesLeft--
        usedBomb = true
        selectedBooster = null

        delay(200)

        collapseBoard()
        fillEmptySpaces()

        if (targetCount >= targetRequired) {
            isLevelCompleted = true
        }

        checkLevelFailed()

        isAnimating = false
    }

    suspend fun useDiamond(targetRow: Int, targetCol: Int){
        if (isAnimating || usedDiamond || isLevelFailed) return

        val diamond = diamondPosition ?: return

        val targetGem = boardState [targetRow] [targetCol]

        if (targetGem == Gems.Empty || targetGem == Gems.Crystal_Ball){
            return
        }

        isAnimating = true

        val newBoard = boardState
            .map { it.toMutableList() }
            .toMutableList()

        newBoard[diamond.first][diamond.second] = targetGem
        newBoard[targetRow][targetCol] = Gems.Empty

        boardState = newBoard

        delay(250)

        val positionsToRemove = mutableSetOf<Pair<Int, Int>>()

        //this is the removing gem with swapped color
        for (row in 0 until rows){
            for(col in 0 until columns){
                if(boardState[row][col] == targetGem){
                    positionsToRemove.add(Pair(row,col))
                }
            }
        }


        matchedGems = positionsToRemove

        delay(300)

        val boardAfterRemoving = boardState
            .map { it.toMutableList() }
            .toMutableList()

        for ((row, col) in positionsToRemove) {
            boardAfterRemoving[row][col] = Gems.Empty
        }

        targetCount += positionsToRemove.count { position ->
            boardState[position.first][position.second] == targetGem
        }

        boardState = boardAfterRemoving

        matchedGems = emptySet()

        usedDiamond = true
        diamondPosition= null
        selectedBooster = null

        movesLeft--

        delay(200)

        collapseBoard()
        fillEmptySpaces()

        if (targetCount >= targetRequired) {
            isLevelCompleted = true
        }
        checkLevelFailed()

        isAnimating = false

    }

    suspend fun usePotion(row: Int, col: Int){
        if (isAnimating || usedPotion || isLevelFailed) return

        val potion = potionPosition ?: return

        isAnimating = true

        val positionsToRemove = mutableSetOf<Pair<Int, Int>>()

        for (c in 0 until columns){
            positionsToRemove.add(Pair(potion.first,c))
        }

        for (r in 0 until rows){
            positionsToRemove.add(Pair(r, potion.second))
        }

        matchedGems = positionsToRemove

        delay(300)

        val newBoard = boardState
            .map { it.toMutableList() }
            .toMutableList()

        for ((r, c) in positionsToRemove) {
            newBoard[r][c] = Gems.Empty
        }

        targetCount += positionsToRemove.count { position ->
            boardState[position.first][position.second] == targetGem
        }

        boardState = newBoard

        matchedGems = emptySet()

        usedPotion = true
        potionPosition= null
        selectedBooster = null

        movesLeft--

        delay(200)

        collapseBoard()
        fillEmptySpaces()

        if (targetCount >= targetRequired) {
            isLevelCompleted = true
        }

        checkLevelFailed()
        isAnimating = false

    }


    suspend fun usePotionAtPosition(targetRow: Int, targetCol: Int){
        val potion = potionPosition ?: return

        if(!isAdjacent(potion, Pair(targetRow, targetCol))){
            return
        }

        usePotion(
            row = potion.first,
            col = potion.second
        )
    }

    suspend fun useDiamondAtPosition(targetRow: Int, targetCol: Int){
        val diamond = diamondPosition ?: return

        if(!isAdjacent(diamond, Pair(targetRow, targetCol))){
            return
        }

        useDiamond(targetRow, targetCol)
    }
    suspend fun useBombAtPosition(){
        val position = bombPosition ?: return

        useBomb(
            row = position.first,
            col = position.second
        )
    }


    suspend fun swipeGem(
        fromRow: Int,
        fromCol: Int,
        toRow: Int,
        toCol: Int
    ) {
        if (isAnimating || movesLeft <= 0 || isLevelCompleted || isLevelFailed) return

        // Swiping is only for normal gem swaps.
        // Booster targeting will continue to use taps.
        if (selectedBooster != null) return

        val firstGem = Pair(fromRow, fromCol)
        val secondGem = Pair(toRow, toCol)

        if (!isAdjacent(firstGem, secondGem)) return

        selectedGem = null

        swappingGems = Pair(firstGem, secondGem)

        swapGems(firstGem, secondGem)
    }

    suspend fun selectGem(row: Int, col: Int) {
        if (movesLeft <= 0 || isLevelCompleted || isAnimating || isLevelFailed) {
            return
        }

        when (selectedBooster) {
            Booster.BOMB -> {
                return
            }

            Booster.POTION -> {
                usePotionAtPosition(row, col)
                return
            }

            Booster.DIAMOND -> {
                useDiamondAtPosition(row, col)
                return
            }

            null -> {
                return
            }
        }
    }

    private fun isAdjacent(p1: Pair<Int, Int>, p2: Pair<Int, Int>): Boolean {
        return (p1.first == p2.first && abs(p1.second - p2.second) == 1) ||
                (p1.second == p2.second && abs(p1.first - p2.first) == 1)
    }

    private fun getAdjacentPositions(
        row: Int,
        col: Int
    ): List<Pair<Int, Int>>{
        return listOf(
            Pair(row - 1, col),
            Pair(row + 1, col),
            Pair(row, col - 1),
            Pair(row, col + 1)
        ).filter { (r,c) ->
            r in 0 until rows && c in 0 until columns
        }
    }

    private fun collectAdjacentKeys(
        matches: Set<Match>
    ): Set<Pair<Int, Int>> {

        val keysToCollect = mutableSetOf<Pair<Int, Int>>()

        for (match in matches) {
            for ((row, col) in match.gems) {

                for (position in getAdjacentPositions(row, col)) {

                    if (boardState[position.first][position.second] == Gems.Key) {
                        keysToCollect.add(position)
                    }
                }
            }
        }

        return keysToCollect
    }
    private suspend fun swapGems(
        p1: Pair<Int, Int>,
        p2: Pair<Int, Int>
    ) {
        if (isAnimating) return

        isAnimating = true

        val originalBoard = boardState

        val newBoard = boardState
            .map { it.toMutableList() }
            .toMutableList()

        val temp = newBoard[p1.first][p1.second]

        newBoard[p1.first][p1.second] =
            newBoard[p2.first][p2.second]

        newBoard[p2.first][p2.second] =
            temp


        swappingGems = Pair(p1, p2)


        delay(250)


        boardState = newBoard


        val matches = findMatches()

        if (matches.isEmpty()) {

            println("NO MATCHES FOUND")

            swappingGems = Pair(p2, p1)

            delay(250)

            boardState = originalBoard

        } else {

            println("MATCHES FOUND")

            movesLeft--

            resolveMatches()
        }
        swappingGems = null
        checkLevelFailed()
        isAnimating = false
    }

    private fun collapseBoard(): Map<Pair<Int, Int>, Int> {
        val newBoard = MutableList(rows) {
            MutableList(columns) { Gems.Empty }
        }

        val fallDistances = mutableMapOf<Pair<Int, Int>, Int>()

        for (col in 0 until columns) {
            var newRow = rows - 1

            for (row in rows - 1 downTo 0) {
                val gem = boardState[row][col]

                if (gem != Gems.Empty) {

                    newBoard[newRow][col] = gem

                    val distance = newRow  -  row

                    if (distance > 0) {
                        fallDistances[Pair(newRow, col)] = distance
                    }

                    newRow--
                }
            }
            while (newRow >= 0) {
                fallDistances[Pair(newRow, col)] = rows - newRow
                newRow--
            }
        }

        boardState = newBoard

        return fallDistances
    }

    private fun fillEmptySpaces() {
        val newBoard = boardState
            .map { it.toMutableList() }
            .toMutableList()

        val normalGems = listOf(
            Gems.Pink_Gem,
            Gems.Blue_Gem,
            Gems.Green_Gem,
            Gems.Yellow_Gem
        )

        val isCrystalBallLevel =
            levelConfig.targetGem == Gems.Crystal_Ball

        for (row in 0 until rows) {
            for (col in 0 until columns) {

                if (newBoard[row][col] == Gems.Empty) {

                    newBoard[row][col] =
                        if (isCrystalBallLevel && Random.nextFloat() < 0.10f) {
                            Gems.Crystal_Ball
                        } else {
                            normalGems.random()
                        }
                }
            }
        }

        boardState = newBoard
    }

    private fun calculateScore(matchSize: Int): Int {
        return when (matchSize) {
            3 -> 30
            4 -> 50
            5 -> 75
            6 -> 100
            else -> 125
        }
    }

    fun getStars(): Int {
        return when{
            movesLeft >= 7 -> 3
            movesLeft >= 4 -> 2
            else -> 1

        }
    }

    fun resetLevel() {
        boardState = generateBoard()
        selectedGem = null
        swappingGems = null
        matchedGems = emptySet()
        movesLeft = levelConfig.moves
        score = 0
        targetCount = 0
        collectedKeys = 0
        isLevelCompleted = false
        isLevelFailed = false
        isAnimating = false
        usedBomb = false
        usedDiamond = false
        usedPotion = false
        selectedBooster = null
        isBombExplode = false

        bombPosition = if(startingBooster == Booster.BOMB){
            Pair(
            Random.nextInt(rows),
            Random.nextInt(columns)
        )
        } else{null}

        diamondPosition = if(startingBooster == Booster.DIAMOND){
            Pair(
                Random.nextInt(rows),
                Random.nextInt(columns)
            )
        } else{null}

        potionPosition = if(startingBooster == Booster.POTION){
            Pair(
                Random.nextInt(rows),
                Random.nextInt(columns)
            )
        } else{null}
    }
    private suspend fun resolveMatches() {
        var cascade = 1

        while (true) {

            val matches = findMatches()

            if (matches.isEmpty()) {
                println("NO MORE MATCHES")
                break
            }

            val totalGems = matches.sumOf { it.size }

            println("CASCADE $cascade: $totalGems gems matched")

            for (match in matches) {

                score += calculateScore(match.size)

                if (targetGem != Gems.Crystal_Ball) {

                    targetCount += match.gems.count { position ->
                        boardState[position.first][position.second] == targetGem
                    }

                } else {

                    val crystalBallsCollected = mutableSetOf<Pair<Int, Int>>()

                    for ((row, col) in match.gems) {

                        val adjacentPositions =
                            getAdjacentPositions(row, col)

                        for (position in adjacentPositions) {

                            val adjacentGem =
                                boardState[position.first][position.second]

                            if (adjacentGem == Gems.Crystal_Ball) {
                                crystalBallsCollected.add(position)
                            }
                        }
                    }

                    targetCount += crystalBallsCollected.size
                }
            }

            matchedGems = matches
                .flatMap { it.gems }
                .toSet()

            delay(300)
            removeMatches(matches)
            matchedGems = emptySet()

            fallingGems = collapseBoard()

            fillEmptySpaces()

            cascadeAnimationKey++

            delay(450)

            shakingGems = fallingGems.keys

            delay(250)

            shakingGems = emptySet()

            fallingGems = emptyMap()

            cascade++
        }
        if(targetCount >= targetRequired){
            isLevelCompleted = true
            println("LEVEL COMPLETED")
        }
    }

    fun selectBooster(booster: Booster){
        if(isAnimating || isLevelCompleted) return

        selectedBooster = booster
        selectedGem = null
    }

}
