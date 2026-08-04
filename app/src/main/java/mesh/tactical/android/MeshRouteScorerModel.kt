package mesh.tactical.android

import org.json.JSONObject
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt

const val MESH_ROUTE_SCORER_ASSET = "mesh_route_scorer_v1.json"
const val MESH_ROUTE_SCORER_VERSION = "mesh-route-scorer-v1"
const val MESH_ROUTE_SCORER_TYPE = "logistic_regression"

internal const val DEFAULT_MESH_ROUTE_SCORER_JSON = """
{
  "version": "mesh-route-scorer-v1",
  "modelType": "logistic_regression",
  "description": "Offline tactical mesh route scorer. Fixed v1 weights packaged in APK; no LLM, no training on device, no network dependency.",
  "features": [
    "connected",
    "trusted",
    "freshness",
    "delivery_success_rate",
    "failure_rate",
    "battery",
    "traffic_priority"
  ],
  "intercept": -4.2,
  "weights": {
    "connected": 2.4,
    "trusted": 1.2,
    "freshness": 1.4,
    "delivery_success_rate": 1.8,
    "failure_rate": -1.6,
    "battery": 0.7,
    "traffic_priority": 0.3
  },
  "scoreBounds": {
    "minPercent": 1,
    "maxPercent": 99
  },
  "calibration": {
    "goodPercent": 78,
    "degradedPercent": 45,
    "criticalCapPercent": 35
  },
  "privacy": {
    "usesPlaintextPayload": false,
    "usesFullDeviceGraph": false,
    "requiresInternet": false
  }
}
"""

data class MeshRouteFeatureVector(
    val connected: Double,
    val trusted: Double,
    val freshness: Double,
    val deliverySuccessRate: Double,
    val failureRate: Double,
    val battery: Double,
    val trafficPriority: Double,
)

data class MeshRouteScorerWeights(
    val connected: Double,
    val trusted: Double,
    val freshness: Double,
    val deliverySuccessRate: Double,
    val failureRate: Double,
    val battery: Double,
    val trafficPriority: Double,
)

data class MeshRouteScorerCalibration(
    val goodPercent: Int,
    val degradedPercent: Int,
    val criticalCapPercent: Int,
)

data class MeshRouteScorerModel(
    val version: String,
    val modelType: String,
    val intercept: Double,
    val weights: MeshRouteScorerWeights,
    val minScorePercent: Int,
    val maxScorePercent: Int,
    val calibration: MeshRouteScorerCalibration,
)

internal val DefaultMeshRouteScorerModel: MeshRouteScorerModel by lazy {
    parseMeshRouteScorerModel(DEFAULT_MESH_ROUTE_SCORER_JSON)
}

fun parseMeshRouteScorerModel(rawJson: String): MeshRouteScorerModel {
    val json = JSONObject(rawJson)
    val version = json.getString("version")
    val modelType = json.getString("modelType")
    require(version == MESH_ROUTE_SCORER_VERSION) { "unsupported route scorer version: $version" }
    require(modelType == MESH_ROUTE_SCORER_TYPE) { "unsupported route scorer type: $modelType" }
    val weights = json.getJSONObject("weights")
    val bounds = json.getJSONObject("scoreBounds")
    val calibration = json.getJSONObject("calibration")
    val privacy = json.getJSONObject("privacy")
    require(!privacy.optBoolean("usesPlaintextPayload", true)) { "route scorer must not use plaintext payload" }
    require(!privacy.optBoolean("usesFullDeviceGraph", true)) { "route scorer must not use full device graph" }
    require(!privacy.optBoolean("requiresInternet", true)) { "route scorer must not require internet" }
    return MeshRouteScorerModel(
        version = version,
        modelType = modelType,
        intercept = finiteDouble(json.getDouble("intercept"), "intercept"),
        weights = MeshRouteScorerWeights(
            connected = finiteDouble(weights.getDouble("connected"), "connected"),
            trusted = finiteDouble(weights.getDouble("trusted"), "trusted"),
            freshness = finiteDouble(weights.getDouble("freshness"), "freshness"),
            deliverySuccessRate = finiteDouble(weights.getDouble("delivery_success_rate"), "delivery_success_rate"),
            failureRate = finiteDouble(weights.getDouble("failure_rate"), "failure_rate"),
            battery = finiteDouble(weights.getDouble("battery"), "battery"),
            trafficPriority = finiteDouble(weights.getDouble("traffic_priority"), "traffic_priority"),
        ),
        minScorePercent = bounds.getInt("minPercent").coerceIn(0, 100),
        maxScorePercent = bounds.getInt("maxPercent").coerceIn(0, 100),
        calibration = MeshRouteScorerCalibration(
            goodPercent = calibration.getInt("goodPercent").coerceIn(0, 100),
            degradedPercent = calibration.getInt("degradedPercent").coerceIn(0, 100),
            criticalCapPercent = calibration.getInt("criticalCapPercent").coerceIn(0, 100),
        ),
    ).also { model ->
        require(model.minScorePercent <= model.maxScorePercent) { "invalid route scorer score bounds" }
        require(model.calibration.degradedPercent <= model.calibration.goodPercent) { "invalid route scorer calibration thresholds" }
    }
}

internal fun meshRouteFeatureVector(
    link: MeshLinkSnapshot,
    nowEpochMs: Long,
    trafficClass: MeshTrafficClass,
): MeshRouteFeatureVector {
    val attempts = link.successfulDeliveries + link.failedDeliveries
    val deliverySuccessRate = if (attempts == 0) 0.65 else link.successfulDeliveries.toDouble() / attempts
    val failureRate = if (attempts == 0) 0.0 else link.failedDeliveries.toDouble() / attempts
    val freshness = link.lastSeenEpochMs?.let { lastSeen ->
        val ageMs = max(0L, nowEpochMs - lastSeen)
        when {
            ageMs <= 30_000L -> 1.0
            ageMs <= 180_000L -> 0.75
            ageMs <= 900_000L -> 0.45
            else -> 0.20
        }
    } ?: 0.50
    return MeshRouteFeatureVector(
        connected = if (link.connected) 1.0 else 0.0,
        trusted = if (link.trusted) 1.0 else 0.0,
        freshness = freshness,
        deliverySuccessRate = deliverySuccessRate.coerceIn(0.0, 1.0),
        failureRate = failureRate.coerceIn(0.0, 1.0),
        battery = (link.batteryPercent?.coerceIn(0, 100) ?: 70) / 100.0,
        trafficPriority = trafficClass.priority.toDouble() / MeshTrafficClass.CONTROL.priority,
    )
}

internal fun scoreMeshRouteWithModel(
    model: MeshRouteScorerModel,
    features: MeshRouteFeatureVector,
): Int {
    val z = model.intercept +
        model.weights.connected * features.connected +
        model.weights.trusted * features.trusted +
        model.weights.freshness * features.freshness +
        model.weights.deliverySuccessRate * features.deliverySuccessRate +
        model.weights.failureRate * features.failureRate +
        model.weights.battery * features.battery +
        model.weights.trafficPriority * features.trafficPriority
    return (sigmoid(z) * 100.0)
        .roundToInt()
        .coerceIn(model.minScorePercent, model.maxScorePercent)
}

private fun sigmoid(value: Double): Double = 1.0 / (1.0 + exp(-value))

private fun finiteDouble(value: Double, name: String): Double {
    require(value.isFinite()) { "$name must be finite" }
    return value
}
