package io.github.matthewriley05.machu.patches.marswallpaper

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.removeInstruction
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.returnEarly
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.BuilderOffsetInstruction
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import io.github.matthewriley05.machu.patches.marswallpaper.Constants.COMPATIBILITY_MARS_SUPER_WALLPAPER

private const val MARS_POSITION_CLASS =
    "Lio/github/matthewriley05/machu/extension/mars/MarsPosition;"

@Suppress("unused")
val marsSuperWallpaperPatch = bytecodePatch(
    name = "Mars Super Wallpaper (AOSP)",
    description = "Makes the official Mars Super Wallpaper work on non-MIUI Android: " +
        "removes MIUI framework crashes, fixes ambient-mode and weather settings, adds the " +
        "five desk positions, restores the unlock animation, and keeps picker applies stable.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_MARS_SUPER_WALLPAPER)

    // Applied with this patch but not listed separately.
    dependsOn(marsSuperWallpaperResourcePatch)

    // Adds MarsSuperWallpaper1..4 and the position helper.
    extendWith("extensions/extension.mpe")

    execute {
        if (classDefByOrNull(MARS_SUPER_WALLPAPER) == null ||
            classDefByOrNull(BASE_SUPER_WALLPAPER) == null
        ) {
            throw PatchException(
                "This patch requires the official Mars Unity build (ALPHA-2.6.574).",
            )
        }

        // ------------------------------------------------------------------
        // AOSP compatibility: remove MIUI framework dependencies.
        // ------------------------------------------------------------------

        // miui.os.Build reads -> false
        listOf(
            IsInternationalBuildFingerprint,
            IsTabletFingerprint,
            MiuiWallpaperManagerIsTabletFingerprint,
        ).forEach { fingerprint ->
            val match = fingerprint.matchOrNull()
                ?: throw PatchException("Failed to match $fingerprint")

            val index = match.instructionMatches.first().index
            val register =
                match.instructionMatches.first()
                    .getInstruction<OneRegisterInstruction>().registerA

            match.method.replaceInstruction(index, "const v$register, 0x0")
        }

        // android.provider.MiuiSettings.System -> false
        val darkModeMatch = DarkModeMiuiSettingsFingerprint.matchOrNull()
            ?: throw PatchException("Failed to match $DarkModeMiuiSettingsFingerprint")

        val darkModeMethod = darkModeMatch.method
        val miuiSettingsIndex = darkModeMatch.instructionMatches.first().index
        val moveResult =
            darkModeMethod.getInstruction<OneRegisterInstruction>(miuiSettingsIndex + 1)

        darkModeMethod.replaceInstruction(
            miuiSettingsIndex,
            "const/4 v${moveResult.registerA}, 0x0",
        )
        darkModeMethod.replaceInstruction(miuiSettingsIndex + 1, "nop")

        // Use AOSP-safe defaults for MIUI settings that have no equivalent.
        listOf(
            IsThemeLockLiveWallpaperFingerprint to true,
            IsAodOpenedFingerprint to true,
            IsAodUsingSuperWallpaperStyleFingerprint to true,
        ).forEach { (fingerprint, value) ->
            val match = fingerprint.matchOrNull()
                ?: throw PatchException("Failed to match $fingerprint")

            match.method.returnEarly(value)
        }

        // Remove the `miui.util.FeatureParser.getBoolean` call from supportAod().
        val supportAodMatch = SupportAodFingerprint.matchOrNull()
            ?: throw PatchException("Failed to match $SupportAodFingerprint")

        val supportAodMethod = supportAodMatch.method
        val featureParserIndex = supportAodMatch.instructionMatches.first().index
        val supportAodMoveResult =
            supportAodMethod.getInstruction<OneRegisterInstruction>(featureParserIndex + 1)

        supportAodMethod.replaceInstruction(
            featureParserIndex,
            "const/4 v${supportAodMoveResult.registerA}, 0x0",
        )
        supportAodMethod.replaceInstruction(featureParserIndex + 1, "nop")

        // Remove the remaining `miui.os.Build.DEVICE` loads from
        // supportVideo24Wallpaper().
        val video24Match = SupportVideo24WallpaperFingerprint.matchOrNull()
            ?: throw PatchException("Failed to match $SupportVideo24WallpaperFingerprint")

        val video24Method = video24Match.method
        val video24Instructions = video24Method.implementation!!.instructions

        var replacedDeviceReads = 0
        for (index in video24Instructions.indices.reversed()) {
            val instruction = video24Instructions[index]
            val field = (instruction as? ReferenceInstruction)?.reference as? FieldReference

            if (field != null && field.definingClass == MIUI_BUILD && field.name == "DEVICE") {
                val register = (instruction as OneRegisterInstruction).registerA
                video24Method.replaceInstruction(index, "const-string v$register, \"\"")
                replacedDeviceReads++
            }
        }

        if (replacedDeviceReads == 0) {
            throw PatchException(
                "supportVideo24Wallpaper() no longer reads miui.os.Build.DEVICE; " +
                    "update the AOSP compatibility patch.",
            )
        }

        // ------------------------------------------------------------------
        // Weather/day-night settings: remove unguarded Settings.Global writes.
        // ------------------------------------------------------------------

        val weatherMatch = WeatherSettingsWritesFingerprint.matchOrNull()
            ?: throw PatchException("Failed to match $WeatherSettingsWritesFingerprint")

        val weatherMethod = weatherMatch.method
        val weatherInstructions = weatherMethod.implementation!!.instructions

        var removedWrites = 0
        for (index in weatherInstructions.indices.reversed()) {
            val instruction = weatherInstructions[index]
            val reference = (instruction as? ReferenceInstruction)?.reference as? MethodReference

            if (reference != null &&
                reference.definingClass == SETTINGS_GLOBAL &&
                (reference.name == "putLong" || reference.name == "putInt")
            ) {
                weatherMethod.replaceInstruction(index, "nop")
                removedWrites++
            }
        }

        if (removedWrites == 0) {
            throw PatchException(
                "WeatherUtils.onPostExecute() no longer writes Settings.Global; " +
                    "update the weather-settings patch.",
            )
        }

        // ------------------------------------------------------------------
        // Preview engines: skip Unity player manipulation entirely.
        // ------------------------------------------------------------------

        // The preview and applied engines share one WallpaperService instance
        // and one mUnityPlayer / mHolder / mIsPreview state, so preview engines
        // must not attach surfaces or overwrite service flags.
        val engineCreateMatch = EngineCreateFingerprint.matchOrNull()
            ?: throw PatchException("Failed to match $EngineCreateFingerprint")

        val engineCreateMethod = engineCreateMatch.method
        val superIndex = engineCreateMethod.implementation!!.instructions.indexOfFirst {
            it.opcode == Opcode.INVOKE_SUPER
        }

        if (superIndex < 0) {
            throw PatchException("Engine onCreate() has no super call")
        }

        val afterSuper = engineCreateMethod.getInstruction(superIndex + 1)

        engineCreateMethod.addInstructionsWithLabels(
            superIndex + 1,
            """
                invoke-virtual { p0 }, $BASE_SUPER_ENGINE->isPreview()Z
                move-result v0
                if-eqz v0, :continue_create
                return-void
            """,
            ExternalLabel("continue_create", afterSuper),
        )

        listOf(
            EngineOnCommandFingerprint to "const/4 v0, 0x0\nreturn-object v0",
            EngineOnVisibilityChangedFingerprint to "return-void",
            EngineOnOffsetsChangedFingerprint to "return-void",
            EngineOnAmbientModeChangedFingerprint to "return-void",
            EngineOnTouchEventFingerprint to "return-void",
            EngineOnSurfaceCreatedFingerprint to "return-void",
            EngineOnSurfaceChangedFingerprint to "return-void",
        ).forEach { (fingerprint, returnCode) ->
            val match = fingerprint.matchOrNull()
                ?: throw PatchException("Failed to match $fingerprint")

            val method = match.method
            val originalFirstInstruction = method.getInstruction(0)

            method.addInstructionsWithLabels(
                0,
                """
                    invoke-virtual { p0 }, $BASE_SUPER_ENGINE->isPreview()Z
                    move-result v0
                    if-eqz v0, :continue_callback
                    $returnCode
                """,
                ExternalLabel("continue_callback", originalFirstInstruction),
            )
        }

        // ------------------------------------------------------------------
        // Desk positions: derive the position from the service class name.
        // ------------------------------------------------------------------

        val positionMatch = SuperWallpaperHomePositionFingerprint.matchOrNull()
            ?: throw PatchException("Failed to match $SuperWallpaperHomePositionFingerprint")

        val positionMethod = positionMatch.method
        val originalFirstInstruction = positionMethod.getInstruction(0)

        positionMethod.addInstructionsWithLabels(
            0,
            """
                invoke-static { p1 }, $MARS_POSITION_CLASS->get(Ljava/lang/String;)I
                move-result v0
                if-ltz v0, :original_position_lookup
                return v0
            """,
            ExternalLabel("original_position_lookup", originalFirstInstruction),
        )

        // ------------------------------------------------------------------
        // Unlock animation + pause handling.
        // ------------------------------------------------------------------

        // Do not pause Unity while the wallpaper is visible. Screen-off and
        // hidden-wallpaper pause paths remain untouched.
        listOf(
            UnityDeskPauseDelayFingerprint to false,
            UnityAod2LockPauseDelayFingerprint to false,
            UnityWallPaperOffsetDelayFingerprint to false,
            UnitySendInitBlockPauseFingerprint to true,
            UnityInitBlockRunnablePauseFingerprint to true,
            UnityDarkModeCallbackPauseFingerprint to true,
            UnityActionLandPauseFingerprint to true,
        ).forEach { (fingerprint, isWide) ->
            val match = fingerprint.matchOrNull()
                ?: throw PatchException("Failed to match $fingerprint")

            val instructionMatch = match.instructionMatches.last()
            val register = instructionMatch.getInstruction<OneRegisterInstruction>().registerA
            val replacement = if (isWide) {
                "const-wide/32 v$register, 0x7fffffff"
            } else {
                "const v$register, 0x7fffffff"
            }

            match.method.replaceInstruction(instructionMatch.index, replacement)
        }

        // Register ACTION_USER_PRESENT unconditionally on Android 14+.
        val filterMatch = UnityUserPresentIntentFilterFingerprint.matchOrNull()
            ?: throw PatchException("Failed to match $UnityUserPresentIntentFilterFingerprint")

        val addActionCall = filterMatch.instructionMatches.last()
        val addActionInstr = addActionCall.getInstruction<FiveRegisterInstruction>()
        val filterRegister = addActionInstr.registerC
        val actionStringRegister = addActionInstr.registerD

        filterMatch.method.addInstructions(
            addActionCall.index + 1,
            """
                const-string v$actionStringRegister, "android.intent.action.USER_PRESENT"
                invoke-virtual { v$filterRegister, v$actionStringRegister }, Landroid/content/IntentFilter;->addAction(Ljava/lang/String;)V
            """,
        )

        // Always continue the USER_PRESENT branch, even when
        // USE_COMMAND_NOTIFICATION is enabled or mIsPreview is stale.
        val userPresentMatch = UnityUserPresentBranchFingerprint.matchOrNull()
            ?: throw PatchException("Failed to match $UnityUserPresentBranchFingerprint")

        val userPresentMethod = userPresentMatch.method
        val commandBranchIndex = userPresentMatch.instructionMatches[2].index
        userPresentMethod.replaceInstruction(commandBranchIndex, "nop")

        val previewBranchIndex = userPresentMatch.instructionMatches[4].index
        val previewBranch =
            userPresentMethod.getInstruction<BuilderOffsetInstruction>(previewBranchIndex)
        val previewContinueTarget = previewBranch.target.location.instruction!!

        userPresentMethod.addInstructionsWithLabels(
            previewBranchIndex,
            "goto :continue_user_present",
            ExternalLabel("continue_user_present", previewContinueTarget),
        )
        userPresentMethod.removeInstruction(previewBranchIndex + 1)

        // Do not discard the unlock while the display state is changing.
        val displayStateMatch = UnityDisplayStateCheckFingerprint.matchOrNull()
            ?: throw PatchException("Failed to match $UnityDisplayStateCheckFingerprint")

        val branchIndex = displayStateMatch.instructionMatches[3].index
        val displayStateMethod = displayStateMatch.method
        val branch = displayStateMethod.getInstruction<BuilderOffsetInstruction>(branchIndex)
        val target = branch.target.location.instruction!!

        displayStateMethod.addInstructionsWithLabels(
            branchIndex,
            "goto :run_desk_action",
            ExternalLabel("run_desk_action", target),
        )
        displayStateMethod.removeInstruction(branchIndex + 1)

        // Post the "Desk" Unity message immediately instead of 100 ms later.
        val deskMessageMatch = UnityDeskMessagePostFingerprint.matchOrNull()
            ?: throw PatchException("Failed to match $UnityDeskMessagePostFingerprint")

        val deskMessageCall = deskMessageMatch.instructionMatches.last()
        val delayRegister =
            deskMessageCall.getInstruction<FiveRegisterInstruction>().registerE

        deskMessageMatch.method.addInstruction(
            deskMessageCall.index,
            "const-wide/16 v$delayRegister, 0x0",
        )
    }
}
