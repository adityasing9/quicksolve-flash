package com.example.ocr

import android.graphics.Bitmap
import android.os.SystemClock
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

data class OcrOutcome(
    val extractedText: String,
    val isCleanForTextFastPath: Boolean,
    val isQuizInterstitial: Boolean,
    val elapsedMs: Long,
)

/**
 * On-device ML Kit OCR fast-path (~35-50ms) that detects clean question text and bypasses
 * image upload when no complex math symbols or visual diagrams are required.
 */
class MlKitOcrFastPath {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    suspend fun analyze(bitmap: Bitmap): OcrOutcome {
        val startMs = SystemClock.elapsedRealtime()
        val inputImage = InputImage.fromBitmap(bitmap, 0)

        val recognizedText = suspendCancellableCoroutine<String> { continuation ->
            recognizer.process(inputImage)
                .addOnSuccessListener { visionText ->
                    if (continuation.isActive) {
                        continuation.resume(visionText.text.trim())
                    }
                }
                .addOnFailureListener {
                    if (continuation.isActive) {
                        continuation.resume("")
                    }
                }
        }

        val elapsedMs = SystemClock.elapsedRealtime() - startMs
        return OcrOutcome(
            extractedText = recognizedText,
            isCleanForTextFastPath = evaluateCleanliness(recognizedText),
            isQuizInterstitial = evaluateQuizInterstitial(recognizedText),
            elapsedMs = elapsedMs,
        )
    }

    private fun evaluateQuizInterstitial(rawText: String): Boolean {
        val normalized = rawText.replace(Regex("\\s+"), " ").trim()
        if (normalized.isEmpty()) return false
        if (QUIZ_INTERSTITIAL_PHRASE_REGEX.containsMatchIn(normalized)) {
            return true
        }
        if (INTERSTITIAL_REGEX.containsMatchIn(normalized) && normalized.length < 48) {
            return true
        }
        // Very short single-word status labels without math operators or question marks (e.g. "Correct", "Next")
        val hasQuestionCue = normalized.contains('?') ||
            normalized.contains('=') ||
            normalized.length >= 12
        return !hasQuestionCue && !normalized.contains(' ')
    }

    private fun evaluateCleanliness(rawText: String): Boolean {
        val normalized = rawText.replace(Regex("\\s+"), " ").trim()
        if (normalized.length <= MIN_CLEAN_CHARS) return false

        // Fall back to vision when complex mathematical/scientific symbols appear.
        if (COMPLEX_SYMBOL_REGEX.containsMatchIn(normalized)) return false

        // Fall back to vision if the question explicitly references a visual figure/diagram.
        if (VISUAL_CUE_REGEX.containsMatchIn(normalized)) return false

        // Reject noisy OCR output where fewer than 75% of non-space chars are standard text/punctuation.
        val nonWhitespace = normalized.filterNot { it.isWhitespace() }
        if (nonWhitespace.isEmpty()) return false
        val standardCount = nonWhitespace.count { ch ->
            ch.isLetterOrDigit() || ch in STANDARD_PUNCTUATION
        }
        val ratio = standardCount.toFloat() / nonWhitespace.length.toFloat()
        return ratio >= 0.78f
    }

    fun close() {
        try {
            recognizer.close()
        } catch (_: Exception) {
            // Already closed.
        }
    }

    companion object {
        private const val MIN_CLEAN_CHARS = 15
        private const val STANDARD_PUNCTUATION = ".,?!:;()[]'\"-/%+$&=*@#_"
        private val COMPLEX_SYMBOL_REGEX = Regex("[∫∑∏√∞≈≠≤≥±∆∇∂πθλμΩαβγ°→←↔⇒⇔∈∉∪∩⊂⊃]")
        private val VISUAL_CUE_REGEX = Regex(
            "\\b(diagram|figure|graph|chart|plot|circuit|image|shown below|shown above|shaded|triangle|circle shown|map below)\\b",
            RegexOption.IGNORE_CASE,
        )
        private val INTERSTITIAL_REGEX = Regex(
            "^(correct|incorrect|wrong|time'?s up|times up|get ready|waiting for.*|leaderboard|you got it|too slow|loading\\.{0,3}|well done|nice try)[!.]*$",
            RegexOption.IGNORE_CASE,
        )
        private val QUIZ_INTERSTITIAL_PHRASE_REGEX = Regex(
            "(get ready to play|respond quickly to get more points|waiting for (the )?presenter|quicksolve flash|stop overlay engine)",
            RegexOption.IGNORE_CASE,
        )
    }
}
