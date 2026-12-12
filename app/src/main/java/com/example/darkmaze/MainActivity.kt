
package com.example.darkmaze

import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

// 색상 보간 함수
private fun blendColor(
    start: Color,
    end: Color,
    fraction: Float
): Color {
    val t = fraction.coerceIn(0f, 1f)

    return Color(
        red = start.red + (end.red - start.red) * t,
        green = start.green + (end.green - start.green) * t,
        blue = start.blue + (end.blue - start.blue) * t,
        alpha = 1f
    )
}

// 키보드 입력 전달 클래스
class GameInputHandler {
    var onMove: ((Int, Int) -> Unit)? = null
    var onEscape: (() -> Unit)? = null
}

class MainActivity : ComponentActivity() {

    private val inputHandler = GameInputHandler()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Android 뒤로 가기도 ESC와 동일하게 처리
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    inputHandler.onEscape?.invoke()
                }
            }
        )

        setContent {
            MaterialTheme {
                DarkMazeGame(inputHandler)
            }
        }
    }

    // 키보드 입력 최우선 처리
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {

        val keyCode = event.keyCode

        val isDirectionKey = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_NUMPAD_8,
            KeyEvent.KEYCODE_NUMPAD_2,
            KeyEvent.KEYCODE_NUMPAD_4,
            KeyEvent.KEYCODE_NUMPAD_6 -> true

            else -> false
        }

        // 방향키 입력
        if (isDirectionKey) {

            if (event.action == KeyEvent.ACTION_DOWN) {

                val direction = when (keyCode) {

                    KeyEvent.KEYCODE_DPAD_UP,
                    KeyEvent.KEYCODE_NUMPAD_8 -> Pair(0, -1)

                    KeyEvent.KEYCODE_DPAD_DOWN,
                    KeyEvent.KEYCODE_NUMPAD_2 -> Pair(0, 1)

                    KeyEvent.KEYCODE_DPAD_LEFT,
                    KeyEvent.KEYCODE_NUMPAD_4 -> Pair(-1, 0)

                    KeyEvent.KEYCODE_DPAD_RIGHT,
                    KeyEvent.KEYCODE_NUMPAD_6 -> Pair(1, 0)

                    else -> null
                }

                if (direction != null) {
                    inputHandler.onMove?.invoke(
                        direction.first,
                        direction.second
                    )
                }
            }

            // 포커스 이동 방지
            return true
        }

        // ESC 입력
        if (keyCode == KeyEvent.KEYCODE_ESCAPE) {

            if (
                event.action == KeyEvent.ACTION_DOWN &&
                event.repeatCount == 0
            ) {
                inputHandler.onEscape?.invoke()
            }

            return true
        }

        return super.dispatchKeyEvent(event)
    }
}

@Composable
fun DarkMazeGame(inputHandler: GameInputHandler) {

    val context = LocalContext.current

    // =================================
    // 1스테이지 미로
    // =================================

    val maze1 = listOf(
        "############",
        "#..........#",
        "###.########",
        "#...#......#",
        "#.#.#.####.#",
        "#.#........#",
        "#.#####.##.#",
        "#.....#....#",
        "#####.#.##.#",
        "#.....#....#",
        "#.#######..#",
        "#..........#",
        "############"
    )

    // =================================
    // 2스테이지 미로
    // =================================

    val maze2 = listOf(
        "############",
        "#.########.#",
        "#.####.###.#",
        "#....#.....#",
        "####.#.###.#",
        "#....#...#.#",
        "#.####.#.#.#",
        "#......#...#",
        "#.######.###",
        "#........#.#",
        "####.##....#",
        "#..........#",
        "############"
    )

    // =================================
    // 게임 상태
    // =================================

    var currentStage by remember {
        mutableIntStateOf(1)
    }

    var playerX by remember {
        mutableIntStateOf(1)
    }

    var playerY by remember {
        mutableIntStateOf(1)
    }

    var timeLeft by remember {
        mutableIntStateOf(30)
    }

    var hasKey by remember {
        mutableStateOf(false)
    }

    var gameState by remember {
        mutableStateOf("HOME")
    }

    var showExitDialog by remember {
        mutableStateOf(false)
    }

    // =================================
    // 엔딩 연출 상태
    // =================================

    var endingLight by remember {
        mutableFloatStateOf(0f)
    }

    var endingStep by remember {
        mutableIntStateOf(0)
    }

    var endingTitleAlpha by remember {
        mutableFloatStateOf(0f)
    }

    var endingEndAlpha by remember {
        mutableFloatStateOf(0f)
    }

    var endingMessageAlpha by remember {
        mutableFloatStateOf(0f)
    }

    var endingButtonAlpha by remember {
        mutableFloatStateOf(0f)
    }

    // 출구 및 열쇠 위치
    val exitX = 10
    val exitY = 11

    val keyX = 10
    val keyY = 1

    val maze = if (currentStage == 1) maze1 else maze2

    // =================================
    // 스테이지 시작
    // =================================

    fun i(): Int = 60

    fun startStage(stage: Int) {

        currentStage = stage

        playerX = 1
        playerY = 1

        hasKey = false

        timeLeft = if (stage == 1) 30 else i()

        gameState = "PLAYING"

        Log.d(
            "DarkMaze",
            "STAGE_START: stage=$stage, time=$timeLeft"
        )
    }

    // =================================
    // 메인 화면으로 돌아가기
    // =================================

    fun goHome() {

        currentStage = 1

        playerX = 1
        playerY = 1

        hasKey = false
        timeLeft = 30

        gameState = "HOME"

        showExitDialog = false

        Log.d("DarkMaze", "RETURN_TO_HOME")
    }

    // =================================
    // 플레이어 이동
    // =================================

    fun movePlayer(dx: Int, dy: Int) {

        if (gameState != "PLAYING") return

        val nextX = playerX + dx
        val nextY = playerY + dy

        if (nextY !in maze.indices) return
        if (nextX !in maze[nextY].indices) return

        // 벽 충돌
        if (maze[nextY][nextX] == '#') return

        playerX = nextX
        playerY = nextY

        // 2스테이지 열쇠 획득
        if (
            currentStage == 2 &&
            playerX == keyX &&
            playerY == keyY &&
            !hasKey
        ) {

            hasKey = true

            Log.d(
                "DarkMaze",
                "KEY_COLLECTED"
            )
        }

        // 출구 도착
        if (
            playerX == exitX &&
            playerY == exitY
        ) {

            if (currentStage == 1) {

                gameState = "CLEAR"

                Log.d(
                    "DarkMaze",
                    "STAGE_1_CLEAR"
                )

            } else if (hasKey) {

                gameState = "ENDING"

                Log.d(
                    "DarkMaze",
                    "GAME_ENDING_STARTED"
                )

            } else {

                Log.d(
                    "DarkMaze",
                    "KEY_REQUIRED"
                )
            }
        }
    }

    // =================================
    // ESC 입력 처리
    // =================================

    fun handleEscape() {

        when (gameState) {

            "HOME" -> {
                showExitDialog = !showExitDialog
            }

            "PLAYING" -> {
                Log.d("DarkMaze", "PAUSE_REQUESTED")
                gameState = "PAUSED"
            }

            "PAUSED" -> {
                Log.d("DarkMaze", "RESUME_REQUESTED")
                gameState = "PLAYING"
            }

            "CLEAR", "TIME_OVER", "ENDING" -> {
                // 결과 화면에서는 아무 동작도 하지 않음
            }
        }
    }

    // =================================
    // 키보드 입력 연결
    // =================================

    SideEffect {

        inputHandler.onMove = { dx, dy ->
            movePlayer(dx, dy)
        }

        inputHandler.onEscape = {
            handleEscape()
        }
    }

    DisposableEffect(Unit) {

        onDispose {

            inputHandler.onMove = null
            inputHandler.onEscape = null
        }
    }

    // =================================
    // 타이머 코루틴 및 취소 증명
    // =================================

    LaunchedEffect(gameState, currentStage) {

        if (gameState == "PLAYING") {

            val timerStage = currentStage

            var completedNormally = false
            var wasCancelled = false

            Log.d(
                "DarkMazeCoroutine",
                "TIMER_START: stage=$timerStage, time=$timeLeft"
            )

            try {

                while (timeLeft > 0) {

                    delay(1000)

                    timeLeft--

                    Log.d(
                        "DarkMazeCoroutine",
                        "TIMER_TICK: stage=$timerStage, remaining=$timeLeft"
                    )

                    if (timeLeft <= 0) {

                        timeLeft = 0

                        completedNormally = true

                        Log.d(
                            "DarkMazeCoroutine",
                            "TIMER_FINISHED: stage=$timerStage"
                        )

                        gameState = "TIME_OVER"

                        break
                    }
                }

            } catch (e: CancellationException) {

                wasCancelled = true

                Log.d(
                    "DarkMazeCoroutine",
                    "TIMER_CANCELLATION_REQUESTED: stage=$timerStage"
                )

                throw e

            } finally {

                when {
                    wasCancelled -> {
                        Log.d(
                            "DarkMazeCoroutine",
                            "TIMER_CANCELLED: stage=$timerStage"
                        )
                    }
                    completedNormally -> {
                        Log.d(
                            "DarkMazeCoroutine",
                            "TIMER_COMPLETED_NORMALLY: stage=$timerStage"
                        )
                    }
                    else -> {
                        Log.d(
                            "DarkMazeCoroutine",
                            "TIMER_EXITED: stage=$timerStage"
                        )
                    }
                }
            }
        }
    }

    // =================================
    // 엔딩 연출 코루틴 및 취소 증명
    // =================================

    LaunchedEffect(gameState) {

        if (gameState == "ENDING") {

            var endingCompleted = false
            var endingCancelled = false

            Log.d(
                "DarkMazeCoroutine",
                "ENDING_START"
            )

            try {

                endingLight = 0f
                endingStep = 0

                endingTitleAlpha = 0f
                endingEndAlpha = 0f
                endingMessageAlpha = 0f
                endingButtonAlpha = 0f

                suspend fun fadeIn(
                    update: (Float) -> Unit
                ) {
                    repeat(20) { index ->

                        update((index + 1) / 20f)

                        delay(35)
                    }
                }

                // 어둠이 점차 밝아진다
                repeat(50) { index ->

                    endingLight = (index + 1) / 50f

                    delay(45)
                }

                // DARK MAZE 등장
                endingStep = 1

                fadeIn {
                    endingTitleAlpha = it
                }

                delay(500)

                // THE END 등장
                endingStep = 2

                fadeIn {
                    endingEndAlpha = it
                }

                delay(700)

                // 엔딩 메시지 등장
                endingStep = 3

                fadeIn {
                    endingMessageAlpha = it
                }

                delay(1000)

                // 메인 화면 버튼 등장
                endingStep = 4

                fadeIn {
                    endingButtonAlpha = it
                }

                endingCompleted = true

                Log.d(
                    "DarkMazeCoroutine",
                    "ENDING_COMPLETED"
                )

            } catch (e: CancellationException) {

                endingCancelled = true

                Log.d(
                    "DarkMazeCoroutine",
                    "ENDING_CANCELLATION_REQUESTED"
                )

                throw e

            } finally {

                if (endingCancelled) {

                    Log.d(
                        "DarkMazeCoroutine",
                        "ENDING_CANCELLED"
                    )

                } else if (endingCompleted) {

                    Log.d(
                        "DarkMazeCoroutine",
                        "ENDING_FINISHED_NORMALLY"
                    )

                } else {

                    Log.d(
                        "DarkMazeCoroutine",
                        "ENDING_EXITED"
                    )
                }
            }
        }
    }

    // =================================
    // 화면 구성
    // =================================

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF101010)
    ) {

        // =================================
        // 메인 화면
        // =================================

        if (gameState == "HOME") {

            Box(
                modifier = Modifier.fillMaxSize()
            ) {

                Image(
                    painter = painterResource(
                        id = R.drawable.dark_maze_title
                    ),
                    contentDescription = "DARK MAZE Title",
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable {
                            if (!showExitDialog) {
                                startStage(1)
                            }
                        },
                    contentScale = ContentScale.FillBounds
                )

                // 게임 종료 버튼
                Button(
                    onClick = {
                        showExitDialog = true
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                ) {
                    Text("게임 종료")
                }

                // 종료 확인 창
                if (showExitDialog) {

                    AlertDialog(
                        onDismissRequest = {
                            showExitDialog = false
                        },
                        title = {
                            Text(
                                text = "게임을 종료하시겠습니까?",
                                fontWeight = FontWeight.Bold
                            )
                        },
                        text = {
                            Text(
                                "정말 DARK MAZE를 종료할까요?"
                            )
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    (context as? MainActivity)?.finish()
                                }
                            ) {
                                Text("예")
                            }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = {
                                    showExitDialog = false
                                }
                            ) {
                                Text("아니요")
                            }
                        },
                        containerColor = Color(0xFF252525),
                        titleContentColor = Color.White,
                        textContentColor = Color.LightGray
                    )
                }
            }

            // =================================
            // 엔딩 화면
            // =================================

        } else if (gameState == "ENDING") {

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF080B14)),
                contentAlignment = Alignment.Center
            ) {

                Canvas(
                    modifier = Modifier.fillMaxSize()
                ) {

                    val darkTop = Color(0xFF080B14)
                    val brightTop = Color(0xFFFFDFA8)

                    val darkBottom = Color(0xFF171923)
                    val brightBottom = Color(0xFFFFF1D1)

                    // 배경 밝기 변화
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                blendColor(
                                    darkTop,
                                    brightTop,
                                    endingLight
                                ),
                                blendColor(
                                    darkBottom,
                                    brightBottom,
                                    endingLight
                                )
                            )
                        )
                    )

                    // 햇빛 번짐
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFFFF5D6).copy(
                                    alpha = endingLight * 0.85f
                                ),
                                Color(0xFFFFE8B0).copy(
                                    alpha = endingLight * 0.35f
                                ),
                                Color.Transparent
                            ),
                            center = Offset(
                                size.width / 2f,
                                size.height * 0.35f
                            ),
                            radius = size.minDimension * 0.55f
                        ),
                        radius = size.minDimension * 0.55f,
                        center = Offset(
                            size.width / 2f,
                            size.height * 0.35f
                        )
                    )

                    // 햇빛
                    drawCircle(
                        color = Color(0xFFFFF4D0).copy(
                            alpha = endingLight
                        ),
                        radius = size.minDimension * 0.11f,
                        center = Offset(
                            size.width / 2f,
                            size.height * 0.35f
                        )
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {

                    Spacer(
                        modifier = Modifier.height(20.dp)
                    )

                    Text(
                        text = "DARK MAZE",
                        color = Color(0xFF40372A).copy(
                            alpha = endingTitleAlpha
                        ),
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 5.sp
                    )

                    Spacer(
                        modifier = Modifier.height(18.dp)
                    )

                    Text(
                        text = "THE END",
                        color = Color(0xFF302719).copy(
                            alpha = endingEndAlpha
                        ),
                        fontSize = 48.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 3.sp
                    )

                    Spacer(
                        modifier = Modifier.height(35.dp)
                    )

                    Text(
                        text = "어둠 속에서 길을 잃었지만,",
                        color = Color(0xFF493D2D).copy(
                            alpha = endingMessageAlpha
                        ),
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Medium
                    )

                    Spacer(
                        modifier = Modifier.height(12.dp)
                    )

                    Text(
                        text = "끝내 빛을 찾아냈다.",
                        color = Color(0xFF493D2D).copy(
                            alpha = endingMessageAlpha
                        ),
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(
                        modifier = Modifier.height(22.dp)
                    )

                    Text(
                        text = "모든 여정이 끝났습니다.",
                        color = Color(0xFF66543A).copy(
                            alpha = endingMessageAlpha
                        ),
                        fontSize = 16.sp
                    )

                    Spacer(
                        modifier = Modifier.height(35.dp)
                    )

                    Text(
                        text = "GAME CLEAR",
                        color = Color(0xFF3D573B).copy(
                            alpha = endingMessageAlpha
                        ),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 3.sp
                    )

                    Spacer(
                        modifier = Modifier.height(30.dp)
                    )

                    if (endingButtonAlpha > 0f) {

                        Button(
                            onClick = {
                                goHome()
                            },
                            modifier = Modifier
                                .fillMaxWidth(0.7f)
                                .graphicsLayer {
                                    alpha = endingButtonAlpha
                                },
                            enabled = endingButtonAlpha >= 1f
                        ) {
                            Text(
                                text = "메인 화면으로",
                                fontSize = 17.sp
                            )
                        }
                    }
                }
            }

        } else {

            // =================================
            // 게임 화면
            // =================================

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {

                // 상단 정보
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {

                    Text(
                        text = "DARK MAZE - $currentStage STAGE",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = "남은 시간: ${timeLeft}초",
                        color = if (timeLeft <= 10) {
                            Color.Red
                        } else {
                            Color.White
                        },
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )

                    if (gameState == "PLAYING") {

                        Button(
                            onClick = {
                                gameState = "PAUSED"
                                Log.d(
                                    "DarkMaze",
                                    "PAUSE_BUTTON_CLICKED"
                                )
                            }
                        ) {
                            Text("Ⅱ")
                        }
                    }
                }

                // 2스테이지 열쇠 정보
                if (currentStage == 2) {

                    Text(
                        text = if (hasKey) {
                            "KEY: 1/1 - 출구가 열렸습니다!"
                        } else {
                            "KEY: 0/1 - 열쇠를 찾아주세요"
                        },
                        color = Color.Yellow,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }

                // =================================
                // 미로 영역
                // =================================

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(12f / 13f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF111111))
                    ) {

                        val cellW = size.width / 12f
                        val cellH = size.height / 13f

                        // 미로 벽과 바닥
                        maze.forEachIndexed { y, row ->

                            row.forEachIndexed { x, tile ->

                                val color = if (tile == '#') {
                                    Color(0xFF454545)
                                } else {
                                    Color(0xFF242424)
                                }

                                drawRect(
                                    color = color,
                                    topLeft = Offset(
                                        x * cellW,
                                        y * cellH
                                    ),
                                    size = Size(
                                        cellW,
                                        cellH
                                    )
                                )
                            }
                        }

                        // 열쇠
                        if (
                            currentStage == 2 &&
                            !hasKey
                        ) {

                            val keyCenter = Offset(
                                (keyX + 0.5f) * cellW,
                                (keyY + 0.5f) * cellH
                            )

                            drawCircle(
                                color = Color.Yellow,
                                radius = cellW * 0.2f,
                                center = keyCenter,
                                style = androidx.compose.ui.graphics
                                    .drawscope.Stroke(
                                        width = cellW * 0.07f
                                    )
                            )

                            drawRect(
                                color = Color.Yellow,
                                topLeft = Offset(
                                    keyCenter.x,
                                    keyCenter.y
                                ),
                                size = Size(
                                    cellW * 0.25f,
                                    cellH * 0.07f
                                )
                            )
                        }

                        // 출구
                        drawRect(
                            color = if (
                                currentStage == 1 || hasKey
                            ) {
                                Color(0xFF22CC66)
                            } else {
                                Color(0xFFCC3333)
                            },
                            topLeft = Offset(
                                exitX * cellW,
                                exitY * cellH
                            ),
                            size = Size(
                                cellW,
                                cellH
                            )
                        )

                        // 손전등 효과
                        val playerCenter = Offset(
                            (playerX + 0.5f) * cellW,
                            (playerY + 0.5f) * cellH
                        )

                        drawRect(
                            brush = Brush.radialGradient(
                                colorStops = arrayOf(
                                    0f to Color.Transparent,
                                    0.55f to Color(0xCC000000),
                                    1f to Color(0xF5000000)
                                ),
                                center = playerCenter,
                                radius = cellW * 3.5f
                            )
                        )

                        // 플레이어
                        drawCircle(
                            color = Color(0xFFFFD54F),
                            radius = cellW * 0.32f,
                            center = playerCenter
                        )
                    }

                    // =================================
                    // 일시정지 및 결과 화면
                    // =================================

                    if (
                        gameState == "PAUSED" ||
                        gameState == "CLEAR" ||
                        gameState == "TIME_OVER"
                    ) {

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xCC000000)),
                            contentAlignment = Alignment.Center
                        ) {

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth(0.85f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0xFF252525))
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {

                                when (gameState) {

                                    // 일시정지
                                    "PAUSED" -> {

                                        Text(
                                            text = "일시정지",
                                            color = Color.White,
                                            fontSize = 27.sp,
                                            fontWeight = FontWeight.Bold
                                        )

                                        Text(
                                            text = "게임이 일시정지되었습니다.",
                                            color = Color.LightGray,
                                            fontSize = 15.sp
                                        )

                                        Button(
                                            onClick = {
                                                Log.d(
                                                    "DarkMaze",
                                                    "RESUME_BUTTON_CLICKED"
                                                )
                                                gameState = "PLAYING"
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("▶ 계속하기")
                                        }

                                        Button(
                                            onClick = {
                                                goHome()
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("메인 화면으로")
                                        }
                                    }

                                    // 1스테이지 클리어
                                    "CLEAR" -> {

                                        Text(
                                            text = "1스테이지 클리어!",
                                            color = Color(0xFF66FF99),
                                            fontSize = 25.sp,
                                            fontWeight = FontWeight.Bold
                                        )

                                        Button(
                                            onClick = {
                                                startStage(2)
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("다음 스테이지")
                                        }

                                        Button(
                                            onClick = {
                                                startStage(currentStage)
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("다시 시작")
                                        }

                                        Button(
                                            onClick = {
                                                goHome()
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("메인 화면으로")
                                        }
                                    }

                                    // 시간 초과
                                    "TIME_OVER" -> {

                                        Text(
                                            text = "시간 초과!",
                                            color = Color.Red,
                                            fontSize = 27.sp,
                                            fontWeight = FontWeight.Bold
                                        )

                                        Button(
                                            onClick = {
                                                startStage(currentStage)
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("다시 시작")
                                        }

                                        Button(
                                            onClick = {
                                                goHome()
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("메인 화면으로")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(
                    modifier = Modifier.height(8.dp)
                )

                // =================================
                // 화면 방향키
                // =================================

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {

                    Button(
                        onClick = {
                            movePlayer(0, -1)
                        },
                        enabled = gameState == "PLAYING"
                    ) {
                        Text("▲")
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {

                        Button(
                            onClick = {
                                movePlayer(-1, 0)
                            },
                            enabled = gameState == "PLAYING"
                        ) {
                            Text("◀")
                        }

                        Button(
                            onClick = {
                                movePlayer(0, 1)
                            },
                            enabled = gameState == "PLAYING"
                        ) {
                            Text("▼")
                        }

                        Button(
                            onClick = {
                                movePlayer(1, 0)
                            },
                            enabled = gameState == "PLAYING"
                        ) {
                            Text("▶")
                        }
                    }
                }
            }
        }
    }
}
