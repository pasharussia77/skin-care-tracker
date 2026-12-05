package com.pasha.skincare.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pasha.skincare.AppViewModel
import com.pasha.skincare.MORNING

@Composable
fun RoutineScreen(vm: AppViewModel) {
    val ui by vm.routine.collectAsStateWithLifecycle()
    val morning = ui.session == MORNING
    val n = ui.items.size
    val k = ui.items.count { it.done }
    val ink = Color(SkyRenderer.inkColor(k, n, morning))
    val dark = SkyRenderer.inkIsDark(k, n, morning)
    val accent = Color(SkyRenderer.accent(morning))
    val rowFill = Color.White.copy(alpha = if (dark) 0.36f else 0.14f)

    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            drawIntoCanvas { c -> SkyRenderer.draw(c.nativeCanvas, size.width, size.height, k, n, morning) }
        }
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 14.dp),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        if (morning) "MORNING" else "EVENING",
                        color = ink, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 3.sp,
                    )
                    val sub = if (ui.courseDay != null) "Day ${ui.courseDay} of ${ui.courseLength}" else ""
                    Text(sub, color = ink.copy(alpha = 0.8f), fontSize = 12.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("$k / $n", color = ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        if (morning) "show evening" else "show morning",
                        color = ink.copy(alpha = 0.8f), fontSize = 12.sp,
                        modifier = Modifier.clickable { vm.switchSession() }.padding(top = 2.dp),
                    )
                }
            }
            if (ui.items.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "No treatments yet.\nAdd them in Settings, then put them in the routine.",
                        color = ink, fontSize = 14.sp,
                    )
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(ui.items, key = { it.treatmentId }) { item ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(72.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (item.done) rowFill.copy(alpha = rowFill.alpha * 0.7f) else rowFill)
                                .border(BorderStroke(1.4.dp, ink.copy(alpha = 0.6f)), RoundedCornerShape(18.dp))
                                .clickable { vm.toggle(item) }
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(58.dp)
                                    .clip(CircleShape)
                                    .background(if (BodyIcons.resFor(item.icon) != null) androidx.compose.ui.graphics.Color.White else ink.copy(alpha = 0.16f))
                                    .border(BorderStroke(1.dp, ink.copy(alpha = 0.5f)), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) { BodyIcon(item.icon, 58.dp, 24.sp, whiteCircle = false) }
                            Column(
                                Modifier
                                    .weight(1f)
                                    .padding(horizontal = 12.dp),
                            ) {
                                Text(
                                    item.title, color = ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
                                    maxLines = 1,
                                )
                                Text(
                                    item.subtitle, color = ink.copy(alpha = 0.8f), fontSize = 12.sp,
                                    maxLines = 2,
                                )
                            }
                            Box(
                                Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(if (item.done) accent else Color.Transparent)
                                    .border(BorderStroke(if (item.done) 1.2.dp else 2.dp, if (item.done) ink.copy(alpha = 0.6f) else ink), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (item.done) {
                                    Icon(Icons.Default.Check, contentDescription = "Done", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
