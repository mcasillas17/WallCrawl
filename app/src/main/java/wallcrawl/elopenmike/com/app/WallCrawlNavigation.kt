package wallcrawl.elopenmike.com.app

import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import wallcrawl.elopenmike.com.R

/**
 * A bottom-navigation destination. [route] is the stable identifier the graph and any saved
 * back stack use; [titleRes] is what the reader sees, so a language change relabels the bar
 * without touching navigation state.
 */
sealed class Screen(val route: String, @StringRes val titleRes: Int, val icon: ImageVector) {
    data object Today : Screen("today", R.string.nav_today, Icons.Default.Home)
    data object Progress :
        Screen("progress", R.string.nav_progress, Icons.AutoMirrored.Filled.TrendingUp)
    data object Exercises :
        Screen("exercises", R.string.nav_exercises, Icons.Default.FitnessCenter)
    data object Profile : Screen("profile", R.string.nav_profile, Icons.Default.Person)

    companion object {
        val bottomNavItems = listOf(Today, Progress, Exercises)
    }
}

object AppRoutes {
    const val WELCOME = "welcome"
    const val ONBOARDING = "onboarding"
    const val PERSONALIZE = "personalize"
    const val TODAY = "today"
    const val PROGRAM = "program"
    const val PROGRESS = "progress"
    const val PROGRESS_ACTIVITY = "progress/activity"
    const val TRENDS = "progress/trends"
    const val MUSCLES = "progress/muscles"
    const val EXERCISES = "exercises"
    const val CUSTOM_EXERCISE_NEW = "custom_exercise/new"
    const val CUSTOM_EXERCISE_EDIT = "custom_exercise/{exerciseId}"
    const val CONDITION_REFERENCE = "condition_reference"
    const val PROFILE = "profile"
    const val ACTIVE_WORKOUT = "workout_active/{sessionId}"
    const val WORKOUT_TEMPLATES = "workout_templates"
    const val TEMPLATE_NEW = "workout_template/new"
    const val TEMPLATE_EDIT = "workout_template/{templateId}"
    const val HISTORY = "history"
    const val HISTORY_DETAIL = "history/{sessionId}"
    const val CREDITS = "credits"

    fun activeWorkout(sessionId: String) = "workout_active/${Uri.encode(sessionId)}"
    fun editCustomExercise(exerciseId: String) = "custom_exercise/${Uri.encode(exerciseId)}"
    fun editTemplate(templateId: String) = "workout_template/$templateId"
    fun historyDetail(sessionId: String) = "history/${Uri.encode(sessionId)}"
}
