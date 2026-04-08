package com.k2fsa.sherpa.onnx

/**
 * Endpoint detection configuration for ASR
 * 
 * Rules determine when to consider speech as "finished":
 * - rule1: Trailing silence threshold when no speech detected yet
 * - rule2: Trailing silence threshold after speech has been detected
 * - rule3: Maximum utterance length
 * 
 * For Temi robot with external mic, we use slightly longer silence thresholds
 * to avoid cutting off speech prematurely due to mic sensitivity issues.
 */
data class EndpointConfig(
    var rule1: EndpointRule = EndpointRule(false, 2.4f, 0.0f),
    var rule2: EndpointRule = EndpointRule(true, 1.4f, 0.0f),
    var rule3: EndpointRule = EndpointRule(false, 0.0f, 20.0f)
) {
    companion object {
        /**
         * Default endpoint config - balanced for most use cases
         */
        fun getEndpointConfig(): EndpointConfig {
            return EndpointConfig(
                // rule1: 2.4s silence without speech -> endpoint
                rule1 = EndpointRule(false, 2.4f, 0.0f),
                // rule2: 1.8s silence after speech detected -> endpoint (increased from 1.4s)
                // This gives more time for pauses in speech
                rule2 = EndpointRule(true, 1.8f, 0.0f),
                // rule3: Max 25s utterance length (increased from 20s)
                rule3 = EndpointRule(false, 0.0f, 25.0f)
            )
        }
        
        /**
         * Tolerant endpoint config for challenging audio environments
         * Longer silence thresholds to avoid premature cutoffs
         */
        fun getTolerantEndpointConfig(): EndpointConfig {
            return EndpointConfig(
                rule1 = EndpointRule(false, 3.0f, 0.0f),
                rule2 = EndpointRule(true, 2.2f, 0.0f),
                rule3 = EndpointRule(false, 0.0f, 30.0f)
            )
        }
        
        /**
         * Quick endpoint config for responsive interactions
         * Shorter silence thresholds for faster response
         */
        fun getQuickEndpointConfig(): EndpointConfig {
            return EndpointConfig(
                rule1 = EndpointRule(false, 1.5f, 0.0f),
                rule2 = EndpointRule(true, 1.0f, 0.0f),
                rule3 = EndpointRule(false, 0.0f, 15.0f)
            )
        }
    }
}

