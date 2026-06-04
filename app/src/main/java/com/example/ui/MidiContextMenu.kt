package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LoopixTheme

@Composable
fun MidiContextMenu(
    onLegato: () -> Unit,
    onSetLength: (Double) -> Unit,
    onSnapToScale: () -> Unit,
    onQuantize: () -> Unit,
    onHumanize: () -> Unit,
    onSplit: () -> Unit,
    onSelectAll: () -> Unit,
    onTranspose: (Int) -> Unit,
    onCopy: () -> Unit,
    onPaste: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(200.dp)
            .heightIn(max = 300.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(LoopixTheme.colors.panelBackground)
            .padding(12.dp)
            .verticalScroll(androidx.compose.foundation.rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        MenuAction("Undo", onUndo)
        MenuAction("Redo", onRedo)
        MenuAction("Copy", onCopy)
        MenuAction("Paste", onPaste)
        MenuAction("Duplicate", onDuplicate)
        MenuAction("Delete", onDelete)
        MenuAction("Select All", onSelectAll)
        MenuAction("Quantize", onQuantize)
        MenuAction("Humanize", onHumanize)
        MenuAction("Legato", onLegato)
        MenuAction("Split", onSplit)
        MenuAction("Transpose Up (+12)", { onTranspose(12) })
        MenuAction("Transpose Down (-12)", { onTranspose(-12) })
        MenuAction("Transpose Up (+1)", { onTranspose(1) })
        MenuAction("Transpose Down (-1)", { onTranspose(-1) })
        MenuAction("Set Length 1/16", { onSetLength(0.25) })
        MenuAction("Set Length 1/8", { onSetLength(0.5) })
        MenuAction("Set Length 1/4", { onSetLength(1.0) })
    }
}

@Composable
private fun MenuAction(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        color = LoopixTheme.colors.textPrimary,
        fontSize = 14.sp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 4.dp)
    )
}
