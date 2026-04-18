package com.k2fsa.sherpa.onnx

data class OnlineModelConfig(
    var transducer: OnlineTransducerModelConfig = OnlineTransducerModelConfig(),
    var paraformer: OnlineParaformerModelConfig = OnlineParaformerModelConfig(),
    var zipformer2Ctc: OnlineZipformer2CtcModelConfig = OnlineZipformer2CtcModelConfig(),
    var neMoCtc: OnlineNeMoCtcModelConfig = OnlineNeMoCtcModelConfig(),
    var toneCtc: OnlineToneCtcModelConfig = OnlineToneCtcModelConfig(),
    var tokens: String = "",
    var numThreads: Int = 2,  // Use 2 threads for better performance on multi-core devices
    var debug: Boolean = false,
    var provider: String = "cpu",
    var modelType: String = "",
    var modelingUnit: String = "",
    var bpeVocab: String = "",
) {
    companion object {
        // Determine optimal thread count based on available processors
        // For Temi robot, we use a conservative number to avoid overloading
        private fun getOptimalThreadCount(): Int {
            val availableProcessors = Runtime.getRuntime().availableProcessors()
            // Use at most 2 threads to leave resources for other tasks
            // but at least 1 thread
            return minOf(2, maxOf(1, availableProcessors / 2))
        }
        
        fun getModelConfig(type: Int): OnlineModelConfig? {
            when (type) {
                0 -> {
                    //val modelDir = "streaming-zipformer-large.et-en"
                    //val modelDir = "streaming-zipformer.et-en"
                    val modelDir = "streaming-zipformer-int8.et-en"
                    return OnlineModelConfig(
                        transducer = OnlineTransducerModelConfig(
                            //encoder = "$modelDir/encoder.onnx",
                            //decoder = "$modelDir/decoder.onnx",
                            //joiner = "$modelDir/joiner.onnx",
                            encoder = "$modelDir/encoder.int8.onnx",
                            decoder = "$modelDir/decoder.int8.onnx",
                            joiner = "$modelDir/joiner.int8.onnx",
                        ),
                        tokens = "$modelDir/tokens.txt",
                        modelType = "zipformer2",
                        numThreads = getOptimalThreadCount(),
                        //provider = "rknn",
                    )
                }

            }
            return null
        }
    }
}