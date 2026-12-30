package com.example.multiagent.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

private data class Vec3(val x: Float, val y: Float, val z: Float)

private data class Face3D(
  val a: Int,
  val b: Int,
  val c: Int,
  val tintIndex: Int,
)

private fun buildOctaShell(radius: Float): Pair<List<Vec3>, List<Face3D>> {
  val phi = ((1f + sqrt(5f)) / 2f)
  val raw =
    listOf(
      Vec3(-1f, phi, 0f), Vec3(1f, phi, 0f), Vec3(-1f, -phi, 0f), Vec3(1f, -phi, 0f),
      Vec3(0f, -1f, phi), Vec3(0f, 1f, phi), Vec3(0f, -1f, -phi), Vec3(0f, 1f, -phi),
      Vec3(phi, 0f, -1f), Vec3(phi, 0f, 1f), Vec3(-phi, 0f, -1f), Vec3(-phi, 0f, 1f),
    )
  val verts =
    raw.map { v ->
      val len = sqrt(v.x * v.x + v.y * v.y + v.z * v.z)
      Vec3(v.x / len * radius, v.y / len * radius, v.z / len * radius)
    }
  val faces =
    listOf(
      Face3D(0, 11, 5, 0), Face3D(0, 5, 1, 1), Face3D(0, 1, 7, 0), Face3D(0, 7, 10, 1), Face3D(0, 10, 11, 0),
      Face3D(1, 5, 9, 2), Face3D(5, 11, 4, 2), Face3D(11, 10, 2, 2), Face3D(10, 7, 6, 2), Face3D(7, 1, 8, 2),
      Face3D(3, 9, 4, 0), Face3D(3, 4, 2, 1), Face3D(3, 2, 6, 0), Face3D(3, 6, 8, 1), Face3D(3, 8, 9, 0),
      Face3D(4, 9, 5, 1), Face3D(2, 4, 11, 0), Face3D(6, 2, 10, 1), Face3D(8, 6, 7, 0), Face3D(9, 8, 1, 1),
    )
  return verts to faces
}

private fun rotatePoint(p: Vec3, yaw: Float, pitch: Float): Vec3 {
  val cy = cos(yaw)
  val sy = sin(yaw)
  val cp = cos(pitch)
  val sp = sin(pitch)
  val x1 = p.x * cy + p.z * sy
  val z1 = -p.x * sy + p.z * cy
  val y2 = p.y * cp - z1 * sp
  val z2 = p.y * sp + z1 * cp
  return Vec3(x1, y2, z2)
}

@Composable
fun Studio3DSceneCard(modifier: Modifier = Modifier) {
  val colorScheme = MaterialTheme.colorScheme
  val mesh = remember { buildOctaShell(1.05f) }
  var targetYaw by remember { mutableFloatStateOf(0.55f) }
  var targetPitch by remember { mutableFloatStateOf(-0.35f) }
  var yaw by remember { mutableFloatStateOf(0.55f) }
  var pitch by remember { mutableFloatStateOf(-0.35f) }
  var autoOrbit by remember { mutableStateOf(true) }
  var wireframe by remember { mutableStateOf(false) }
  var pulsePhase by remember { mutableFloatStateOf(0f) }

  LaunchedEffect(autoOrbit) {
    var lastNanos = 0L
    while (true) {
      withFrameNanos { now ->
        if (lastNanos != 0L) {
          val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
          if (autoOrbit) {
            targetYaw += dt * 0.65f
          }
          val smooth = 1f - exp(-9f * dt)
          yaw += (targetYaw - yaw) * smooth
          pitch += (targetPitch - pitch) * smooth
          pulsePhase += dt * 1.6f
        }
        lastNanos = now
      }
    }
  }

  Card(
    modifier = modifier.fillMaxWidth().testTag("studio_3d_card"),
    colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceVariant.copy(alpha = 0.5f)),
    shape = RoundedCornerShape(20.dp),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Text(
        text = "Interactive 3D Neural Core",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = colorScheme.onSurface,
      )
      Text(
        text = "Drag to orbit in 3D space • Native Compose perspective & lighting engine",
        style = MaterialTheme.typography.bodySmall,
        color = colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(12.dp))
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .height(300.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
              Brush.radialGradient(
                listOf(colorScheme.primaryContainer.copy(alpha = 0.45f), colorScheme.background)
              )
            )
            .pointerInput(Unit) {
              detectDragGestures { change, dragAmount ->
                change.consume()
                autoOrbit = false
                targetYaw += dragAmount.x * 0.011f
                targetPitch = (targetPitch + dragAmount.y * 0.011f).coerceIn(-1.25f, 1.25f)
              }
            }
            .testTag("studio_3d_canvas"),
      ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          val cx = size.width / 2f
          val cy = size.height / 2f
          val scale = minOf(size.width, size.height) * 0.34f
          val cameraZ = 4.2f

          fun project(p: Vec3): Pair<Offset, Float> {
            val factor = cameraZ / (cameraZ - p.z).coerceAtLeast(1.2f)
            return Offset(cx + p.x * scale * factor, cy - p.y * scale * factor) to factor
          }

          // Orbit ring 1 (equatorial composite detail)
          val ringSegments = 36
          val ringPath = Path()
          for (i in 0..ringSegments) {
            val angle = (i.toFloat() / ringSegments) * 2f * PI.toFloat()
            val local = Vec3(cos(angle) * 1.55f, sin(angle) * 0.25f, sin(angle) * 1.55f)
            val rot = rotatePoint(local, yaw + 0.3f, pitch + 0.4f)
            val (pt, _) = project(rot)
            if (i == 0) ringPath.moveTo(pt.x, pt.y) else ringPath.lineTo(pt.x, pt.y)
          }
          drawPath(
            path = ringPath,
            color = colorScheme.primary.copy(alpha = 0.38f),
            style = Stroke(width = 2.2f),
          )

          // Orbit ring 2 (tilted detail ring)
          val ringPath2 = Path()
          for (i in 0..ringSegments) {
            val angle = (i.toFloat() / ringSegments) * 2f * PI.toFloat()
            val local = Vec3(cos(angle) * 1.38f, sin(angle) * 1.38f, cos(angle) * 0.22f)
            val rot = rotatePoint(local, yaw - 0.5f, pitch - 0.25f)
            val (pt, _) = project(rot)
            if (i == 0) ringPath2.moveTo(pt.x, pt.y) else ringPath2.lineTo(pt.x, pt.y)
          }
          drawPath(
            path = ringPath2,
            color = colorScheme.secondary.copy(alpha = 0.35f),
            style = Stroke(width = 1.8f),
          )

          // Core icosahedron transformed vertices
          val transformed = mesh.first.map { rotatePoint(it, yaw, pitch) }
          val lightDir = Vec3(0.45f, 0.72f, 0.52f)
          val palette = listOf(colorScheme.primary, colorScheme.secondary, colorScheme.tertiary)

          val sortedFaces =
            mesh.second
              .map { face ->
                val va = transformed[face.a]
                val vb = transformed[face.b]
                val vc = transformed[face.c]
                val ux = vb.x - va.x
                val uy = vb.y - va.y
                val uz = vb.z - va.z
                val vx = vc.x - va.x
                val vy = vc.y - va.y
                val vz = vc.z - va.z
                val nx = uy * vz - uz * vy
                val ny = uz * vx - ux * vz
                val nz = ux * vy - uy * vx
                val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
                val dot = ((nx * lightDir.x + ny * lightDir.y + nz * lightDir.z) / nLen).coerceIn(0f, 1f)
                val avgZ = (va.z + vb.z + vc.z) / 3f
                Triple(face, avgZ, dot)
              }
              .sortedBy { it.second }

          sortedFaces.forEach { (face, _, light) ->
            val pa = project(transformed[face.a]).first
            val pb = project(transformed[face.b]).first
            val pc = project(transformed[face.c]).first
            val path =
              Path().apply {
                moveTo(pa.x, pa.y)
                lineTo(pb.x, pb.y)
                lineTo(pc.x, pc.y)
                close()
              }
            val baseColor = palette[face.tintIndex % palette.size]
            if (!wireframe) {
              val shade = 0.28f + light * 0.62f
              drawPath(path = path, color = baseColor.copy(alpha = shade))
              drawPath(
                path = path,
                color = colorScheme.onSurface.copy(alpha = 0.22f),
                style = Stroke(width = 1.2f),
              )
            } else {
              drawPath(
                path = path,
                color = baseColor.copy(alpha = 0.45f + light * 0.45f),
                style = Stroke(width = 2.0f),
              )
            }
          }

          // Orbiting satellite nodes
          val nodeCount = 5
          for (i in 0 until nodeCount) {
            val angle = pulsePhase + i * (2f * PI.toFloat() / nodeCount)
            val sat = Vec3(cos(angle) * 1.55f, sin(angle * 2f) * 0.28f, sin(angle) * 1.55f)
            val rotSat = rotatePoint(sat, yaw + 0.3f, pitch + 0.4f)
            val (pt, factor) = project(rotSat)
            val radius = (5.5f + abs(rotSat.z) * 1.5f) * factor
            drawCircle(
              color = (if (i % 2 == 0) colorScheme.primary else colorScheme.secondary).copy(alpha = 0.92f),
              radius = radius,
              center = pt,
            )
            drawCircle(
              color = Color.White.copy(alpha = 0.6f),
              radius = radius * 0.38f,
              center = pt,
            )
          }
        }
      }
      Spacer(modifier = Modifier.height(12.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        FilterChip(
          selected = autoOrbit,
          onClick = { autoOrbit = !autoOrbit },
          label = { Text("Orbit") },
          leadingIcon = { Icon(Icons.Filled.Autorenew, contentDescription = "Toggle auto orbit") },
          modifier = Modifier.testTag("studio_3d_orbit_chip"),
        )
        FilterChip(
          selected = wireframe,
          onClick = { wireframe = !wireframe },
          label = { Text("Wireframe") },
          leadingIcon = { Icon(Icons.Filled.GridOn, contentDescription = "Toggle wireframe") },
          modifier = Modifier.testTag("studio_3d_wireframe_chip"),
        )
        Spacer(modifier = Modifier.weight(1f))
        OutlinedButton(
          onClick = {
            targetYaw = 0.55f
            targetPitch = -0.35f
            autoOrbit = true
            wireframe = false
          },
          modifier = Modifier.testTag("studio_3d_reset_button"),
        ) {
          Icon(Icons.Filled.RestartAlt, contentDescription = "Reset camera")
        }
      }
    }
  }
}
