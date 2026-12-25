package com.nonquest.app.ui.status

import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.TakePicture
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.core.content.FileProvider
import com.nonquest.app.i18n.tr
import com.nonquest.app.status.Crop
import com.nonquest.app.status.MAX_ZOOM
import com.nonquest.app.status.MAX_LINK_CHARS
import com.nonquest.app.status.PhotoShape
import com.nonquest.app.status.StatusDesk
import com.nonquest.app.status.cleanLink
import com.nonquest.app.status.cut
import com.nonquest.app.status.minZoom
import com.nonquest.app.status.moved
import com.nonquest.app.status.outline
import com.nonquest.app.status.png
import com.nonquest.app.status.readPhoto
import com.nonquest.app.status.turned
import com.nonquest.app.status.window
import com.nonquest.app.ui.common.IconAction
import com.nonquest.app.ui.common.WideButton
import java.io.File
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Changes the picture of the status: a new photo, one from the gallery, or a link. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PictureSheet(desk: StatusDesk, image: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var link by remember { mutableStateOf<String?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    fun read(uri: Uri) {
        scope.launch {
            photo = withContext(Dispatchers.IO) { readPhoto(context.contentResolver, uri) }
            problem = if (photo == null) tr("This photo cannot be opened.") else null
        }
    }
    val cameraFile = remember { FileProvider.getUriForFile(context, "${context.packageName}.updates", File(context.cacheDir, "camera").apply { mkdirs() }.resolve("photo.jpg")) }
    val camera = rememberLauncherForActivityResult(TakePicture()) { taken -> if (taken) read(cameraFile) }
    val gallery = rememberLauncherForActivityResult(PickVisualMedia()) { uri -> uri?.let(::read) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        tonalElevation = 0.dp
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(tr("Picture"), Modifier.padding(horizontal = 20.dp, vertical = 8.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            val taken = photo
            val typed = link
            when {
                taken != null -> EditStep(taken) { desk.usePhoto(it); onDismiss() }
                typed != null -> LinkStep(typed, { link = it }) { desk.setImage(it); onDismiss() }
                else -> {
                    Choice(Icons.Outlined.PhotoCamera, tr("Take a photo")) {
                        problem = try {
                            camera.launch(cameraFile)
                            null
                        } catch (_: ActivityNotFoundException) {
                            tr("This phone has no camera app.")
                        }
                    }
                    Choice(Icons.Outlined.PhotoLibrary, tr("Choose from the gallery")) { gallery.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }
                    Choice(Icons.Outlined.Link, tr("Use a link")) { link = image.takeIf { cleanLink(it) != null }.orEmpty() }
                    if (image.isNotBlank()) Choice(Icons.Outlined.DeleteOutline, tr("Remove the picture")) { desk.setImage(""); onDismiss() }
                }
            }
            problem?.let { Text(it, Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
private fun Choice(icon: ImageVector, label: String, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 15.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)
) {
    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(24.dp))
    Text(label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
}

/** Drag and pinch the photo itself. The small pictures show the same cut in each shape. */
@Composable
private fun EditStep(start: Bitmap, onUse: (ByteArray) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var photo by remember { mutableStateOf(start) }
    var crop by remember { mutableStateOf(Crop()) }
    var shape by remember { mutableStateOf(PhotoShape.SQUARE) }
    var working by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Framed(
            photo, crop, shape,
            Modifier.size(260.dp).clip(RoundedCornerShape(24.dp)).background(scheme.surfaceContainer).pointerInput(photo) {
                detectTransformGestures { _, pan, zoom, _ -> crop = crop.moved(pan.x / size.width, pan.y / size.height, zoom, photo.width, photo.height) }
            }
        )
        Text(tr("Drag to move, pinch to zoom."), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val least = minZoom(photo.width, photo.height)
            val zoomLabel = tr("Zoom")
            Slider(
                // Equal steps on the slider feel like equal steps of zoom.
                value = ln(crop.zoom / least) / ln(MAX_ZOOM / least),
                onValueChange = { crop = crop.moved(0f, 0f, least * (MAX_ZOOM / least).pow(it) / crop.zoom, photo.width, photo.height) },
                modifier = Modifier.weight(1f).semantics { contentDescription = zoomLabel }
            )
            IconAction(Icons.AutoMirrored.Rounded.RotateRight, tr("Turn")) {
                photo = photo.turned(90f)
                crop = Crop()
            }
        }
        Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PhotoShape.entries.forEach { choice ->
                val label = tr(choice.label)
                Framed(
                    photo, crop, choice,
                    Modifier.size(60.dp).clip(RoundedCornerShape(14.dp)).background(scheme.surfaceContainer)
                        .border(2.dp, if (choice == shape) scheme.primary else scheme.surfaceContainer, RoundedCornerShape(14.dp))
                        .selectable(choice == shape, role = Role.RadioButton) { shape = choice }.semantics { contentDescription = label }.padding(8.dp)
                )
            }
        }
        Text(tr("Discord shows only pictures from the internet, so this photo goes to catbox.moe. Anyone with its link can open it, and nonquest cannot delete it later."), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        WideButton(tr("Upload and use"), enabled = !working) {
            working = true
            scope.launch { onUse(withContext(Dispatchers.Default) { photo.cut(crop, shape).png() }) }
        }
    }
}

@Composable
private fun Framed(photo: Bitmap, crop: Crop, shape: PhotoShape, modifier: Modifier) {
    val image = remember(photo) { photo.asImageBitmap() }
    Canvas(modifier) {
        val window = crop.window(photo.width, photo.height)
        val scale = size.width / window.side
        clipPath(outline(shape, size.width).asComposePath()) {
            drawImage(
                image, dstOffset = IntOffset((-window.left * scale).roundToInt(), (-window.top * scale).roundToInt()),
                dstSize = IntSize((photo.width * scale).roundToInt(), (photo.height * scale).roundToInt())
            )
        }
    }
}

@Composable
private fun LinkStep(value: String, onChange: (String) -> Unit, onUse: (String) -> Unit) = Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
    val clean = cleanLink(value)
    val wrong = value.isNotBlank() && clean == null
    OutlinedTextField(
        value, { onChange(it.take(MAX_LINK_CHARS)) }, Modifier.fillMaxWidth(), label = { Text(tr("Picture link (https)")) }, singleLine = true, isError = wrong, shape = RoundedCornerShape(12.dp),
        supportingText = if (wrong) ({ Text(tr("Use a full link that starts with https.")) }) else null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
    )
    WideButton(tr("Use this link"), enabled = clean != null) { clean?.let(onUse) }
}
