package wallcrawl.elopenmike.com.core.ui.components

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.compositionLocalOf

/**
 * App-level [SnackbarHostState] provided by the root scaffold so screens can show transient
 * confirmations and Undo actions without competing scaffold hosts.
 */
val LocalSnackbarHostState = compositionLocalOf<SnackbarHostState?> { null }
