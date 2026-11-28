package mx.edu.utez.bibliotecanfc.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun RemovableCoverPreview(
    modifier: Modifier,
    onRemove: () -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    Box(modifier = modifier) {
        content()
        IconButton(
            onClick = onRemove,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(3.dp)
                .size(32.dp)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f), CircleShape)
        ) {
            Icon(
                Icons.Default.Close,
                contentDescription = "Quitar portada",
                tint = MaterialTheme.colorScheme.error
            )
        }
    }
}
