package de.j4velin.pedometer.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performTouchInput
import de.j4velin.pedometer.gps.Mode
import de.j4velin.pedometer.gps.MotionStore
import de.j4velin.pedometer.ui.journal.FixTags
import de.j4velin.pedometer.gps.TrackStore
import de.j4velin.pedometer.ui.journal.JournalActivity
import de.j4velin.pedometer.ui.journal.WalkActivity
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

/** The list of walks, and a walk's own screen */
@OptIn(ExperimentalTestApi::class)
class JournalTest : ScreenTest() {

    /** 10 minutes northwards at 1.1 m/s, a point every 10 s, starting at 15:00 on [day3] */
    private fun givenAfternoonWalk() {
        val start = millis(day3, 15, 0)
        TrackStore(context).use { store ->
            repeat(61) { store.add(start + it * 10_000L, 23.76 + it * 0.0001, 90.43, Mode.WALKING) }
        }
    }

    @Test
    fun walksAreListedAndOpenTheirOwnScreen() {
        at(day3, 16, 0)
        givenAfternoonWalk()

        val journal = Robolectric.buildActivity(JournalActivity::class.java).setup()
        compose.waitUntilAtLeastOneExists(hasTestTag(JournalActivity.WALK_TAG), 5000)
        compose.onNodeWithText("Afternoon walk").assertExists()
        compose.onNodeWithText("0.67 km in 10 min · 4.0 km/h").assertExists()

        compose.onNodeWithTag(JournalActivity.WALK_TAG).performClick()
        val opened = shadowOf(journal.get()).nextStartedActivity
        assertEquals(WalkActivity::class.java.name, opened.component?.className)
        journal.pause().stop().destroy()

        val walk = Robolectric.buildActivity(WalkActivity::class.java, opened).setup()
        compose.waitUntilAtLeastOneExists(hasTestTag(WalkActivity.CHART_TAG), 5000)
        compose.onNodeWithText("Afternoon walk").assertExists()
        compose.waitUntilAtLeastOneExists(hasText("Moving time"), 1000)
        compose.onNodeWithText("14:59 /km").assertExists()
        walk.pause().stop().destroy()
    }

    /** 3 minutes by vehicle at 5.5 m/s, from 17:00 on [day3] */
    private fun givenEveningRide() {
        val start = millis(day3, 17, 0)
        TrackStore(context).use { store ->
            repeat(91) { store.add(start + it * 2000L, 23.80 + it * 0.0001, 90.43, Mode.VEHICLE) }
        }
    }

    @Test
    fun theJournalTabListsWalksAndRides() {
        at(day3, 18, 0)
        givenAfternoonWalk()
        givenEveningRide()

        overview()
        compose.onNodeWithTag(MainActivity.JOURNAL).performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag(JournalActivity.RIDE_TAG), 5000)
        compose.onNodeWithText("Evening ride").assertExists()
        compose.onNodeWithText("Afternoon walk").assertExists()
    }

    @Test
    fun aRideThatWasAWalkMovesOverAndRemovingCanBeUndone() {
        at(day3, 18, 0)
        // a slow rickshaw at 8 km/h, taken for a ride
        val start = millis(day3, 17, 0)
        TrackStore(context).use { store ->
            repeat(91) { store.add(start + it * 5000L, 23.80 + it * 0.0001, 90.43, Mode.VEHICLE) }
        }
        overview()
        compose.onNodeWithTag(MainActivity.JOURNAL).performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag(JournalActivity.RIDE_TAG), 5000)

        // a long press asks what was wrong: it was a walk
        compose.onNodeWithTag(JournalActivity.RIDE_TAG).performTouchInput { longClick() }
        compose.onNodeWithTag(FixTags.RELABEL).performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag(JournalActivity.WALK_TAG), 5000)
        assertEquals(1, MotionStore(context).limits.corrections)

        // removing it, and changing one's mind
        compose.onNodeWithTag(JournalActivity.WALK_TAG).performTouchInput { longClick() }
        compose.onNodeWithTag(FixTags.REMOVE).performClick()
        compose.waitUntilDoesNotExist(hasTestTag(JournalActivity.WALK_TAG), 5000)
        compose.onNodeWithText("Undo").performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag(JournalActivity.WALK_TAG), 5000)
    }
}
