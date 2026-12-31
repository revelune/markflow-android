package com.markflow.app.domain.model

import com.markflow.app.domain.handwriting.HandwritingStyleMode
import com.markflow.app.domain.handwriting.InferenceBackend

enum class UiPersonality(
    val title: String,
    val subtitle: String
) {
    MANGA("MANGA", "Inked comic panels"),
    CLASSIC("CLASSIC", "Clean Material 3")
}

enum class MangaAccent(
    val label: String,
    val colorArgb: Long,
    val isMono: Boolean = false
) {
    CRIMSON("朱红", 0xFFC81E2B),
    COBALT("钴蓝", 0xFF1D4ED8),
    AMBER("琥珀", 0xFFF59E0B),
    SKY("天青", 0xFF72B6CE),
    MONO("墨白", 0xFF141414, isMono = true)
}

enum class PaperThemeMode(val label: String) {
    DAY("白天"),
    NIGHT("夜晚"),
    NORD("NORD")
}

data class AppearanceConfig(
    val personality: UiPersonality = UiPersonality.MANGA,
    val accent: MangaAccent = MangaAccent.CRIMSON,
    val paperTheme: PaperThemeMode = PaperThemeMode.DAY,
    val keepVisibleWhenPassThrough: Boolean = true,
    val handwritingBeautify: Boolean = true,
    val holdToSnapShape: Boolean = true,
    val handwritingStyleMode: HandwritingStyleMode = HandwritingStyleMode.SMOOTH,
    val kaiBlendAlpha: Float = 0.35f,
    val collectHandwritingSamples: Boolean = true,
    val inferenceBackend: InferenceBackend = InferenceBackend.CPU_XNNPACK
)
