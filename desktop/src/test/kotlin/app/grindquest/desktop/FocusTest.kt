package app.grindquest.desktop

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.window.application
import app.grindquest.core.Look
import app.grindquest.core.MemoryJournal
import app.grindquest.core.Quest
import app.grindquest.ui.BundledFonts
import app.grindquest.ui.LocalFonts
import com.sun.jna.Native
import com.sun.jna.platform.win32.User32
import java.awt.GraphicsEnvironment
import java.awt.MouseInfo
import java.awt.Robot
import java.awt.Window
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.io.File
import javax.imageio.ImageIO
import javax.swing.JFrame
import javax.swing.JTextField
import javax.swing.SwingUtilities
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.awaitCancellation

/** On a real Windows desktop: someone is typing, the reminder appears, and typing goes on. */
class FocusTest {
    private val robot = Robot().apply { autoDelay = 40 }

    @Test fun `the reminder never takes the keyboard, and its button still works`() {
        if (!Windows.here) return println("Only means something on Windows")
        val field = JTextField(30)
        SwingUtilities.invokeAndWait {
            JFrame("typing here").apply { add(field); pack(); setLocation(100, 100); isVisible = true; toFront() }
        }
        waitFor("the typing window is on the screen") { field.isShowing }
        robot.waitForIdle()
        click(on(field).let { it.first + 40 to it.second + 10 })
        waitFor("a click gives the typing window the keyboard") { field.isFocusOwner }
        type(KeyEvent.VK_A)
        waitFor("the typing window has the keyboard") { field.text == "a" }

        val today = Quest(MemoryJournal(), "test").today()
        val look = mutableStateOf<Look?>(null)
        var drunk = 0
        thread(isDaemon = true) {
            application(exitProcessOnExit = false) {
                // Without this the application ends as soon as the first reminder closes.
                LaunchedEffect(Unit) { awaitCancellation() }
                CompositionLocalProvider(LocalFonts provides BundledFonts) {
                    look.value?.let { ReminderWindow(it, today, { drunk++; look.value = null }, { look.value = null }) }
                }
            }
        }
        Look.entries.forEachIndexed { index, each ->
            SwingUtilities.invokeAndWait { look.value = each }
            waitFor("the $each reminder is on the screen") { reminder() != null }
            Thread.sleep(1200)
            val window = reminder()!!
            assertTrue(window.isAlwaysOnTop)
            assertFalse(window.isFocused)
            type(KeyEvent.VK_B)
            waitFor("typing goes on with $each open") { field.text.count { it == 'b' } == index + 1 }
            File("build/reminders").mkdirs()
            ImageIO.write(robot.createScreenCapture(window.bounds), "png", File("build/reminders/${each.id}.png"))

            click(window.x + window.width * 35 / 100 to window.y + window.height * 78 / 100)
            waitFor("the $each button logs the glass") { drunk == index + 1 }
            assertTrue(field.isFocusOwner, "the click on $each took the keyboard")
        }
        assertEquals("abbb", field.text)
    }

    private fun reminder() = Window.getWindows().firstOrNull { it.isVisible && it is java.awt.Dialog && it.title == "grindquest reminder" }
    private fun on(field: JTextField) = field.locationOnScreen.let { it.x to it.y }
    private fun type(key: Int) { robot.keyPress(key); robot.keyRelease(key) }
    private fun click(at: Pair<Int, Int>) {
        robot.mouseMove(at.first, at.second)
        robot.mousePress(InputEvent.BUTTON1_DOWN_MASK)
        robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK)
    }
    /** What the desktop looked like when a wait failed, since nobody is watching it. */
    private fun scene(): String {
        val title = CharArray(200)
        User32.INSTANCE.GetWindowText(User32.INSTANCE.GetForegroundWindow(), title, title.size)
        val windows = Window.getWindows().joinToString { "${it.javaClass.simpleName} visible=${it.isVisible} focused=${it.isFocused} ${it.bounds}" }
        val screen = GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
        return "In front: '${Native.toString(title)}', windows: $windows, mouse: ${MouseInfo.getPointerInfo()?.location}, screen: $screen"
    }
    private fun waitFor(what: String, done: () -> Boolean) {
        val until = System.currentTimeMillis() + 15_000
        while (!done()) { check(System.currentTimeMillis() < until) { "Waited in vain: $what. ${scene()}" }; Thread.sleep(50) }
    }
}
