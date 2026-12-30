package com.ofetv.app

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ofetv.core.data.analytics.AnalyticsTracker
import com.ofetv.core.player.LocalInPictureInPictureMode
import com.ofetv.core.player.LocalPipHostController
import com.ofetv.core.player.PipHostController
import com.ofetv.feature.mobile.MobileAppShell
import com.ofetv.feature.tv.TvAppShell
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    @Inject
    lateinit var analyticsTracker: AnalyticsTracker

    private var inPipMode by mutableStateOf(false)
    private val pipHostController = PipHostController()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val isTv = isTelevisionDevice()
        analyticsTracker.trackAppOpened(if (isTv) "tv" else "mobile")
        if (!isTv) {
            enableEdgeToEdge()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            inPipMode = isInPictureInPictureMode
        }

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()

            CompositionLocalProvider(
                LocalInPictureInPictureMode provides inPipMode,
                LocalPipHostController provides pipHostController,
            ) {
                if (state.isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF020617)),
                    )
                } else if (isTv) {
                    TvAppShell(
                        disclaimerAccepted = state.disclaimerAccepted,
                        onAcceptDisclaimer = viewModel::acceptDisclaimer,
                    )
                } else {
                    MobileAppShell(
                        disclaimerAccepted = state.disclaimerAccepted,
                        onAcceptDisclaimer = viewModel::acceptDisclaimer,
                    )
                }
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPipMode = isInPictureInPictureMode
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        pipHostController.dispatchUserLeaveHint()
    }

    private fun isTelevisionDevice(): Boolean {
        val uiModeManager = getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        val isTvUiMode = uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
        val hasLeanback = packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        return isTvUiMode || hasLeanback
    }
}
