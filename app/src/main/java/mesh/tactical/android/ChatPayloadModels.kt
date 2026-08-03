package mesh.tactical.android

import org.json.JSONObject
import java.util.Base64

internal const val MAX_CHAT_TEXT_BYTES = 2_048
internal const val MAX_CHAT_IMAGE_BYTES = 90_000

enum class ChatAttachmentType {
    IMAGE,
}

data class ChatAttachment(
    val type: ChatAttachmentType,
    val mimeType: String,
    val dataBase64: String,
)

data class ParsedChatPayload(
    val body: String,
    val attachment: ChatAttachment? = null,
)

internal fun chatTextPayload(body: String): String = JSONObject().apply {
    put("kind", "text")
    put("body", body)
}.toString()

internal fun chatImagePayload(caption: String, mimeType: String, imageBytes: ByteArray): String? {
    if (imageBytes.isEmpty() || imageBytes.size > MAX_CHAT_IMAGE_BYTES) return null
    val normalizedMime = when (mimeType.lowercase()) {
        "image/png" -> "image/png"
        else -> "image/jpeg"
    }
    return JSONObject().apply {
        put("kind", "image")
        put("body", caption.take(512))
        put("attachment", JSONObject().apply {
            put("type", ChatAttachmentType.IMAGE.name)
            put("mimeType", normalizedMime)
            put("data", Base64.getUrlEncoder().withoutPadding().encodeToString(imageBytes))
        })
    }.toString()
}

internal fun parseChatPayload(raw: String): ParsedChatPayload {
    val json = runCatching { JSONObject(raw) }.getOrNull() ?: return ParsedChatPayload(raw)
    return when (json.optString("kind")) {
        "image" -> {
            val attachmentJson = json.optJSONObject("attachment")
            val attachment = attachmentJson?.let {
                val data = it.optString("data")
                if (data.isBlank()) {
                    null
                } else {
                    ChatAttachment(
                        type = runCatching { ChatAttachmentType.valueOf(it.optString("type")) }.getOrDefault(ChatAttachmentType.IMAGE),
                        mimeType = it.optString("mimeType", "image/jpeg"),
                        dataBase64 = data,
                    )
                }
            }
            ParsedChatPayload(json.optString("body"), attachment)
        }
        "text" -> ParsedChatPayload(json.optString("body"))
        else -> ParsedChatPayload(raw)
    }
}
