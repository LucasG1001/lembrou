package tech.gomeslab.lembrou.feature.capture.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import tech.gomeslab.lembrou.feature.capture.domain.CaptureProblem
import tech.gomeslab.lembrou.feature.capture.domain.MAX_READINGS
import tech.gomeslab.lembrou.feature.capture.domain.NO_CATEGORY
import tech.gomeslab.lembrou.feature.capture.domain.WEEKDAY_CODES
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import javax.inject.Inject
import javax.inject.Singleton

class CaptureException(val problem: CaptureProblem) : Exception(problem.name)

/** Uma frase, uma resposta em JSON. A chave vai só no cabeçalho e nenhuma mensagem de erro a repete. */
@Singleton
class GeminiClient @Inject constructor() {
    /** Trocado só nos testes, por um servidor local. */
    @Volatile var address = "https://generativelanguage.googleapis.com/v1beta/interactions"

    /** O texto que o modelo escreveu. Falhas viram CaptureException. */
    suspend fun ask(key: String, model: String, instruction: String, phrase: String, categories: List<String>): String = withContext(Dispatchers.IO) {
        val body = request(model, instruction, phrase, categories).toString().toByteArray()
        val connection = URI(address).toURL().openConnection() as HttpURLConnection
        val (code, reply) = suspendCancellableCoroutine { wait ->
            // Desistir de esperar derruba a conexão em vez de deixá-la pendurada.
            wait.invokeOnCancellation { connection.disconnect() }
            wait.resumeWith(runCatching { connection.exchange(key, body) })
        }
        if (code != HttpURLConnection.HTTP_OK) throw CaptureException(problemOf(code, reply))
        textOf(reply) ?: throw CaptureException(CaptureProblem.UNREADABLE)
    }

    private fun HttpURLConnection.exchange(key: String, body: ByteArray): Pair<Int, String> = try {
        requestMethod = "POST"
        connectTimeout = CONNECT_MILLIS
        readTimeout = READ_MILLIS
        doOutput = true
        setRequestProperty("Content-Type", "application/json; charset=utf-8")
        setRequestProperty("Api-Revision", "2026-05-20")
        setRequestProperty("x-goog-api-key", key)
        setFixedLengthStreamingMode(body.size)
        outputStream.use { it.write(body) }
        val code = responseCode
        code to (if (code < 400) inputStream else errorStream).text()
    } catch (_: SocketTimeoutException) {
        throw CaptureException(CaptureProblem.SLOW)
    } catch (_: IOException) {
        throw CaptureException(CaptureProblem.OFFLINE)
    } finally {
        disconnect()
    }

    private fun InputStream?.text(): String = this?.use { it.readBytes().decodeToString() }.orEmpty()

    private companion object {
        const val CONNECT_MILLIS = 10_000
        const val READ_MILLIS = 25_000
    }
}

internal fun problemOf(code: Int, reply: String): CaptureProblem = when {
    code == 401 || code == 403 || "api key" in reply.lowercase() || "api_key" in reply.lowercase() -> CaptureProblem.KEY
    code == 404 -> CaptureProblem.MODEL
    code == 429 -> CaptureProblem.LIMIT
    code >= 500 -> CaptureProblem.BUSY
    else -> CaptureProblem.REFUSED
}

/** A resposta é uma lista de etapas; o raciocínio vem misturado e não interessa. */
internal fun textOf(reply: String): String? = runCatching {
    val root = Json.parseToJsonElement(reply) as JsonObject
    if (root.text("status") != "completed") return null
    root.list("steps").filter { it.text("type") == "model_output" }
        .flatMap { it.list("content") }.filter { it.text("type") == "text" }
        .joinToString("") { it.text("text").orEmpty() }.ifBlank { null }
}.getOrNull()

private fun JsonObject.text(name: String): String? = (get(name) as? JsonPrimitive)?.contentOrNull
private fun JsonObject.list(name: String): List<JsonObject> = (get(name) as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()

internal fun request(model: String, instruction: String, phrase: String, categories: List<String>): JsonObject = buildJsonObject {
    put("model", model)
    // Sem isto o Google guarda cada pedido.
    put("store", false)
    put("system_instruction", instruction)
    put("input", phrase)
    putJsonObject("generation_config") {
        put("thinking_level", "low")
        put("max_output_tokens", 8192)
    }
    putJsonObject("response_format") {
        put("type", "text")
        put("mime_type", "application/json")
        put("schema", schema(categories))
    }
}

private fun schema(categories: List<String>): JsonObject = record {
    putJsonObject("reminders") {
        put("type", "array")
        put("maxItems", MAX_READINGS)
        put("items", record {
            type("title", "string")
            optional("note", "string")
            optional("date", "string")
            optional("time", "string")
            optional("in_minutes", "integer")
            choice("category", categories.filter { it.isNotBlank() } + NO_CATEGORY)
            putJsonObject("early_minutes") { put("type", "array"); putJsonObject("items") { put("type", "integer") } }
            put("repeat", record {
                choice("unit", listOf("none", "day", "week", "month", "year"))
                type("every", "integer")
                putJsonObject("weekdays") { put("type", "array"); put("items", options(WEEKDAY_CODES)) }
                choice("month_day", listOf("same_day", "last_day", "same_weekday", "last_weekday"))
                optional("until", "string")
            })
        })
    }
}

/** Objeto com todos os campos obrigatórios: campo que falta é campo que o modelo esqueceu de pensar. */
private fun record(fields: JsonObjectBuilder.() -> Unit): JsonObject {
    val properties = buildJsonObject(fields)
    return buildJsonObject {
        put("type", "object")
        put("properties", properties)
        putJsonArray("required") { properties.keys.forEach { add(it) } }
    }
}

private fun JsonObjectBuilder.type(name: String, type: String) { putJsonObject(name) { put("type", type) } }
private fun JsonObjectBuilder.optional(name: String, type: String) { putJsonObject(name) { putJsonArray("type") { add(type); add("null") } } }
private fun JsonObjectBuilder.choice(name: String, values: List<String>) { put(name, options(values)) }
private fun options(values: List<String>): JsonElement = buildJsonObject {
    put("type", "string")
    putJsonArray("enum") { values.distinct().forEach { add(it) } }
}
