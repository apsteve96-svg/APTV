package com.aptv.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.cast.MediaRouteButtonFactory
import androidx.mediarouter.app.MediaRouteButton

/**
 * Native Cast device picker backed by Media3's Cast framework.
 * The application initializes CastRuntime before this view is shown.
 */
@Composable
fun AptvCastRouteButton(modifier: Modifier = Modifier, contentDescription: String = "Cast to a device") {
    val context = LocalContext.current
    AndroidView(
        modifier = modifier.size(48.dp),
        factory = { viewContext ->
            MediaRouteButton(viewContext).apply {
                this.contentDescription = contentDescription
                MediaRouteButtonFactory.setUpMediaRouteButton(viewContext, this)
            }
        }
    )
}
