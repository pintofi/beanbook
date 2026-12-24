package io.github.pintofi.beanbook.app

import android.app.Activity
import android.content.res.Resources
import android.graphics.drawable.ColorDrawable
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.toArgb
import io.github.pintofi.beanbook.app.ui.theme.DarkColours
import io.github.pintofi.beanbook.app.ui.theme.LightColours
import io.github.pintofi.beanbook.app.ui.theme.ThemeChoice
import io.github.pintofi.beanbook.app.ui.theme.onBlack

/**
 * What is drawn before Compose follows the theme chosen here. From Android 12 the system keeps the splash theme
 * named to it and uses it from the next launch; on every version the window's own ground is set now.
 */
@Composable
internal fun Activity.StartupTheme(choice: ThemeChoice) {
    LaunchedEffect(choice) {
        val ground = when (choice) {
            ThemeChoice.LIGHT -> LightColours.background
            ThemeChoice.DARK -> DarkColours.background
            ThemeChoice.BLACK -> DarkColours.onBlack().background
            // The resources already follow the system.
            ThemeChoice.SYSTEM -> null
        }
        ground?.let { window.setBackgroundDrawable(ColorDrawable(it.toArgb())) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setSplashScreenTheme(
                when (choice) {
                    ThemeChoice.LIGHT -> R.style.Theme_Beancount_Light
                    ThemeChoice.DARK -> R.style.Theme_Beancount_Dark
                    ThemeChoice.BLACK -> R.style.Theme_Beancount_Black
                    ThemeChoice.SYSTEM -> Resources.ID_NULL
                },
            )
        }
    }
}
