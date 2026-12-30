package com.xennmap.presentation.map

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.xennmap.domain.model.DistanceUnit
import com.xennmap.ui.components.GlassPanel
import com.xennmap.utils.FormatUtils
import com.xennmap.utils.GeoUtils

@Composable
fun MeasurementCard(state: Measurement,unit: DistanceUnit,onSpeed:(String)->Unit,onSwap:()->Unit,onReset:()->Unit,onClose:()->Unit,onEdit:(Int,MeasurePoint)->Unit) {
    var editing by remember { mutableStateOf<Int?>(null) }
    GlassPanel {
        Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                Text("Measure distance",style=MaterialTheme.typography.titleMedium)
                TextButton(onClick=onClose,modifier=Modifier.heightIn(min=48.dp)) { Text("Close") }
            }
            Text(when {state.a==null -> "Tap map to place A — Start";state.b==null -> "Tap map to place B — End";else -> "Drag A or B to adjust"},style=MaterialTheme.typography.bodySmall)
            Text("${state.distance?.let { FormatUtils.distance(it,unit) } ?: "Distance —"}   ·   ${state.bearing?.let { "${GeoUtils.formatBearing(it)} true · ${GeoUtils.compassLabel(it)}" } ?: "Bearing unavailable"}",style=MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value=state.speed,onValueChange=onSpeed,label={Text("Planned speed (${if(state.speedUnit==com.xennmap.domain.model.SpeedUnit.KNOTS) "kn" else "km/h"})")},singleLine=true,
                    keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),isError=state.speedKmh==null,modifier=Modifier.weight(1f))
                Text(state.durationMillis?.let { if(it==0L) "0 min" else FormatUtils.duration(it) } ?: if(state.speedKmh==null) "Enter a valid speed" else if(state.distance==null) "Duration —" else "Duration unavailable",modifier=Modifier.weight(1f).padding(top=12.dp),style=MaterialTheme.typography.bodySmall)
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                TextButton(modifier=Modifier.weight(1f).heightIn(min=48.dp).semantics { contentDescription="Edit A — Start" },contentPadding=PaddingValues(0.dp),onClick={editing=0}) { Text("A Start") }
                TextButton(modifier=Modifier.weight(1f).heightIn(min=48.dp).semantics { contentDescription="Edit B — End" },contentPadding=PaddingValues(0.dp),onClick={editing=1}) { Text("B End") }
                TextButton(modifier=Modifier.weight(1f).heightIn(min=48.dp).semantics { contentDescription="Swap A/B" },contentPadding=PaddingValues(0.dp),onClick=onSwap,enabled=state.a!=null && state.b!=null) { Text("Swap") }
                TextButton(modifier=Modifier.weight(1f).heightIn(min=48.dp),contentPadding=PaddingValues(0.dp),onClick=onReset) { Text("Reset") }
            }
            Text("Straight-line estimate; does not account for obstacles, currents, or stops.",style=MaterialTheme.typography.labelSmall)
        }
    }
    editing?.let { index ->
        val point=if(index==0) state.a else state.b
        var lat by remember(index) { mutableStateOf(point?.latitude?.toString() ?: "") }
        var lon by remember(index) { mutableStateOf(point?.longitude?.toString() ?: "") }
        val latitude=lat.toDoubleOrNull();val longitude=lon.toDoubleOrNull()
        val valid=latitude!=null && longitude!=null && latitude.isFinite() && longitude.isFinite() && latitude in -90.0..90.0 && longitude in -180.0..180.0
        AlertDialog(onDismissRequest={editing=null},title={Text(if(index==0) "A — Start" else "B — End")},text={Column {
            OutlinedTextField(lat,{lat=it},label={Text("Latitude (degrees)")},singleLine=true)
            OutlinedTextField(lon,{lon=it},label={Text("Longitude (degrees)")},singleLine=true)
            Text("Latitude −90…90; longitude −180…180",style=MaterialTheme.typography.labelSmall)
        }},confirmButton={TextButton(enabled=valid,onClick={onEdit(index,MeasurePoint(latitude!!,((longitude!!+540)%360)-180));editing=null}) {Text("Apply")}},dismissButton={TextButton(onClick={editing=null}) {Text("Cancel")}})
    }
}
