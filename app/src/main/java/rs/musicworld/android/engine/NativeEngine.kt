package rs.musicworld.android.engine

object NativeEngine {
    const val SCREEN_WIDTH = 240
    const val SCREEN_HEIGHT = 400
    const val RGB565_BYTES = SCREEN_WIDTH * SCREEN_HEIGHT * 2

    const val TOUCH_DOWN = 0
    const val TOUCH_MOVE = 1
    const val TOUCH_UP = 2

    const val FLAG_EXIT_REQUESTED = 1 shl 0
    const val FLAG_IS_PAUSED = 1 shl 1
    const val FLAG_IS_GAMEPLAY = 1 shl 2
    const val FLAG_VIBRATE_PULSE = 1 shl 3

    init {
        System.loadLibrary("mw_android")
    }

    external fun nativeValidatePxo(pxoPath: String): String

    /**
     * Extracts Music World from phone firmware files (MPEH.fls, CUST .dfat). Writes
     * `outDir/MusicWorld.pxo` and, if [renderMusic], phone-exact tracks into [musicDir].
     * Returns "OK\n<report>" or "ERR\n<report>". Long-running: call off the main thread.
     */
    external fun nativeImportFirmware(
        paths: Array<String>,
        outDir: String,
        musicDir: String,
        renderMusic: Boolean,
    ): String

    /** Progress of [nativeImportFirmware] in permille (0..1000). */
    external fun nativeImportProgress(): Int

    /** Happy Tuney sprites decoded from the user's game: `[count, (w, h, ARGB…)…]`, or null. */
    external fun nativeMascotSprites(pxoPath: String): IntArray?

    external fun nativeCreate(
        pxoPath: String,
        sf2Path: String?,
        musicDir: String?,
        soundsDir: String?,
        savePath: String,
        unlockAll: Boolean,
        midiOnly: Boolean,
    ): Long

    external fun nativeDestroy(handle: Long)

    external fun nativeStepAndRenderRgb565(
        handle: Long,
        dtMs: Double,
        outRgb565: ByteArray,
    ): Int

    external fun nativeRenderAudio(handle: Long, outPcm: ShortArray): Int

    external fun nativeTouch(handle: Long, action: Int, x: Int, y: Int)

    external fun nativeTogglePause(handle: Long)

    external fun nativeSetVolume(handle: Long, vol: Int)

    external fun nativeSetUnlockAll(handle: Long, unlock: Boolean)

    external fun nativeDjLaneKey(handle: Long, lane: Int)

    external fun nativeFlacTrackCount(handle: Long): Int

    external fun nativeHasSoundfont(handle: Long): Boolean
}
