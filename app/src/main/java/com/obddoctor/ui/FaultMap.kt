package com.obddoctor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.obddoctor.R
import com.obddoctor.obd.FaultLocation

@Composable
fun FaultMap(code: String) {
    val spot = FaultLocation.locate(code)
    var open by rememberSaveable(code) { mutableStateOf(false) }
    val arabic = stringResource(R.string.loc_lang) == "ar"
    Column {
        if (spot != null) {
            TextButton(onClick = { open = !open }) { Text(stringResource(R.string.loc_show)) }
            if (open) {
                val body = Ink.textDim
                val mark = Ink.bad
                Text(stringResource(R.string.loc_front), fontSize = 13.sp, color = Ink.muted)
                Canvas(Modifier.width(200.dp).aspectRatio(0.55f)) {
                    val w = size.width
                    val h = size.height
                    val line = Stroke(2.dp.toPx())
                    // الهيكل، الزجاج، المحرك، الخزان، العادم، الإطارات
                    drawRoundRect(body, Offset(w * .15f, 0f), Size(w * .7f, h), CornerRadius(w * .2f), style = line)
                    for (y in listOf(.33f, .82f)) drawLine(body, Offset(w * .2f, h * y), Offset(w * .8f, h * y), 2.dp.toPx())
                    drawRect(body, Offset(w * .35f, h * .15f), Size(w * .3f, h * .14f), style = line)
                    drawRect(body, Offset(w * .3f, h * .7f), Size(w * .4f, h * .09f), style = line)
                    drawLine(body, Offset(w * .5f, h * .29f), Offset(w * .5f, h * .96f), 1.dp.toPx())
                    for (x in listOf(.04f, .85f)) for (y in listOf(.18f, .72f)) {
                        drawRoundRect(body, Offset(w * x, h * y), Size(w * .11f, h * .12f), CornerRadius(6.dp.toPx()))
                    }
                    spot.points.forEach { (x, y) ->
                        val c = Offset(w * x, h * y)
                        drawCircle(mark.copy(alpha = .3f), 16.dp.toPx(), c)
                        drawCircle(mark, 6.dp.toPx(), c)
                    }
                }
                Text(if (arabic) spot.ar else spot.en, fontSize = 16.sp, color = Ink.text)
                Text(stringResource(R.string.loc_note), fontSize = 13.sp, color = Ink.muted)
            }
        }
    }
}
