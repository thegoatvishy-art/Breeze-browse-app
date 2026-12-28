package app.breeze.browser.ui.components

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.breeze.browser.R
import app.breeze.browser.data.BrowserProfile
import app.breeze.browser.data.DEFAULT_PROFILE_AVATARS
import app.breeze.browser.data.PROFILE_ACCENT_COLORS
import app.breeze.browser.data.PROFILE_WALLPAPER_PRESETS
import app.breeze.browser.data.ProfileMediaHelper
import kotlinx.coroutines.launch

fun profileAvatarDrawableRes(avatarId: String): Int? = when (avatarId) {
    "avatar_fox" -> R.drawable.ic_avatar_01_fox
    "avatar_cat" -> R.drawable.ic_avatar_02_cat
    "avatar_owl" -> R.drawable.ic_avatar_03_owl
    "avatar_astronaut" -> R.drawable.ic_avatar_04_astronaut
    "avatar_robot" -> R.drawable.ic_avatar_05_robot
    "avatar_mountain" -> R.drawable.ic_avatar_06_mountain
    "avatar_coffee" -> R.drawable.ic_avatar_07_coffee
    "avatar_leaf" -> R.drawable.ic_avatar_08_leaf
    "avatar_camera" -> R.drawable.ic_avatar_09_camera
    "avatar_music" -> R.drawable.ic_avatar_10_music
    else -> null
}

@Composable
fun ProfileAvatarBadge(
    profile: BrowserProfile,
    size: Dp = 36.dp,
    showLockBadge: Boolean = false,
    modifier: Modifier = Modifier
) {
    val sizePx = with(LocalDensity.current) { size.roundToPx().coerceAtLeast(64) * 2 }
    val customBitmap by produceState<Bitmap?>(initialValue = null, profile.customDpPath, sizePx) {
        value = if (profile.customDpPath.isNotBlank()) {
            ProfileMediaHelper.decodeBitmap(profile.customDpPath, sizePx)
        } else {
            null
        }
    }
    val vectorRes = remember(profile.avatarId) { profileAvatarDrawableRes(profile.avatarId) }
    val accent = Color(profile.accentHex)

    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center
        ) {
            val avatarBitmap = customBitmap
            when {
                avatarBitmap != null -> {
                    Image(
                        bitmap = avatarBitmap.asImageBitmap(),
                        contentDescription = "${profile.label} profile picture",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                vectorRes != null -> {
                    Image(
                        painter = painterResource(vectorRes),
                        contentDescription = "${profile.label} avatar",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                else -> {
                    Text(
                        text = profile.badge.ifBlank { profile.label.take(1).uppercase() },
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        fontSize = (size.value * 0.42f).sp
                    )
                }
            }
        }
        if (showLockBadge && profile.isLocked) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .size(16.dp)
                    .align(Alignment.BottomEnd)
                    .offset(x = 2.dp, y = 2.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Locked",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(10.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun ProfileSwitcherDialog(
    profiles: List<BrowserProfile>,
    activeProfile: BrowserProfile,
    onDismiss: () -> Unit,
    onSelectProfile: (BrowserProfile) -> Unit,
    onCreateProfile: () -> Unit,
    onManageProfiles: () -> Unit,
    isGuestSession: Boolean = false,
    onEnterGuest: (() -> Unit)? = null,
    onExitGuest: (() -> Unit)? = null
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Switch profile", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold))
                IconButton(onClick = { onDismiss(); onManageProfiles() }) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Manage profiles",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                profiles.forEach { p ->
                    val selected = p.id == activeProfile.id
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable {
                                onDismiss()
                                onSelectProfile(p)
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ProfileAvatarBadge(profile = p, size = 40.dp, showLockBadge = true)
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = p.label,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (p.isLocked) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lock,
                                            contentDescription = "Locked",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = p.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Active",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onCreateProfile()
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("New profile")
                }
                if (isGuestSession && onExitGuest != null) {
                    Button(
                        onClick = {
                            onDismiss()
                            onExitGuest()
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_switcher_exit_guest_button")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Exit Guest")
                    }
                } else if (!isGuestSession && onEnterGuest != null) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onEnterGuest()
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_switcher_guest_button")
                    ) {
                        ProfileAvatarBadge(profile = BrowserProfile.GUEST, size = 18.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Browse as Guest")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileEditorDialog(
    existingProfile: BrowserProfile?,
    canDelete: Boolean,
    defaultNewWallpaperPreset: String = "aurora",
    onDismiss: () -> Unit,
    onSave: (BrowserProfile) -> Unit,
    onDelete: ((BrowserProfile) -> Unit)? = null,
    onNotify: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isNew = existingProfile == null
    val stableId = remember(existingProfile?.id) {
        existingProfile?.id ?: "profile_${System.currentTimeMillis()}"
    }

    var label by remember(existingProfile?.id) { mutableStateOf(existingProfile?.label.orEmpty()) }
    var description by remember(existingProfile?.id) { mutableStateOf(existingProfile?.description ?: "Isolated browsing profile") }
    var accentHex by remember(existingProfile?.id) { mutableLongStateOf(existingProfile?.accentHex ?: PROFILE_ACCENT_COLORS.first()) }
    var avatarId by remember(existingProfile?.id) { mutableStateOf(existingProfile?.avatarId ?: DEFAULT_PROFILE_AVATARS.first().id) }
    var customDpPath by remember(existingProfile?.id) { mutableStateOf(existingProfile?.customDpPath.orEmpty()) }
    var isLocked by remember(existingProfile?.id) { mutableStateOf(existingProfile?.isLocked ?: false) }
    var wallpaperPath by remember(existingProfile?.id) { mutableStateOf(existingProfile?.wallpaperPath.orEmpty()) }
    var wallpaperPreset by remember(existingProfile?.id) {
        mutableStateOf(
            if (isNew) defaultNewWallpaperPreset
            else existingProfile?.wallpaperPreset.orEmpty().ifBlank { "none" }
        )
    }
    var showDeleteConfirm by remember(existingProfile?.id) { mutableStateOf(false) }
    var mediaError by remember(existingProfile?.id) { mutableStateOf<String?>(null) }

    fun handlePickedDp(uri: Uri?) {
        if (uri == null) return
        mediaError = null
        scope.launch {
            val saved = ProfileMediaHelper.saveProfileDp(context, stableId, uri)
            if (saved != null) {
                customDpPath = saved
            } else {
                val msg = "Couldn't load selected image"
                mediaError = msg
                onNotify(msg)
            }
        }
    }

    fun handlePickedWallpaper(uri: Uri?) {
        if (uri == null) return
        mediaError = null
        scope.launch {
            val saved = ProfileMediaHelper.saveProfileWallpaper(context, stableId, uri)
            if (saved != null) {
                wallpaperPath = saved
                wallpaperPreset = "custom"
            } else {
                val msg = "Couldn't load selected wallpaper"
                mediaError = msg
                onNotify(msg)
            }
        }
    }

    val dpPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? -> handlePickedDp(uri) }

    val dpGetContentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? -> handlePickedDp(uri) }

    val dpOpenDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? -> handlePickedDp(uri) }

    val wallpaperPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? -> handlePickedWallpaper(uri) }

    val wallpaperGetContentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? -> handlePickedWallpaper(uri) }

    val wallpaperOpenDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? -> handlePickedWallpaper(uri) }

    fun launchDpImagePicker() {
        mediaError = null
        val photoPickerReady = runCatching {
            ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)
        }.getOrDefault(false)
        if (photoPickerReady) {
            val launched = runCatching {
                dpPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }.isSuccess
            if (launched) return
        }
        if (runCatching { dpGetContentLauncher.launch("image/*") }.isSuccess) return
        if (runCatching { dpOpenDocLauncher.launch(arrayOf("image/*")) }.isSuccess) return
        val msg = "No photo picker available on this device"
        mediaError = msg
        onNotify(msg)
    }

    fun launchWallpaperImagePicker() {
        mediaError = null
        val photoPickerReady = runCatching {
            ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)
        }.getOrDefault(false)
        if (photoPickerReady) {
            val launched = runCatching {
                wallpaperPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }.isSuccess
            if (launched) return
        }
        if (runCatching { wallpaperGetContentLauncher.launch("image/*") }.isSuccess) return
        if (runCatching { wallpaperOpenDocLauncher.launch(arrayOf("image/*")) }.isSuccess) return
        val msg = "No photo picker available on this device"
        mediaError = msg
        onNotify(msg)
    }

    val previewProfile = BrowserProfile(
        id = stableId,
        label = label.ifBlank { "New Profile" },
        badge = label.trim().take(1).uppercase().ifBlank { "P" },
        description = description,
        accentHex = accentHex,
        avatarId = avatarId,
        customDpPath = customDpPath,
        isLocked = isLocked,
        wallpaperPath = wallpaperPath,
        wallpaperPreset = wallpaperPreset,
        isDefault = existingProfile?.isDefault ?: false
    )

    val previewBgBitmap by produceState<Bitmap?>(initialValue = null, wallpaperPath) {
        value = if (wallpaperPath.isNotBlank()) ProfileMediaHelper.decodeBitmap(wallpaperPath, 600) else null
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        androidx.compose.foundation.layout.BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    androidx.compose.foundation.layout.WindowInsets.systemBars
                        .union(androidx.compose.foundation.layout.WindowInsets.displayCutout)
                ),
            contentAlignment = Alignment.Center
        ) {
            val isLandscape = maxWidth > maxHeight
            val dialogModifier = if (isLandscape) {
                Modifier
                    .widthIn(max = 380.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp)
                    .heightIn(max = (maxHeight - 24.dp).coerceAtLeast(220.dp))
            } else {
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 24.dp)
                    .heightIn(max = 680.dp)
            }
            Surface(
                shape = RoundedCornerShape(if (isLandscape) 24.dp else 28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = dialogModifier
            ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isNew) "Create profile" else "Edit profile",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Live DP + Wallpaper preview card
                    val activePreset = PROFILE_WALLPAPER_PRESETS.firstOrNull { it.id == wallpaperPreset }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(
                                when {
                                    activePreset != null && activePreset.colors.size >= 2 ->
                                        Brush.linearGradient(activePreset.colors.map { Color(it) })
                                    else ->
                                        Brush.linearGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.surfaceContainerHighest,
                                                MaterialTheme.colorScheme.surfaceContainer
                                            )
                                        )
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        previewBgBitmap?.let { bgBmp ->
                            Image(
                                bitmap = bgBmp.asImageBitmap(),
                                contentDescription = "Wallpaper preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.25f))
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.padding(horizontal = 16.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .border(2.dp, Color(accentHex), CircleShape)
                                    .padding(2.dp)
                            ) {
                                ProfileAvatarBadge(profile = previewProfile, size = 56.dp, showLockBadge = true)
                            }
                            Column {
                                Text(
                                    text = previewProfile.label,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (previewBgBitmap != null || (activePreset != null && activePreset.colors.isNotEmpty()))
                                        Color.White else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (isLocked) "PIN / Fingerprint locked" else "Isolated cookies, tabs & settings",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (previewBgBitmap != null || (activePreset != null && activePreset.colors.isNotEmpty()))
                                        Color.White.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Name & Description
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it.take(28) },
                        label = { Text("Profile name") },
                        placeholder = { Text("e.g. Personal, Work, Study") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it.take(64) },
                        label = { Text("Description") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // DP Picker: Custom Photo + 10 Default Avatars
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Profile DP (10 default avatars)",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                            TextButton(
                                onClick = { launchDpImagePicker() }
                            ) {
                                Text("Choose photo")
                            }
                        }
                        mediaError?.let { errText ->
                            Text(
                                text = errText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        // 10 Avatars in 2 rows of 5
                        DEFAULT_PROFILE_AVATARS.chunked(5).forEach { rowAvatars ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                rowAvatars.forEach { option ->
                                    val selected = customDpPath.isBlank() && avatarId == option.id
                                    val resId = profileAvatarDrawableRes(option.id)
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                customDpPath = ""
                                                avatarId = option.id
                                            }
                                            .padding(vertical = 4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(46.dp)
                                                .clip(CircleShape)
                                                .then(
                                                    if (selected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                                    else Modifier
                                                )
                                                .padding(if (selected) 3.dp else 0.dp)
                                        ) {
                                            if (resId != null) {
                                                Image(
                                                    painter = painterResource(resId),
                                                    contentDescription = option.label,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .clip(CircleShape)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = option.label,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = if (selected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                        if (customDpPath.isNotBlank()) {
                            TextButton(
                                onClick = { customDpPath = "" },
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text("Remove custom photo")
                            }
                        }
                    }

                    // Accent color
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Accent color",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            PROFILE_ACCENT_COLORS.forEach { hex ->
                                val selected = accentHex == hex
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color(hex))
                                        .clickable { accentHex = hex },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Selected",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Home Background Wallpaper
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Home background wallpaper",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                            TextButton(
                                onClick = { launchWallpaperImagePicker() }
                            ) {
                                Text("Pick image")
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PROFILE_WALLPAPER_PRESETS.forEach { preset ->
                                val selected = wallpaperPath.isBlank() && wallpaperPreset == preset.id
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        wallpaperPath = ""
                                        wallpaperPreset = preset.id
                                    },
                                    label = { Text(preset.label) },
                                    shape = CircleShape
                                )
                            }
                        }
                        if (wallpaperPath.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    wallpaperPath = ""
                                    wallpaperPreset = "none"
                                },
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text("Remove custom wallpaper")
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // Lock Profile toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Lock profile",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
                            )
                            Text(
                                text = "Require phone PIN or fingerprint when switching to this profile",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isLocked,
                            onCheckedChange = { enable ->
                                if (enable && !ProfileAuthHelper.isDeviceSecure(context)) {
                                    onNotify("Set a phone PIN, pattern, or fingerprint in system Settings first.")
                                } else {
                                    isLocked = enable
                                }
                            }
                        )
                    }
                }

                // Bottom actions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isNew && canDelete && onDelete != null) {
                        TextButton(
                            onClick = { showDeleteConfirm = true },
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Delete")
                        }
                    } else {
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onDismiss) { Text("Cancel") }
                        Button(
                            onClick = {
                                val trimmed = label.trim()
                                if (trimmed.isEmpty()) {
                                    onNotify("Please enter a profile name")
                                } else {
                                    onSave(
                                        previewProfile.copy(
                                            label = trimmed,
                                            badge = trimmed.take(1).uppercase()
                                        )
                                    )
                                    onDismiss()
                                }
                            }
                        ) {
                            Text(if (isNew) "Create" else "Save")
                        }
                    }
                }
            }
        }
        }
    }

    if (showDeleteConfirm && existingProfile != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete \"${existingProfile.label}\"?") },
            text = {
                Text("This permanently deletes this profile's isolated tabs, cookies, logins, bookmarks, history, wallpaper, and settings.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDismiss()
                        onDelete(existingProfile)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun ProfileLockGateOverlay(
    profile: BrowserProfile,
    fallbackProfiles: List<BrowserProfile>,
    onUnlockClick: () -> Unit,
    onSwitchFallback: (BrowserProfile) -> Unit,
    onBrowseAsGuest: (() -> Unit)? = null
) {
    // Consume hardware/gesture Back presses while locked so users cannot dismiss or interact behind the gate.
    BackHandler(enabled = true) { /* Intentionally blocked while profile is locked */ }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("profile_lock_gate_overlay"),
        contentAlignment = Alignment.Center
    ) {
        // Full-screen input barrier positioned behind the lock controls so no taps, swipes, or drags
        // can ever pass through to the browser, HomePage swipe-to-search, toolbars, or Media Grabber.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .pointerInput(Unit) {
                    detectVerticalDragGestures { change, _ -> change.consume() }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, _ -> change.consume() }
                }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                        }
                    }
                }
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ProfileAvatarBadge(profile = profile, size = 84.dp, showLockBadge = true)
            Text(
                text = "${profile.label} is locked",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                textAlign = TextAlign.Center
            )
            Text(
                text = "Unlock with your phone PIN, pattern, or fingerprint to continue.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onUnlockClick,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth(0.75f)
                    .testTag("profile_lock_unlock_button")
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Unlock profile")
            }
            if (fallbackProfiles.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Or switch to:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    fallbackProfiles.take(3).forEach { alt ->
                        FilterChip(
                            selected = false,
                            onClick = { onSwitchFallback(alt) },
                            label = { Text(alt.label) },
                            leadingIcon = { ProfileAvatarBadge(profile = alt, size = 20.dp) },
                            shape = CircleShape
                        )
                    }
                }
            }
            if (onBrowseAsGuest != null) {
                Spacer(modifier = Modifier.height(if (fallbackProfiles.isEmpty()) 8.dp else 2.dp))
                if (fallbackProfiles.isEmpty()) {
                    Text(
                        text = "All profiles are locked. Start a temporary isolated session:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = onBrowseAsGuest,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .testTag("profile_lock_guest_button")
                    ) {
                        ProfileAvatarBadge(profile = BrowserProfile.GUEST, size = 20.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Browse as Guest")
                    }
                } else {
                    OutlinedButton(
                        onClick = onBrowseAsGuest,
                        shape = CircleShape,
                        modifier = Modifier.testTag("profile_lock_guest_button")
                    ) {
                        ProfileAvatarBadge(profile = BrowserProfile.GUEST, size = 18.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Browse as Guest")
                    }
                }
            }
        }
    }
}
