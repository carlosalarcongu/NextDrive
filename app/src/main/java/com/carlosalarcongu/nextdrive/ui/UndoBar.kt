package com.carlosalarcongu.nextdrive.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.carlosalarcongu.nextdrive.ui.theme.LocalReduceMotion
import kotlinx.coroutines.delay

/** Aviso de unos segundos tras mandar algo a la papelera, con el botón para recuperarlo sin buscarlo. */
@Composable
fun UndoBar(viewModel: NextDriveViewModel, modifier: Modifier = Modifier) {
    val undo by viewModel.undo.collectAsState()
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(undo) {
        val u = undo ?: return@LaunchedEffect
        // Quien usa lector de pantalla o necesita más tiempo lo tiene según los ajustes de Android
        delay(accessibility?.calculateRecommendedTimeoutMillis(5000, containsText = true, containsControls = true) ?: 5000)
        viewModel.dismissUndo(u)
    }
    val still = LocalReduceMotion.current
    AnimatedContent(
        undo, modifier, label = "deshacer", contentAlignment = Alignment.BottomCenter,
        transitionSpec = {
            if (still) EnterTransition.None togetherWith ExitTransition.None
            else (fadeIn() + slideInVertically { it }) togetherWith (fadeOut() + slideOutVertically { it }) using null
        }
    ) { u ->
        if (u != null) Surface(
            Modifier.fillMaxWidth().padding(12.dp).semantics { liveRegion = LiveRegionMode.Polite },
            shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 1f), contentColor = MaterialTheme.colorScheme.inverseOnSurface, shadowElevation = 6.dp
        ) {
            Row(Modifier.padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(u.message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = viewModel::undoLast) { Text("DESHACER", color = MaterialTheme.colorScheme.inversePrimary, fontWeight = FontWeight.Bold) }
            }
        }
    }
}
