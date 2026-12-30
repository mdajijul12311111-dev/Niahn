package com.example.multiagent.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.multiagent.settings.AppPreferences
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private enum class GamePhase { TITLE, PLAYING, PAUSED, GAME_OVER }

private data class OrbitEntity(
  var angle: Float,
  var speed: Float,
  var isHazard: Boolean,
  var active: Boolean = true,
)

private data class BurstParticle(
  var x: Float,
  var y: Float,
  var vx: Float,
  var vy: Float,
  var life: Float,
  val colorIsPrimary: Boolean,
)

private fun angularDistance(a: Float, b: Float): Float {
  val twoPi = (2.0 * PI).toFloat()
  var d = (a - b) % twoPi
  if (d > PI.toFloat()) d -= twoPi
  if (d < -PI.toFloat()) d += twoPi
  return abs(d)
}

@Composable
fun Studio2DGameCard(modifier: Modifier = Modifier) {
  val context = LocalContext.current
  val haptics = LocalHapticFeedback.current
  val prefs = remember(context) { AppPreferences(context) }
  val colorScheme = MaterialTheme.colorScheme

  var phase by remember { mutableStateOf(GamePhase.TITLE) }
  var playerAngle by remember { mutableFloatStateOf(0f) }
  var direction by remember { mutableFloatStateOf(1f) }
  var score by remember { mutableIntStateOf(0) }
  var combo by remember { mutableIntStateOf(1) }
  var highScore by remember { mutableIntStateOf(prefs.getOrbitGameHighScore()) }
  var spawnTimer by remember { mutableFloatStateOf(0f) }
  var hitFlash by remember { mutableFloatStateOf(0f) }
  var frameTick by remember { mutableIntStateOf(0) }

  val entities = remember { mutableStateListOf<OrbitEntity>() }
  val particles = remember { mutableStateListOf<BurstParticle>() }

  fun resetGame() {
    playerAngle = 0f
    direction = 1f
    score = 0
    combo = 1
    spawnTimer = 0.4f
    hitFlash = 0f
    entities.clear()
    particles.clear()
    entities.add(OrbitEntity(angle = PI.toFloat(), speed = 0.7f, isHazard = false))
    entities.add(OrbitEntity(angle = (PI * 0.55).toFloat(), speed = -0.8f, isHazard = true))
    phase = GamePhase.PLAYING
  }

  LaunchedEffect(phase) {
    if (phase != GamePhase.PLAYING) return@LaunchedEffect
    var lastNanos = 0L
    while (phase == GamePhase.PLAYING) {
      withFrameNanos { now ->
        if (lastNanos != 0L) {
          val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
          val speedScale = 1f + (score / 120f).coerceAtMost(1.4f)
          playerAngle += direction * dt * 2.35f * speedScale
          if (hitFlash > 0f) hitFlash = (hitFlash - dt * 3f).coerceAtLeast(0f)

          spawnTimer -= dt
          if (spawnTimer <= 0f) {
            spawnTimer = (1.15f - score * 0.008f).coerceAtLeast(0.48f)
            val spawnHazard = Random.nextFloat() < 0.52f
            val candidateAngle = playerAngle + PI.toFloat() + (Random.nextFloat() - 0.5f) * 1.1f
            entities.add(
              OrbitEntity(
                angle = candidateAngle,
                speed = (if (Random.nextBoolean()) 1f else -1f) * (0.45f + Random.nextFloat() * 0.55f) * speedScale,
                isHazard = spawnHazard,
              )
            )
            if (entities.size > 14) entities.removeAt(0)
          }

          val iterator = entities.iterator()
          while (iterator.hasNext()) {
            val e = iterator.next()
            if (!e.active) {
              iterator.remove()
              continue
            }
            e.angle += e.speed * dt
            if (angularDistance(playerAngle, e.angle) < 0.24f) {
              e.active = false
              if (e.isHazard) {
                hitFlash = 1f
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                prefs.setOrbitGameHighScore(score)
                highScore = prefs.getOrbitGameHighScore()
                phase = GamePhase.GAME_OVER
              } else {
                score += 10 * combo
                combo = (combo + 1).coerceAtMost(5)
                if (score > highScore) {
                  highScore = score
                  prefs.setOrbitGameHighScore(score)
                }
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val px = cos(playerAngle)
                val py = sin(playerAngle)
                repeat(8) {
                  val pa = Random.nextFloat() * (2f * PI.toFloat())
                  val spd = 0.25f + Random.nextFloat() * 0.45f
                  particles.add(
                    BurstParticle(
                      x = px,
                      y = py,
                      vx = cos(pa) * spd,
                      vy = sin(pa) * spd,
                      life = 0.55f,
                      colorIsPrimary = it % 2 == 0,
                    )
                  )
                }
              }
            }
          }

          val pIter = particles.iterator()
          while (pIter.hasNext()) {
            val p = pIter.next()
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.life -= dt
            if (p.life <= 0f) pIter.remove()
          }
          frameTick++
        }
        lastNanos = now
      }
    }
  }

  Card(
    modifier = modifier.fillMaxWidth().testTag("studio_game_card"),
    colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceVariant.copy(alpha = 0.5f)),
    shape = RoundedCornerShape(20.dp),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column {
          Text(
            text = "Orbit Pulse (2D Arcade)",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = colorScheme.onSurface,
          )
          Text(
            text = "Score: $score  •  Combo x$combo  •  Best: $highScore",
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
          )
        }
        if (phase == GamePhase.PLAYING || phase == GamePhase.PAUSED) {
          IconButton(
            onClick = { phase = if (phase == GamePhase.PLAYING) GamePhase.PAUSED else GamePhase.PLAYING },
            modifier = Modifier.testTag("studio_game_pause_button"),
          ) {
            Icon(
              imageVector = if (phase == GamePhase.PLAYING) Icons.Filled.Pause else Icons.Filled.PlayArrow,
              contentDescription = if (phase == GamePhase.PLAYING) "Pause game" else "Resume game",
            )
          }
        }
      }
      Spacer(modifier = Modifier.height(12.dp))
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .height(310.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
              Brush.radialGradient(
                listOf(colorScheme.primaryContainer.copy(alpha = 0.35f), colorScheme.background)
              )
            )
            .pointerInput(phase) {
              detectTapGestures {
                if (phase == GamePhase.PLAYING) {
                  direction = -direction
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
              }
            }
            .testTag("studio_game_canvas"),
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          // Consume frameTick so Compose redraws every animation frame.
          @Suppress("UNUSED_EXPRESSION") frameTick
          val center = Offset(size.width / 2f, size.height / 2f)
          val ringRadius = minOf(size.width, size.height) * 0.36f

          if (hitFlash > 0f) {
            drawRect(color = colorScheme.error.copy(alpha = hitFlash * 0.28f))
          }

          drawCircle(
            color = colorScheme.outline.copy(alpha = 0.45f),
            radius = ringRadius,
            center = center,
            style = Stroke(width = 6f),
          )
          drawCircle(
            color = colorScheme.primary.copy(alpha = 0.14f),
            radius = ringRadius * 0.42f,
            center = center,
          )

          entities.forEach { entity ->
            val pos =
              Offset(
                x = center.x + cos(entity.angle) * ringRadius,
                y = center.y + sin(entity.angle) * ringRadius,
              )
            if (entity.isHazard) {
              drawCircle(color = colorScheme.error, radius = 15f, center = pos)
              drawCircle(
                color = colorScheme.errorContainer,
                radius = 6f,
                center = pos,
              )
            } else {
              drawCircle(color = colorScheme.tertiary, radius = 14f, center = pos)
              drawCircle(color = Color.White.copy(alpha = 0.7f), radius = 5f, center = pos)
            }
          }

          val playerPos =
            Offset(
              x = center.x + cos(playerAngle) * ringRadius,
              y = center.y + sin(playerAngle) * ringRadius,
            )
          drawCircle(color = colorScheme.primary, radius = 18f, center = playerPos)
          drawCircle(color = Color.White.copy(alpha = 0.85f), radius = 7f, center = playerPos)

          particles.forEach { p ->
            val pt = Offset(center.x + p.x * ringRadius, center.y + p.y * ringRadius)
            drawCircle(
              color =
                (if (p.colorIsPrimary) colorScheme.tertiary else colorScheme.primary).copy(
                  alpha = (p.life / 0.55f).coerceIn(0f, 1f)
                ),
              radius = 6f,
              center = pt,
            )
          }
        }

        when (phase) {
          GamePhase.TITLE -> {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Text(
                text = "ORBIT PULSE",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = colorScheme.onSurface,
              )
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = "Tap arena to reverse • Collect green • Dodge red",
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
              )
              Spacer(modifier = Modifier.height(14.dp))
              Button(
                onClick = { resetGame() },
                modifier = Modifier.testTag("studio_game_start_button"),
              ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "Start game")
                Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                Text("Start Game")
              }
            }
          }
          GamePhase.PAUSED -> {
            Button(
              onClick = { phase = GamePhase.PLAYING },
              modifier = Modifier.testTag("studio_game_resume_button"),
            ) {
              Icon(Icons.Filled.PlayArrow, contentDescription = "Resume")
              Spacer(modifier = Modifier.padding(horizontal = 4.dp))
              Text("Resume")
            }
          }
          GamePhase.GAME_OVER -> {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Text(
                text = "GAME OVER",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = colorScheme.error,
              )
              Text(
                text = "Score: $score  •  Best: $highScore",
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurface,
              )
              Spacer(modifier = Modifier.height(12.dp))
              Button(
                onClick = { resetGame() },
                modifier = Modifier.testTag("studio_game_retry_button"),
              ) {
                Icon(Icons.Filled.Refresh, contentDescription = "Play again")
                Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                Text("Play Again")
              }
            }
          }
          GamePhase.PLAYING -> Unit
        }
      }
      if (phase == GamePhase.PLAYING) {
        Spacer(modifier = Modifier.height(10.dp))
        Button(
          onClick = {
            direction = -direction
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          },
          modifier = Modifier.fillMaxWidth().testTag("studio_game_flip_button"),
        ) {
          Icon(Icons.Filled.SwapHoriz, contentDescription = "Reverse orbit direction")
          Spacer(modifier = Modifier.padding(horizontal = 4.dp))
          Text("Reverse Orbit (or tap anywhere above)")
        }
      }
    }
  }
}
