package com.k2fsa.sherpa.onnx

/**
 * Feature extraction configuration for ASR
 * 
 * @param sampleRate Audio sample rate in Hz (typically 16000)
 * @param featureDim Feature dimension (typically 80 for mel filterbanks)
 * @param dither Small random noise added to prevent numerical issues with silence
 *               A small positive value (e.g., 0.0001) can help with very quiet audio
 */
data class FeatureConfig(
    var sampleRate: Int = 16000,
    var featureDim: Int = 80,
    var dither: Float = 0.0f
) {
    companion object {
        /**
         * Standard feature config
         */
        fun getFeatureConfig(sampleRate: Int, featureDim: Int): FeatureConfig {
            // Add small dither to help with numerical stability on quiet audio
            // This can improve recognition of quiet speech
            return FeatureConfig(
                sampleRate = sampleRate, 
                featureDim = featureDim,
                dither = 0.0001f  // Small dither for numerical stability
            )
        }
        
        /**
         * Feature config without dither (for clean audio)
         */
        fun getCleanFeatureConfig(sampleRate: Int, featureDim: Int): FeatureConfig {
            return FeatureConfig(sampleRate = sampleRate, featureDim = featureDim, dither = 0.0f)
        }
    }
}

