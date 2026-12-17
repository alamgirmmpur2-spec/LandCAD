package com.landcad.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.io.InputStream
import kotlin.math.abs
import kotlin.math.hypot

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                LandCadScreen()
            }
        }
    }
}

@Composable
fun LandCadScreen() {
    val context = LocalContext.current

    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var points by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var scale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    var scaleText by remember { mutableStateOf("10") }
    var fillPlot by remember { mutableStateOf(true) }

    val plotColors = listOf(
        Color(0x554CAF50),
        Color(0x552196F3),
        Color(0x55FF9800),
        Color(0x55E91E63)
    )
    var colorIndex by remember { mutableIntStateOf(0) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            val inputStream: InputStream? = context.contentResolver.openInputStream(it)
            bitmap = BitmapFactory.decodeStream(inputStream)
            points = emptyList()
            scale = 1f
            panOffset = Offset.Zero
        }
    }

    val feetPer100Px = scaleText.toDoubleOrNull()?.coerceAtLeast(0.01) ?: 10.0
    val feetPerPx = feetPer100Px / 100.0

    val sideLengthsFeet = remember(points, feetPerPx) {
        if (points.size < 2) emptyList()
        else {
            val list = mutableListOf<Double>()
            val count = if (points.size >= 3) points.size else points.size - 1
            for (i in 0 until count) {
                val p1 = points[i]
                val p2 = points[(i + 1) % points.size]
                val distPx = hypot((p2.x - p1.x).toDouble(), (p2.y - p1.y).toDouble())
                list.add(distPx * feetPerPx)
            }
            list
        }
    }

    val areaSqFeet = remember(points, feetPerPx) {
        if (points.size < 3) 0.0
        else {
            var sum = 0.0
            for (i in points.indices) {
                val curr = points[i]
                val next = points[(i + 1) % points.size]
                sum += (curr.x.toDouble() * next.y.toDouble()) - (next.x.toDouble() * curr.y.toDouble())
            }
            val areaSqPx = abs(sum) / 2.0
            areaSqPx * feetPerPx * feetPerPx
        }
    }

    val shotok = areaSqFeet / 435.6
    val katha = areaSqFeet / 720.0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF4F6F8))
            .padding(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(onClick = { imagePicker.launch("image/*") }) {
                Text("JPG আপলোড")
            }
            OutlinedButton(
                onClick = { if (points.isNotEmpty()) points = points.dropLast(1) }
            ) {
                Text("Undo")
            }
            OutlinedButton(
                onClick = { points = emptyList() }
            ) {
                Text("Clear")
            }
            FilterChip(
                selected = fillPlot,
                onClick = { fillPlot = !fillPlot },
                label = { Text(if (fillPlot) "কালার: চালু" else "কালার: বন্ধ") }
            )
            OutlinedButton(
                onClick = { colorIndex = (colorIndex + 1) % plotColors.size }
            ) {
                Text("রঙ বদলান")
            }
            OutlinedButton(
                onClick = {
                    scale = 1f
                    panOffset = Offset.Zero
                }
            ) {
                Text("Zoom রিসেট")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("রেশিও (১০০ px = কত ফুট):", fontWeight = FontWeight.Medium)
            OutlinedTextField(
                value = scaleText,
                onValueChange = { scaleText = it },
                singleLine = true,
                modifier = Modifier.width(100.dp)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color.White)
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val newScale = (scale * zoom).coerceIn(0.5f, 8f)
                        scale = newScale
                        panOffset += pan
                    }
                }
                .pointerInput(scale, panOffset) {
                    detectTapGestures { tapOffset ->
                        val worldPoint = Offset(
                            x = (tapOffset.x - panOffset.x) / scale,
                            y = (tapOffset.y - panOffset.y) / scale
                        )
                        points = points + worldPoint
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                withTransform({
                    translate(left = panOffset.x, top = panOffset.y)
                    scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
                }) {
                    bitmap?.let { bmp ->
                        drawImage(image = bmp.asImageBitmap(), topLeft = Offset.Zero)
                    }

                    if (points.size >= 3 && fillPlot) {
                        val polyPath = Path().apply {
                            moveTo(points.first().x, points.first().y)
                            for (i in 1 until points.size) {
                                lineTo(points[i].x, points[i].y)
                            }
                            close()
                        }
                        drawPath(path = polyPath, color = plotColors[colorIndex])
                    }

                    for (i in 0 until points.size - 1) {
                        drawLine(
                            color = Color.Red,
                            start = points[i],
                            end = points[i + 1],
                            strokeWidth = 4f / scale
                        )
                    }

                    if (points.size >= 3) {
                        drawLine(
                            color = Color.Red,
                            start = points.last(),
                            end = points.first(),
                            strokeWidth = 4f / scale
                        )
                    }

                    points.forEach { pt ->
                        drawCircle(
                            color = Color(0xFF0D47A1),
                            radius = 7f / scale,
                            center = pt
                        )
                    }
                }
            }

            if (bitmap == null && points.isEmpty()) {
                Text(
                    text = "JPG আপলোড করুন বা স্ক্রিনে ট্যাপ করে পয়েন্ট বসান",
                    modifier = Modifier.align(Alignment.Center),
                    color = Color.Gray
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = "মোট এরিয়া: ${"%.2f".format(areaSqFeet)} বর্গফুট | ${"%.2f".format(shotok)} শতাংশ | ${"%.2f".format(katha)} কাঠা",
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                val sidesSummary = if (sideLengthsFeet.isEmpty()) {
                    "বাহুর মাপ: কমপক্ষে ২টি পয়েন্ট দিন"
                } else {
                    "বাহুর মাপ: " + sideLengthsFeet.mapIndexed { idx, len ->
                        "বাহু ${idx + 1}: ${"%.1f".format(len)} ফু."
                    }.joinToString(" | ")
                }
                Text(text = sidesSummary)
            }
        }
    }
}
