package app.grindquest.desktop

import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.WinReg
import com.sun.jna.ptr.IntByReference

/** The few things only Windows can do. On any other system they quietly do nothing. */
object Windows {
    val here = System.getProperty("os.name").startsWith("Windows")

    /** The installed program, or null when run from the source code. */
    private val program: String? get() = System.getProperty("jpackage.app-path")

    val canAutostart: Boolean get() = here && program != null

    fun setAutostart(on: Boolean) {
        if (!canAutostart) return
        quietly {
            if (on) {
                Advapi32Util.registryCreateKey(WinReg.HKEY_CURRENT_USER, RUN) // A new Windows account has none. Does nothing when it's there.
                Advapi32Util.registrySetStringValue(WinReg.HKEY_CURRENT_USER, RUN, NAME, "\"$program\" $TRAY_ONLY")
            } else if (Advapi32Util.registryValueExists(WinReg.HKEY_CURRENT_USER, RUN, NAME)) {
                Advapi32Util.registryDeleteValue(WinReg.HKEY_CURRENT_USER, RUN, NAME)
            }
        }
    }

    /** Whether someone turned animations off in Windows. */
    val animationsOff: Boolean by lazy {
        here && quietly {
            val on = IntByReference(1)
            call("user32", "SystemParametersInfoW", GET_ANIMATION, 0, on, 0)
            on.value == 0
        } == true
    }

    /** Colours the title bar like the look. Windows 10 ignores the exact colour. */
    fun colourTitleBar(window: Long, rgb: Int, dark: Boolean) {
        if (!here) return
        quietly {
            val handle = Pointer(window)
            val bgr = (rgb and 0xff shl 16) or (rgb and 0xff00) or (rgb shr 16 and 0xff)
            call("dwmapi", "DwmSetWindowAttribute", handle, DARK_MODE, IntByReference(if (dark) 1 else 0), 4)
            call("dwmapi", "DwmSetWindowAttribute", handle, CAPTION_COLOUR, IntByReference(bgr), 4)
        }
    }

    private fun call(library: String, function: String, vararg args: Any) =
        NativeLibrary.getInstance(library).getFunction(function).invokeInt(args)

    private fun <T> quietly(work: () -> T): T? =
        runCatching(work).onFailure { System.err.println("Windows said no: $it") }.getOrNull()

    const val TRAY_ONLY = "--tray"
    private const val RUN = "Software\\Microsoft\\Windows\\CurrentVersion\\Run"
    private const val NAME = "grindquest"
    private const val GET_ANIMATION = 0x1042
    private const val DARK_MODE = 20
    private const val CAPTION_COLOUR = 35
}
