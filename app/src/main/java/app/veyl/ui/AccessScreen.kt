package app.veyl.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.veyl.core.AccessEntry
import app.veyl.core.AccessKind
import app.veyl.core.AccessReview
import app.veyl.core.AppAccess
import app.veyl.core.ReviewItem
import app.veyl.ui.theme.Sev

fun AccessKind.icon(): ImageVector = when (this) {
    AccessKind.LOCATION -> Icons.Rounded.LocationOn
    AccessKind.CAMERA -> Icons.Rounded.CameraAlt
    AccessKind.MIC -> Icons.Rounded.Mic
    AccessKind.CONTACTS -> Icons.Rounded.Contacts
    AccessKind.SMS -> Icons.Rounded.Sms
    AccessKind.CALL_LOG -> Icons.Rounded.History
    AccessKind.PHOTOS -> Icons.Rounded.Photo
}

/** Opens a Settings page; Settings scrolls to and highlights [FixTarget.highlight] where it supports it. */
fun guidedIntent(t: app.veyl.core.FixTarget, data: android.net.Uri? = null): android.content.Intent = android.content.Intent(t.action).apply {
    if (data != null) setData(data)
    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    if (t.highlight != null) {
        putExtra(app.veyl.core.GuidedFix.EXTRA_KEY, t.highlight)
        putExtra(app.veyl.core.GuidedFix.EXTRA_ARGS, android.os.Bundle().apply { putString(app.veyl.core.GuidedFix.EXTRA_KEY, t.highlight) })
    }
}

/** Opens the app's own system page, where Permissions is one tap away (Android lets only the user change another app's access). */
fun openAppSettings(ctx: android.content.Context, pkg: String) {
    runCatching {
        ctx.startActivity(guidedIntent(app.veyl.core.FixTarget(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app.veyl.core.GuidedFix.APP_PERMISSIONS_KEY), Uri.parse("package:$pkg")))
    }
}

/** Timeline card: how many apps can reach your private data. A tile opens that kind; the rest opens the full list. */
