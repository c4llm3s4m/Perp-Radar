package com.siam.perpradar.ml

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.util.Log
import com.siam.perpradar.data.model.EntryTelemetrySnapshot
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

object OnnxMetaFilter {

    private var ortEnv: OrtEnvironment? = null
    private var ortSession: OrtSession? = null

    private var featureColumns: List<String> = emptyList()
    private var categoricalVocab: Map<String, Map<String, Float>> = emptyMap()
    @Volatile var recommendedThreshold: Float = 0.55f
        private set

    @Volatile private var isInitialized: Boolean = false

    fun init(context: Context) {
        if (isInitialized) return
        synchronized(this) {
            if (isInitialized) return
            try {
                val appCtx = context.applicationContext

                // 1. Load feature_schema.json
                val schemaText = appCtx.assets.open("feature_schema.json").bufferedReader().use { it.readText() }
                val jsonObj = Json.parseToJsonElement(schemaText).jsonObject

                featureColumns = jsonObj["feature_columns"]?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList()
                recommendedThreshold = jsonObj["recommended_threshold"]?.jsonPrimitive?.content?.toFloatOrNull() ?: 0.55f

                val vocabObj = jsonObj["categorical_vocab"]?.jsonObject
                val parsedVocab = mutableMapOf<String, Map<String, Float>>()
                vocabObj?.forEach { (colName, innerObj) ->
                    val colMap = mutableMapOf<String, Float>()
                    innerObj.jsonObject.forEach { (categoryVal, numVal) ->
                        val floatVal = numVal.jsonPrimitive.content.toFloatOrNull() ?: 0f
                        colMap[categoryVal] = floatVal
                    }
                    parsedVocab[colName] = colMap
                }
                categoricalVocab = parsedVocab

                // 2. Load ONNX Model
                val modelBytes = appCtx.assets.open("perp_radar_meta_filter.onnx").use { it.readBytes() }
                val env = OrtEnvironment.getEnvironment()
                ortEnv = env
                ortSession = env.createSession(modelBytes, OrtSession.SessionOptions())

                isInitialized = true
                Log.d("PR_ML", "OnnxMetaFilter initialized successfully. Features: ${featureColumns.size}, Threshold: $recommendedThreshold")
            } catch (e: Exception) {
                Log.e("PR_ML", "Failed to initialize OnnxMetaFilter", e)
            }
        }
    }

    fun score(
        botId: String,
        direction: String,
        leverage: Double,
        stopLossPctUsed: Double,
        takeProfitPctUsed: Double,
        trailingStopPctUsed: Double,
        snapshot: EntryTelemetrySnapshot
    ): Float? {
        if (!isInitialized || ortSession == null || ortEnv == null) return null

        try {
            val env = ortEnv ?: return null
            val session = ortSession ?: return null

            val inputVals = FloatArray(featureColumns.size)

            featureColumns.forEachIndexed { idx, col ->
                val floatVal = when (col) {
                    "leverage" -> leverage.toFloat()
                    "stopLossPctUsed" -> stopLossPctUsed.toFloat()
                    "takeProfitPctUsed" -> takeProfitPctUsed.toFloat()
                    "trailingStopPctUsed" -> trailingStopPctUsed.toFloat()
                    "smpeDominanceRatio" -> snapshot.smpeDominanceRatio.toFloat()
                    "smpeLongDeltaPct" -> snapshot.smpeLongDeltaPct.toFloat()
                    "smpeShortDeltaPct" -> snapshot.smpeShortDeltaPct.toFloat()
                    "smpeInvMomentum" -> snapshot.smpeInvMomentumPct.toFloat()
                    "confidencePct" -> snapshot.confidencePct.toFloat()
                    "smpeScore" -> snapshot.smpeScore.toFloat()
                    "oiScore" -> snapshot.oiScore.toFloat()
                    "orderFlowScore" -> snapshot.orderFlowScore.toFloat()
                    "momentumScore" -> snapshot.momentumScore.toFloat()
                    "persistenceScore" -> snapshot.persistenceScore.toFloat()
                    "oiDeltaPct" -> snapshot.oiDeltaPct.toFloat()
                    "oiPctile50" -> snapshot.oiPctile50.toFloat()
                    "leverageScore" -> snapshot.leverageScore.toFloat()
                    "effortRatio" -> snapshot.effortRatio.toFloat()
                    "flowEfficiency" -> snapshot.flowEfficiency.toFloat()
                    "dirEfficiency" -> snapshot.dirEfficiency.toFloat()
                    "netDeltaPct" -> snapshot.netDeltaPct.toFloat()
                    "fundingRatePct" -> snapshot.fundingRate.toFloat()
                    "markIndexBasisPct" -> snapshot.markIndexBasisPct.toFloat()

                    // Categorical Features mapped via schema vocabulary
                    "botId" -> categoricalVocab["botId"]?.get(botId) ?: 0f
                    "direction" -> categoricalVocab["direction"]?.get(direction) ?: 0f
                    "smpeRegime" -> categoricalVocab["smpeRegime"]?.get(snapshot.smpeRegime) ?: 0f
                    "prevConsensusState" -> categoricalVocab["prevConsensusState"]?.get(snapshot.prevConsensusState) ?: 0f
                    "consensusState" -> categoricalVocab["consensusState"]?.get(snapshot.consensusState) ?: 0f
                    "marketHeadline" -> categoricalVocab["marketHeadline"]?.get(snapshot.marketHeadline) ?: 0f
                    "mechanicsBias" -> categoricalVocab["mechanicsBias"]?.get(snapshot.mechanicsBias) ?: 0f
                    "tradeConviction" -> categoricalVocab["tradeConviction"]?.get(snapshot.tradeConviction) ?: 0f
                    "intentState" -> categoricalVocab["intentState"]?.get(snapshot.intentState) ?: 0f
                    "invVsFlow" -> categoricalVocab["invVsFlow"]?.get(snapshot.invVsFlow) ?: 0f
                    "oiRegime" -> categoricalVocab["oiRegime"]?.get(snapshot.oiRegime) ?: 0f
                    "flowRegime" -> categoricalVocab["flowRegime"]?.get(snapshot.flowRegime) ?: 0f
                    "cvdTrend" -> categoricalVocab["cvdTrend"]?.get(snapshot.cvdTrend) ?: 0f

                    else -> 0f
                }
                inputVals[idx] = floatVal
            }

            val tensor = OnnxTensor.createTensor(env, arrayOf(inputVals))
            val inputName = session.inputNames.iterator().next()
            val outputs = session.run(mapOf(inputName to tensor))

            var winProb: Float? = null
            for (outputEntry in outputs) {
                val valObj = outputEntry.value.value
                when (valObj) {
                    is Array<*> -> {
                        val first = valObj.firstOrNull()
                        if (first is FloatArray && first.size >= 2) {
                            winProb = first[1]
                        }
                    }
                    is FloatArray -> {
                        if (valObj.size >= 2) {
                            winProb = valObj[1]
                        }
                    }
                    is List<*> -> {
                        val firstMap = valObj.firstOrNull()
                        if (firstMap is Map<*, *>) {
                            val p1 = firstMap[1L] ?: firstMap[1] ?: firstMap["1"]
                            if (p1 is Float) winProb = p1
                            else if (p1 is Double) winProb = p1.toFloat()
                        }
                    }
                }
            }

            tensor.close()
            outputs.close()

            if (winProb != null) {
                Log.d("PR_ML", "ONNX Score for $botId $direction on ${snapshot.consensusState}: ${String.format(java.util.Locale.US, "%.1f%%", winProb * 100f)}")
            }

            return winProb
        } catch (e: Exception) {
            Log.e("PR_ML", "Error scoring ONNX meta-filter for $botId $direction", e)
            return null
        }
    }
}
