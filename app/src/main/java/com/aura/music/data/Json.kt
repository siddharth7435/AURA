package com.aura.music.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive

fun JsonObject.obj(key: String): JsonObject? = get(key) as? JsonObject
fun JsonObject.array(key: String): List<JsonElement> = (get(key) as? JsonArray)?.toList().orEmpty()
fun JsonElement?.stringValue(): String? = when (this) {
    is JsonPrimitive -> jsonPrimitive.contentOrNull?.takeIf { it.isNotBlank() }
    else -> null
}
fun JsonObject.string(vararg keys: String): String? = keys.firstNotNullOfOrNull { get(it).stringValue() }
fun JsonObject.long(vararg keys: String): Long? = keys.firstNotNullOfOrNull { get(it).stringValue()?.toLongOrNull() }
fun JsonObject.int(vararg keys: String): Int? = keys.firstNotNullOfOrNull { get(it).stringValue()?.toIntOrNull() }

fun JsonElement.objects(): List<JsonObject> = when (this) {
    is JsonObject -> listOf(this)
    is JsonArray -> mapNotNull { it as? JsonObject }
    else -> emptyList()
}

fun JsonElement.walkObjects(): Sequence<JsonObject> = sequence {
    when (this@walkObjects) {
        is JsonObject -> {
            yield(this@walkObjects)
            values.forEach { yieldAll(it.walkObjects()) }
        }
        is JsonArray -> forEach { yieldAll(it.walkObjects()) }
        else -> Unit
    }
}

fun artworkFrom(value: JsonElement?): String? {
    val candidates = when (value) {
        is JsonArray -> value.mapNotNull { it.stringValue() }
        is JsonObject -> listOfNotNull(value.string("url", "src"))
        else -> listOfNotNull(value.stringValue())
    }
    return candidates.lastOrNull { it.startsWith("http") }?.replaceFirst("http://", "https://")
}
