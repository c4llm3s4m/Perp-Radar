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
    private var numFeatures: Int = 49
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
                numFeatures = jsonObj["num_features"]?.jsonPrimitive?.content?.toIntOrNull() ?: featureColumns.size.coerceAtLeast(49)
                recommendedThreshold = jsonObj["recommended_threshold"]?.jsonPrimitive?.content?.toFloatOrNull() ?: 0.55f

                val vocabObj = jsonObj["categorical_mappings"]?.jsonObject ?: jsonObj["categorical_vocab"]?.jsonObject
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

    private fun lookupCategorical(col: String, value: String): Float {
        val colMap = categoricalVocab[col] ?: return 0f
        return colMap[value] ?: colMap["UNKNOWN"] ?: 0f
    }

    fun score(
        botId: String,
        direction: String,
        timeframe: String,
        entryPrice: Double,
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

            val numCols = if (featureColumns.isNotEmpty()) featureColumns.size else numFeatures
            val inputVals = FloatArray(numCols)

            val adxVwapDistPct = if (entryPrice > 0.0 && snapshot.adxVwap > 0.0) {
                ((entryPrice - snapshot.adxVwap) / entryPrice) * 100.0
            } else 0.0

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
                    "adxValue" -> snapshot.adxValue.toFloat()
                    "adxVwapDistPct" -> adxVwapDistPct.toFloat()
                    "campaignScore" -> snapshot.campaignScore.toFloat()
                    "campaignConfidence" -> snapshot.campaignConfidence.toFloat()
                    "crowdingScore" -> snapshot.crowdingScore.toFloat()
                    "trapIntensity" -> snapshot.trapIntensity.toFloat()
                    "absorptionIntensity" -> snapshot.absorptionIntensity.toFloat()
                    "structuralScore" -> snapshot.structuralScore.toFloat()

                    // Categoricals
                    "botId" -> lookupCategorical("botId", botId)
                    "timeframe" -> lookupCategorical("timeframe", timeframe)
                    "direction" -> lookupCategorical("direction", direction)
                    "smpeRegime" -> lookupCategorical("smpeRegime", snapshot.smpeRegime)
                    "prevConsensusState" -> lookupCategorical("prevConsensusState", snapshot.prevConsensusState)
                    "consensusState" -> lookupCategorical("consensusState", snapshot.consensusState)
                    "marketHeadline" -> lookupCategorical("marketHeadline", snapshot.marketHeadline)
                    "mechanicsBias" -> lookupCategorical("mechanicsBias", snapshot.mechanicsBias)
                    "tradeConviction" -> lookupCategorical("tradeConviction", snapshot.tradeConviction)
                    "intentState" -> lookupCategorical("intentState", snapshot.intentState)
                    "invVsFlow" -> lookupCategorical("invVsFlow", snapshot.invVsFlow)
                    "oiRegime" -> lookupCategorical("oiRegime", snapshot.oiRegime)
                    "flowRegime" -> lookupCategorical("flowRegime", snapshot.flowRegime)
                    "cvdTrend" -> lookupCategorical("cvdTrend", snapshot.cvdTrend)
                    "campaignState" -> lookupCategorical("campaignState", snapshot.campaignState)
                    "crowdingState" -> lookupCategorical("crowdingState", snapshot.crowdingState)
                    "liquidityState" -> lookupCategorical("liquidityState", snapshot.liquidityState)
                    "absorptionState" -> lookupCategorical("absorptionState", snapshot.absorptionState)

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
