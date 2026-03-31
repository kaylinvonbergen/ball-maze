package com.example.ball_maze

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import com.example.ball_maze.ui.theme.BallmazeTheme
import kotlin.math.abs

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BallmazeTheme {
                MazeGameScreen()
            }
        }
    }
}

private val appBackground = Color(0xFF3B394A)
private val mazeBackground = Color(0xFF6C6B77)
private val ballColor = Color(0xFFEB7262)
private val wallColor = Color.White
private val buttonFill = Color(0xFF8A8994)
private val tc = Color.White
private val winZoneColor = Color(0xFF9695A1)

data class Wall(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

@Composable
fun MazeGameScreen() {
    val context = LocalContext.current
    val sensorManager = remember {
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    }

    val gravitySensor = remember {
        sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    }

    // game loop
    var started by remember { mutableStateOf(false) }
    var won by remember { mutableStateOf(false) }


    var tiltX by remember { mutableFloatStateOf(0f) }
    var tiltY by remember { mutableFloatStateOf(0f) }

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    // ball position and gryo/acc
    var ballX by remember { mutableFloatStateOf(0f) }
    var ballY by remember { mutableFloatStateOf(0f) }
    var velX by remember { mutableFloatStateOf(0f) }
    var velY by remember { mutableFloatStateOf(0f) }

    // canvas uses pixels, not dp
    val density = LocalDensity.current
    val strokePx = with(density) { 8.dp.toPx() }
    val ballRadius = with(density) { 14.dp.toPx() }
    val mazePadding = with(density) { 16.dp.toPx() }


    // places ball & resets state
    fun resetGame() {
        if (canvasSize.width > 0 && canvasSize.height > 0) {
            val mazeRect = getMazeRect(canvasSize, mazePadding)
            val start = getStartPosition(mazeRect)
            ballX = start.x
            ballY = start.y
            velX = 0f
            velY = 0f
            won = false
        }
    }

    // built-in Compose API — this is a sensor listener
    DisposableEffect(started) {
        if (!started || gravitySensor == null) {
            onDispose { }
        } else {
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent?) {
                    event ?: return
                    tiltX = -event.values[0]
                    tiltY = event.values[1]
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
            }

            sensorManager.registerListener(
                listener,
                gravitySensor,
                SensorManager.SENSOR_DELAY_GAME
            )

            onDispose {
                sensorManager.unregisterListener(listener)
            }
        }
    }

    // this is the game loop with coroutines
    LaunchedEffect(started, won, canvasSize) {
        if (!started || won || canvasSize.width == 0 || canvasSize.height == 0) return@LaunchedEffect

        var lastTime = 0L

        while (started && !won) {
            withFrameNanos { now ->
                if (lastTime == 0L) {
                    lastTime = now
                    return@withFrameNanos // this is when the next frame renders, run this code
                }

                val dt = ((now - lastTime) / 1_000_000_000f).coerceAtMost(0.033f)
                lastTime = now

                val mazeRect = getMazeRect(canvasSize, mazePadding)
                val walls = buildMazeWalls(mazeRect, strokePx)
                val goal = getGoalRect(mazeRect, strokePx)

                val accelScale = 950f
                val friction = 0.985f

                velX += tiltX * accelScale * dt
                velY += tiltY * accelScale * dt

                velX *= friction
                velY *= friction

                var nextX = ballX + velX * dt
                var nextY = ballY + velY * dt

                val resolved = resolveBallCollisions(
                    x = nextX,
                    y = nextY,
                    radius = ballRadius,
                    walls = walls
                )

                nextX = resolved.first
                nextY = resolved.second

                if (abs(nextX - ballX) < abs(velX * dt) * 0.5f) {
                    velX = 0f
                }
                if (abs(nextY - ballY) < abs(velY * dt) * 0.5f) {
                    velY = 0f
                }

                ballX = nextX
                ballY = nextY

                if (circleIntersectsRect(ballX, ballY, ballRadius, goal)) {
                    won = true
                    velX = 0f
                    velY = 0f
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(appBackground)
            .padding(horizontal = 20.dp, vertical = 24.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "level 1 / 1",
                    color = tc,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Light
                )

                Button(
                    onClick = {
                        started = true
                        resetGame()
                    },
                    shape = RoundedCornerShape(0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = buttonFill,
                        contentColor = appBackground
                    )
                ) {
                    Text("start gravity", fontSize = 22.sp)
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .onSizeChanged {
                        canvasSize = it
                        resetGame()
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val mazeRect = getMazeRect(canvasSize, mazePadding)
                    val walls = buildMazeWalls(mazeRect, strokePx)
                    val goal = getGoalRect(mazeRect, strokePx)

                    drawRect( // main rectangle
                        color = mazeBackground,
                        topLeft = Offset(mazeRect.left, mazeRect.top),
                        size = mazeRect.size
                    )

                    drawRoundRect( // win zone
                        color = winZoneColor,
                        topLeft = Offset(goal.left, goal.top),
                        size = goal.size,
                        cornerRadius = CornerRadius(0f, 0f)
                    )

                    walls.forEach { wall -> // maze walls
                        drawRect(
                            color = wallColor,
                            topLeft = Offset(wall.left, wall.top),
                            size = androidx.compose.ui.geometry.Size(
                                wall.right - wall.left,
                                wall.bottom - wall.top
                            )
                        )
                    }

                    drawCircle( // salmon ball
                        color = ballColor,
                        radius = ballRadius,
                        center = Offset(ballX, ballY)
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }


        if (won) {
            AlertDialog(
                onDismissRequest = {},
                confirmButton = {
                    TextButton(
                        onClick = {
                            resetGame()
                            started = false
                        }
                    ) {
                        Text("Retry")
                    }
                },
                title = { Text("You won!") },
                text = { Text("Would you like to play again?") }
            )
        }
    }
}

private fun getMazeRect(size: IntSize, padding: Float): Rect {
    return Rect(
        left = padding,
        top = padding,
        right = size.width.toFloat() - padding,
        bottom = size.height.toFloat() - padding
    )
}

private fun getStartPosition(mazeRect: Rect): Offset {
    return Offset(
        x = mazeRect.left + mazeRect.width * 0.09f,
        y = mazeRect.top + mazeRect.height * 0.085f
    )
}

private fun getGoalRect(mazeRect: Rect, thickness: Float): Rect {
    val winTop = mazeRect.top + mazeRect.height * 0.87f

    return Rect(
        left = mazeRect.left,
        top = winTop + thickness / 2f,
        right = mazeRect.right,
        bottom = mazeRect.bottom
    )
}

private fun buildMazeWalls(mazeRect: Rect, thickness: Float): List<Wall> {
    val l = mazeRect.left
    val t = mazeRect.top
    val r = mazeRect.right
    val b = mazeRect.bottom
    val w = mazeRect.width
    val h = mazeRect.height

    fun hWall(x1: Float, x2: Float, y: Float): Wall {
        return Wall(x1, y - thickness / 2, x2, y + thickness / 2)
    }

    fun vWall(x: Float, y1: Float, y2: Float): Wall {
        return Wall(x - thickness / 2, y1, x + thickness / 2, y2)
    }

    val walls = mutableListOf<Wall>()

    // outer border
    walls += hWall(l, r, t)
    walls += hWall(l, r, b)
    walls += vWall(l, t, b)
    walls += vWall(r, t, b)

    // each level height
    val row1 = t + h * 0.15f
    val row2 = t + h * 0.25f
    val row3 = t + h * 0.35f
    val row4 = t + h * 0.45f
    val row5 = t + h * 0.56f
    val row6 = t + h * 0.67f
    val row7 = t + h * 0.78f
    val winTop = t + h * 0.87f


    walls += hWall(l, l + w * 0.80f, row1) // row 1
    walls += hWall(l + w * 0.95f, r, row1)
    walls += hWall(l, l + w * 0.30f, row2) // row 2
    walls += hWall(l + w * 0.45f, r, row2)
    walls += hWall(l, l + w * 0.72f, row3) // row 3
    walls += hWall(l + w * 0.87f, r, row3)
    walls += hWall(l, l + w * 0.10f, row4) // row 4
    walls += hWall(l + w * 0.24f, r, row4)
    walls += hWall(l, l + w * 0.47f, row5) // row 5
    walls += hWall(l + w * 0.62f, r, row5)
    walls += hWall(l, l + w * 0.82f, row6) // row 6
    walls += hWall(l + w * 0.97f, r, row6)
    walls += hWall(l, l + w * 0.15f, row7) // row 7
    walls += hWall(l + w * 0.30f, r, row7)
    walls += hWall(l, l + w * 0.82f, winTop) // win row

    return walls
}

private fun resolveBallCollisions( // checks to make sure that the ball doesn't hit/(OVERLAP) a wall
    x: Float,
    y: Float,
    radius: Float,
    walls: List<Wall>
): Pair<Float, Float> {
    var newX = x
    var newY = y

    repeat(3) {
        for (wall in walls) {
            val closestX = newX.coerceIn(wall.left, wall.right)
            val closestY = newY.coerceIn(wall.top, wall.bottom)

            val dx = newX - closestX
            val dy = newY - closestY
            val distSq = dx * dx + dy * dy

            if (distSq < radius * radius) {
                val overlapXLeft = (newX + radius) - wall.left
                val overlapXRight = wall.right - (newX - radius)
                val overlapYTop = (newY + radius) - wall.top
                val overlapYBottom = wall.bottom - (newY - radius)

                val minOverlap = minOf(overlapXLeft, overlapXRight, overlapYTop, overlapYBottom)

                when (minOverlap) {
                    overlapXLeft -> newX = wall.left - radius
                    overlapXRight -> newX = wall.right + radius
                    overlapYTop -> newY = wall.top - radius
                    overlapYBottom -> newY = wall.bottom + radius
                }
            }
        }
    }

    return newX to newY
}

private fun circleIntersectsRect(
    cx: Float,
    cy: Float,
    radius: Float,
    rect: Rect
): Boolean {
    val closestX = cx.coerceIn(rect.left, rect.right)
    val closestY = cy.coerceIn(rect.top, rect.bottom)

    val dx = cx - closestX
    val dy = cy - closestY

    return dx * dx + dy * dy <= radius * radius
}