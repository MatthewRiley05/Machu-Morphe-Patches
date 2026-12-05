package io.github.matthewriley05.machu.patches.marswallpaper

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.InstructionLocation.MatchAfterImmediately
import app.morphe.patcher.fieldAccess
import app.morphe.patcher.literal
import app.morphe.patcher.methodCall
import app.morphe.patcher.opcode
import app.morphe.patcher.string
import com.android.tools.smali.dexlib2.Opcode

// Official Unity builds (ALPHA-2.6.574) extend SuperWallpaper.
internal const val BASE_SUPER_WALLPAPER =
    "Lcom/miui/miwallpaper/basesuperwallpaper/SuperWallpaper;"
internal const val BASE_SUPER_ENGINE =
    "Lcom/miui/miwallpaper/basesuperwallpaper/SuperWallpaper\$SuperWallpaperEngine;"
internal const val MARS_SUPER_WALLPAPER =
    "Lcom/miui/miwallpaper/mars/superwallpaper/MarsSuperWallpaper;"

private const val DISPLAY_UTILS =
    "Lcom/miui/miwallpaper/baselib/utils/DisplayUtils;"
private const val HANDLER = "Landroid/os/Handler;"
private const val INTENT_FILTER = "Landroid/content/IntentFilter;"

// MIUI framework dependencies that do not exist on AOSP.
private const val MIUI_WALLPAPER_MANAGER =
    "Lcom/miui/miwallpaper/MiuiWallpaperManager;"
private const val WALLPAPER_AUTHORITY_UTILS =
    "Lcom/miui/miwallpaper/baselib/utils/WallpaperAuthorityUtils;"
private const val COMMON_UTILS =
    "Lcom/miui/miwallpaper/baselib/utils/CommonUtils;"
private const val AOD_UTILS =
    "Lcom/miui/miwallpaper/baselib/utils/AodUtils;"
internal const val MIUI_BUILD = "Lmiui/os/Build;"
private const val MIUI_FEATURE_PARSER = "Lmiui/util/FeatureParser;"
private const val MIUI_SETTINGS_SYSTEM = "Landroid/provider/MiuiSettings\$System;"
internal const val SETTINGS_GLOBAL = "Landroid/provider/Settings\$Global;"
private const val WEATHER_UTILS_ASYNC =
    "Lcom/miui/miwallpaper/baselib/utils/WeatherUtils\$1;"
private const val SUPER_WALLPAPER_UTILS =
    "Lcom/miui/miwallpaper/basesuperwallpaper/SuperWallpaperUtils;"
private const val DARK_MODE_CALLBACK =
    "Lcom/miui/miwallpaper/UIDarkModeHelper\$CallBack;"
private const val CONTEXT = "Landroid/content/Context;"

private val ON_RECEIVE_PARAMETERS = listOf(
    "Landroid/content/Context;",
    "Landroid/content/Intent;",
)

// ---------------------------------------------------------------------------
// Pause delays (Unity builds ALPHA-2.6.574)
// ---------------------------------------------------------------------------

/**
 * `SuperWallpaper.getDeskPauseDelay()` returns the 5 second delay used before
 * pausing the Unity renderer.
 */
internal object UnityDeskPauseDelayFingerprint : Fingerprint(
    definingClass = BASE_SUPER_WALLPAPER,
    name = "getDeskPauseDelay",
    returnType = "I",
    parameters = emptyList(),
    filters = listOf(literal(5000)),
)

/**
 * `SuperWallpaper.getWallPaperAod2LockPauseDelay()` returns the 5 second delay
 * used before pausing the Unity renderer.
 */
internal object UnityAod2LockPauseDelayFingerprint : Fingerprint(
    definingClass = BASE_SUPER_WALLPAPER,
    name = "getWallPaperAod2LockPauseDelay",
    returnType = "I",
    parameters = emptyList(),
    filters = listOf(literal(5000)),
)

/**
 * `SuperWallpaper.getWallPaperOffsetDelay()` returns the 5 second delay used
 * before pausing the Unity renderer.
 */
internal object UnityWallPaperOffsetDelayFingerprint : Fingerprint(
    definingClass = BASE_SUPER_WALLPAPER,
    name = "getWallPaperOffsetDelay",
    returnType = "I",
    parameters = emptyList(),
    filters = listOf(literal(5000)),
)

/**
 * `SuperWallpaper.sendInitBlockPause()` schedules `MSG_UNITY_PAUSE` 5 seconds
 * after initialization when `mInited` is already true.
 */
internal object UnitySendInitBlockPauseFingerprint : Fingerprint(
    definingClass = BASE_SUPER_WALLPAPER,
    name = "sendInitBlockPause",
    returnType = "V",
    parameters = emptyList(),
    filters = listOf(literal(5000)),
)

/**
 * The worker thread spawned by `sendInitBlockPause()` schedules `MSG_UNITY_PAUSE`
 * 5 seconds after `mInited` becomes true.
 */
internal object UnityInitBlockRunnablePauseFingerprint : Fingerprint(
    interfaces = listOf("Ljava/lang/Runnable;"),
    name = "run",
    returnType = "V",
    parameters = emptyList(),
    filters = listOf(
        methodCall(
            definingClass = BASE_SUPER_WALLPAPER,
            name = "access\$3100",
            returnType = "Z",
        ),
        literal(5000),
    ),
)

/**
 * `SuperWallpaper$1.onDarkModeChanged()` schedules `MSG_UNITY_PAUSE` 5 seconds
 * after switching day/night mode.
 */
internal object UnityDarkModeCallbackPauseFingerprint : Fingerprint(
    interfaces = listOf(DARK_MODE_CALLBACK),
    name = "onDarkModeChanged",
    returnType = "V",
    parameters = listOf("Z"),
    filters = listOf(literal(5000)),
)

/**
 * `SuperWallpaperEngine.onCommand("action_land")` schedules `MSG_UNITY_PAUSE`
 * with a hardcoded 5 second delay.
 */
internal object UnityActionLandPauseFingerprint : Fingerprint(
    definingClass = BASE_SUPER_ENGINE,
    name = "onCommand",
    returnType = "Landroid/os/Bundle;",
    parameters = listOf(
        "Ljava/lang/String;",
        "I",
        "I",
        "I",
        "Landroid/os/Bundle;",
        "Z",
    ),
    filters = listOf(
        string("action_land"),
        literal(5000),
    ),
)

// ---------------------------------------------------------------------------
// Unlock animation (USER_PRESENT on Android 14+)
// ---------------------------------------------------------------------------

/**
 * On Android 14+, `USE_COMMAND_NOTIFICATION` skips registering
 * `ACTION_USER_PRESENT` on the broadcast receiver, expecting SystemUI's
 * privileged `keyguardgoingaway` command instead. Register `USER_PRESENT`
 * unconditionally after `AOD_PREVIEW`.
 */
internal object UnityUserPresentIntentFilterFingerprint : Fingerprint(
    definingClass = BASE_SUPER_WALLPAPER,
    name = "onCreate",
    returnType = "V",
    parameters = emptyList(),
    filters = listOf(
        string("miui.miwallpaper.action.AOD_PREVIEW"),
        methodCall(
            definingClass = INTENT_FILTER,
            name = "addAction",
            parameters = listOf("Ljava/lang/String;"),
            returnType = "V",
            location = MatchAfterImmediately(),
        ),
    ),
)

/**
 * The `USER_PRESENT` branch of the broadcast receiver returns early when
 * `USE_COMMAND_NOTIFICATION` is true or when `mIsPreview` is set.
 */
internal object UnityUserPresentBranchFingerprint : Fingerprint(
    superclass = "Landroid/content/BroadcastReceiver;",
    name = "onReceive",
    returnType = "V",
    parameters = ON_RECEIVE_PARAMETERS,
    filters = listOf(
        string("android.intent.action.USER_PRESENT"),
        methodCall(
            definingClass = BASE_SUPER_WALLPAPER,
            name = "access\$1400",
            returnType = "Z",
        ),
        opcode(Opcode.IF_NEZ),
        methodCall(
            definingClass = BASE_SUPER_WALLPAPER,
            name = "access\$000",
            returnType = "Z",
        ),
        opcode(Opcode.IF_EQZ),
    ),
)

/**
 * `SuperWallpaper`'s broadcast receiver posts the `"Desk"` Unity message with
 * a 100 ms delay.
 */
internal object UnityDeskMessagePostFingerprint : Fingerprint(
    superclass = "Landroid/content/BroadcastReceiver;",
    name = "onReceive",
    returnType = "V",
    parameters = ON_RECEIVE_PARAMETERS,
    filters = listOf(
        methodCall(
            definingClass = BASE_SUPER_WALLPAPER,
            name = "getDeskPauseDelay",
            returnType = "I",
        ),
        string("Desk"),
        methodCall(
            definingClass = HANDLER,
            name = "postDelayed",
            returnType = "Z",
        ),
    ),
)

/**
 * The `Runnable` posted by the receiver discards the `"Desk"` message unless
 * the display state is `DESK` (4).
 */
internal object UnityDisplayStateCheckFingerprint : Fingerprint(
    interfaces = listOf("Ljava/lang/Runnable;"),
    name = "run",
    returnType = "V",
    parameters = emptyList(),
    filters = listOf(
        methodCall(
            definingClass = DISPLAY_UTILS,
            name = "getDisplayState",
            returnType = "I",
        ),
        opcode(Opcode.MOVE_RESULT, MatchAfterImmediately()),
        literal(4, location = MatchAfterImmediately()),
        opcode(Opcode.IF_EQ, MatchAfterImmediately()),
        methodCall(
            definingClass = BASE_SUPER_WALLPAPER,
            name = "sendUnityMessage",
            returnType = "V",
        ),
    ),
)

// ---------------------------------------------------------------------------
// AOSP compatibility
// ---------------------------------------------------------------------------

/**
 * `WallpaperAuthorityUtils.<clinit>` reads `miui.os.Build.IS_INTERNATIONAL_BUILD`,
 * which crashes on AOSP. Use the non-international default.
 */
internal object IsInternationalBuildFingerprint : Fingerprint(
    definingClass = WALLPAPER_AUTHORITY_UTILS,
    name = "<clinit>",
    returnType = "V",
    parameters = emptyList(),
    filters = listOf(
        fieldAccess(
            definingClass = MIUI_BUILD,
            name = "IS_INTERNATIONAL_BUILD",
            type = "Z",
        ),
    ),
)

/**
 * `CommonUtils.getScreenSize()` reads `miui.os.Build.IS_TABLET`, which crashes
 * on AOSP. Treat non-MIUI devices as phones.
 */
internal object IsTabletFingerprint : Fingerprint(
    definingClass = COMMON_UTILS,
    name = "getScreenSize",
    returnType = "Landroid/graphics/Point;",
    parameters = listOf(CONTEXT),
    filters = listOf(
        fieldAccess(
            definingClass = MIUI_BUILD,
            name = "IS_TABLET",
            type = "Z",
        ),
    ),
)

/**
 * `MiuiWallpaperManager.getFitScreenWallpaperPreview()` also reads
 * `miui.os.Build.IS_TABLET`, which crashes on AOSP.
 */
internal object MiuiWallpaperManagerIsTabletFingerprint : Fingerprint(
    definingClass = MIUI_WALLPAPER_MANAGER,
    name = "getFitScreenWallpaperPreview",
    returnType = "Landroid/graphics/Bitmap;",
    parameters = listOf(CONTEXT, "I"),
    filters = listOf(
        fieldAccess(
            definingClass = MIUI_BUILD,
            name = "IS_TABLET",
            type = "Z",
        ),
    ),
)

/**
 * The official method calls `isVideo24Wallpaper()`, which reaches
 * `miui.os.Build.DEVICE`. Return true to avoid that path.
 */
internal object IsThemeLockLiveWallpaperFingerprint : Fingerprint(
    definingClass = WALLPAPER_AUTHORITY_UTILS,
    name = "isThemeLockLiveWallpaper",
    returnType = "Z",
    parameters = listOf(CONTEXT),
)

/**
 * The official method reads MIUI's AOD setting. On AOSP the key is absent and
 * the method returns false, so AOD is never treated as enabled.
 */
internal object IsAodOpenedFingerprint : Fingerprint(
    definingClass = AOD_UTILS,
    name = "isAodOpened",
    returnType = "Z",
    parameters = listOf(CONTEXT),
)

/**
 * The official method reads MIUI's `aod_using_super_wallpaper` setting. On AOSP
 * the key is absent and the method returns false.
 */
internal object IsAodUsingSuperWallpaperStyleFingerprint : Fingerprint(
    definingClass = AOD_UTILS,
    name = "isAodUsingSuperWallpaperStyle",
    returnType = "Z",
    parameters = listOf(CONTEXT),
)

/**
 * Defensive stub for `Lmiui/util/FeatureParser;->getBoolean` in
 * `AodUtils.supportAod()`. `miui.util.FeatureParser` does not exist on AOSP.
 */
internal object SupportAodFingerprint : Fingerprint(
    definingClass = AOD_UTILS,
    name = "supportAod",
    returnType = "Z",
    parameters = emptyList(),
    filters = listOf(
        methodCall(
            definingClass = MIUI_FEATURE_PARSER,
            name = "getBoolean",
            returnType = "Z",
        ),
    ),
)

/**
 * `UIDarkModeHelper$1.onChange()` reads `android.provider.MiuiSettings.System`,
 * which does not exist on AOSP and kills the wallpaper service during
 * `UIDarkModeHelper` construction.
 */
internal object DarkModeMiuiSettingsFingerprint : Fingerprint(
    superclass = "Landroid/database/ContentObserver;",
    name = "onChange",
    returnType = "V",
    parameters = listOf("Z"),
    filters = listOf(
        methodCall(
            definingClass = MIUI_SETTINGS_SYSTEM,
            name = "getBoolean",
            returnType = "Z",
        ),
    ),
)

/**
 * Defensive stub for the `miui.os.Build.DEVICE` path reached from
 * `isVideo24Wallpaper()`. No MIUI device is a Video24 device.
 */
internal object SupportVideo24WallpaperFingerprint : Fingerprint(
    definingClass = WALLPAPER_AUTHORITY_UTILS,
    name = "supportVideo24Wallpaper",
    returnType = "Z",
    parameters = emptyList(),
)

// ---------------------------------------------------------------------------
// Weather/day-night settings & desk positions
// ---------------------------------------------------------------------------

/**
 * `WeatherUtils$1.onPostExecute()` writes sunrise/sunset values to
 * `Settings.Global`, which throws `SecurityException` without the
 * signature-only `WRITE_SECURE_SETTINGS` permission.
 */
internal object WeatherSettingsWritesFingerprint : Fingerprint(
    definingClass = WEATHER_UTILS_ASYNC,
    name = "onPostExecute",
    returnType = "V",
    parameters = listOf("Landroid/util/Pair;"),
)

/**
 * `SuperWallpaperUtils.getSuperWallpaperHomePosition()` reads the desk position
 * from MIUI `Settings.Secure`. The position services derive their position from
 * the service class name instead.
 */
internal object SuperWallpaperHomePositionFingerprint : Fingerprint(
    definingClass = SUPER_WALLPAPER_UTILS,
    name = "getSuperWallpaperHomePosition",
    returnType = "I",
    parameters = listOf(CONTEXT, "Ljava/lang/String;"),
)

// ---------------------------------------------------------------------------
// Engine lifecycle & AOD zoom-out
// ---------------------------------------------------------------------------

internal object AodStateMethodFingerprint : Fingerprint(
    definingClass = BASE_SUPER_ENGINE,
    name = "goToAodState",
    returnType = "V",
    parameters = listOf("I"),
)

internal object EngineCreateFingerprint : Fingerprint(
    definingClass = BASE_SUPER_ENGINE,
    name = "onCreate",
    returnType = "V",
    parameters = listOf("Landroid/view/SurfaceHolder;"),
)

internal object EngineOnCommandFingerprint : Fingerprint(
    definingClass = BASE_SUPER_ENGINE,
    name = "onCommand",
    returnType = "Landroid/os/Bundle;",
    parameters = listOf(
        "Ljava/lang/String;",
        "I",
        "I",
        "I",
        "Landroid/os/Bundle;",
        "Z",
    ),
)

internal object EngineOnVisibilityChangedFingerprint : Fingerprint(
    definingClass = BASE_SUPER_ENGINE,
    name = "onVisibilityChanged",
    returnType = "V",
    parameters = listOf("Z"),
)

internal object EngineOnOffsetsChangedFingerprint : Fingerprint(
    definingClass = BASE_SUPER_ENGINE,
    name = "onOffsetsChanged",
    returnType = "V",
    parameters = listOf("F", "F", "F", "F", "I", "I"),
)

internal object EngineOnAmbientModeChangedFingerprint : Fingerprint(
    definingClass = BASE_SUPER_ENGINE,
    name = "onAmbientModeChanged",
    returnType = "V",
    parameters = listOf("Z", "J"),
)

internal object EngineOnTouchEventFingerprint : Fingerprint(
    definingClass = BASE_SUPER_ENGINE,
    name = "onTouchEvent",
    returnType = "V",
    parameters = listOf("Landroid/view/MotionEvent;"),
)

internal object EngineOnSurfaceCreatedFingerprint : Fingerprint(
    definingClass = BASE_SUPER_ENGINE,
    name = "onSurfaceCreated",
    returnType = "V",
    parameters = listOf("Landroid/view/SurfaceHolder;"),
)

internal object EngineOnSurfaceChangedFingerprint : Fingerprint(
    definingClass = BASE_SUPER_ENGINE,
    name = "onSurfaceChanged",
    returnType = "V",
    parameters = listOf("Landroid/view/SurfaceHolder;", "I", "I", "I"),
)

internal object AodStateCallFingerprint : Fingerprint(
    definingClass = BASE_SUPER_ENGINE,
    name = "onGoingToSleep",
    returnType = "V",
    parameters = emptyList(),
    filters = listOf(
        methodCall(
            definingClass = BASE_SUPER_ENGINE,
            name = "goToAodState",
            returnType = "V",
        ),
    ),
)

internal object AodWakeUpFingerprint : Fingerprint(
    definingClass = BASE_SUPER_ENGINE,
    name = "onWakeUp",
    returnType = "V",
    parameters = listOf(CONTEXT),
)

internal object AodDestroyFingerprint : Fingerprint(
    definingClass = BASE_SUPER_ENGINE,
    name = "onDestroy",
    returnType = "V",
    parameters = emptyList(),
)
