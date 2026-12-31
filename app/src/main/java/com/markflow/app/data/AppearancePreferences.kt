package com.markflow.app.data

import android.content.Context
import com.markflow.app.domain.engine.OverlaySessionBus
import com.markflow.app.domain.handwriting.HandwritingStyleMode
import com.markflow.app.domain.handwriting.InferenceBackend
import com.markflow.app.domain.model.AppearanceConfig
import com.markflow.app.domain.model.MangaAccent
import com.markflow.app.domain.model.PaperThemeMode
import com.markflow.app.domain.model.UiPersonality

object AppearancePreferences {

    private const val PREF_NAME = "markflow_appearance"
    private const val KEY_PERSONALITY = "personality"
    private const val KEY_ACCENT = "accent"
    private const val KEY_PAPER = "paper_theme"
    private const val KEY_KEEP_PINNED = "keep_visible_passthrough"
    private const val KEY_HANDWRITING_BEAUTIFY = "handwriting_beautify"
    private const val KEY_HOLD_TO_SNAP = "hold_to_snap_shape"
    private const val KEY_STYLE_MODE = "handwriting_style_mode"
    private const val KEY_KAI_BLEND_ALPHA = "kai_blend_alpha"
    private const val KEY_COLLECT_SAMPLES = "collect_handwriting_samples"
    private const val KEY_INFERENCE_BACKEND = "inference_backend"

    fun load(context: Context): AppearanceConfig {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val personality = runCatching {
            UiPersonality.valueOf(prefs.getString(KEY_PERSONALITY, UiPersonality.MANGA.name)!!)
        }.getOrDefault(UiPersonality.MANGA)

        val accent = runCatching {
            MangaAccent.valueOf(prefs.getString(KEY_ACCENT, MangaAccent.CRIMSON.name)!!)
        }.getOrDefault(MangaAccent.CRIMSON)

        val paper = runCatching {
            PaperThemeMode.valueOf(prefs.getString(KEY_PAPER, PaperThemeMode.DAY.name)!!)
        }.getOrDefault(PaperThemeMode.DAY)

        val keepPinned = prefs.getBoolean(KEY_KEEP_PINNED, true)
        val beautify = prefs.getBoolean(KEY_HANDWRITING_BEAUTIFY, true)
        val holdSnap = prefs.getBoolean(KEY_HOLD_TO_SNAP, true)
        val defaultStyle = if (beautify) HandwritingStyleMode.SMOOTH else HandwritingStyleMode.RAW
        val styleMode = runCatching {
            HandwritingStyleMode.valueOf(prefs.getString(KEY_STYLE_MODE, defaultStyle.name)!!)
        }.getOrDefault(defaultStyle)
        val kaiBlendAlpha = prefs.getFloat(KEY_KAI_BLEND_ALPHA, 0.35f).coerceIn(0f, 1f)
        val collectSamples = prefs.getBoolean(KEY_COLLECT_SAMPLES, true)
        val inferenceBackend = runCatching {
            InferenceBackend.valueOf(prefs.getString(KEY_INFERENCE_BACKEND, InferenceBackend.CPU_XNNPACK.name)!!)
        }.getOrDefault(InferenceBackend.CPU_XNNPACK)
        val config = AppearanceConfig(
            personality = personality,
            accent = accent,
            paperTheme = paper,
            keepVisibleWhenPassThrough = keepPinned,
            handwritingBeautify = styleMode != HandwritingStyleMode.RAW,
            holdToSnapShape = holdSnap,
            handwritingStyleMode = styleMode,
            kaiBlendAlpha = kaiBlendAlpha,
            collectHandwritingSamples = collectSamples,
            inferenceBackend = inferenceBackend
        )
        OverlaySessionBus.updateAppearance(config)
        return config
    }

    fun save(context: Context, config: AppearanceConfig) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PERSONALITY, config.personality.name)
            .putString(KEY_ACCENT, config.accent.name)
            .putString(KEY_PAPER, config.paperTheme.name)
            .putBoolean(KEY_KEEP_PINNED, config.keepVisibleWhenPassThrough)
            .putBoolean(KEY_HANDWRITING_BEAUTIFY, config.handwritingStyleMode != HandwritingStyleMode.RAW)
            .putBoolean(KEY_HOLD_TO_SNAP, config.holdToSnapShape)
            .putString(KEY_STYLE_MODE, config.handwritingStyleMode.name)
            .putFloat(KEY_KAI_BLEND_ALPHA, config.kaiBlendAlpha.coerceIn(0f, 1f))
            .putBoolean(KEY_COLLECT_SAMPLES, config.collectHandwritingSamples)
            .putString(KEY_INFERENCE_BACKEND, config.inferenceBackend.name)
            .apply()
        OverlaySessionBus.updateAppearance(config)
    }
}
