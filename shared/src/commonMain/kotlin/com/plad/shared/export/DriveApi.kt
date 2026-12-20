package com.plad.shared.export

import com.plad.shared.model.Recording
import com.plad.shared.model.Report
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

class DriveException(val status: Int, message: String) : Exception(message)

const val DOC_MIME = "application/vnd.google-apps.document"
private const val FOLDER_MIME = "application/vnd.google-apps.folder"
private const val API = "https://www.googleapis.com/drive/v3/files"
private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3/files"

/** Chamadas ao Drive v3 com escopo `drive.file`. Só envia texto; o áudio nunca passa por aqui. */
class DriveApi(private val http: HttpClient = HttpClient(), private val token: () -> String) {

    /** Acha a pasta [name] dentro de [parent] (ou da raiz) e cria se não existir. */
    suspend fun folder(name: String, parent: String? = null): String =
        find(name, parent ?: "root", FOLDER_MIME) ?: create(name, parent, FOLDER_MIME)

    /**
     * Grava o arquivo: atualiza [knownId] (ou o arquivo de mesmo nome na pasta) em vez de criar uma cópia.
     * [convertTo] pede ao Drive que converta o upload (HTML vira Google Docs).
     * Se o arquivo conhecido foi apagado no Drive (404), cria de novo.
     */
    suspend fun put(name: String, parent: String, bytes: ByteArray, mime: String, convertTo: String? = null, knownId: String? = null): String {
        val existing = knownId ?: find(name, parent, convertTo ?: mime)
        if (existing != null) {
            val r = http.patch("$UPLOAD/$existing") { parameter("uploadType", "multipart"); multipart(buildJsonObject { put("name", name) }, bytes, mime) }
            if (r.status.value != 404) return idOf(r)
        }
        val meta = buildJsonObject {
            put("name", name); putJsonArray("parents") { add(JsonPrimitive(parent)) }
            if (convertTo != null) put("mimeType", convertTo)
        }
        return idOf(http.post(UPLOAD) { parameter("uploadType", "multipart"); multipart(meta, bytes, mime) })
    }

    private suspend fun find(name: String, parent: String, mime: String): String? {
        val q = "name = '${name.replace("\\", "\\\\").replace("'", "\\'")}' and '$parent' in parents and mimeType = '$mime' and trashed = false"
        val r = http.request(API) { header(HttpHeaders.Authorization, "Bearer ${token()}"); parameter("q", q); parameter("fields", "files(id)") }
        val files = Json.parseToJsonElement(ok(r)).jsonObject["files"] as? JsonArray
        return files?.firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.content
    }

    private suspend fun create(name: String, parent: String?, mime: String): String {
        val meta = buildJsonObject {
            put("name", name); put("mimeType", mime)
            if (parent != null) putJsonArray("parents") { add(JsonPrimitive(parent)) }
        }
        val r = http.post(API) { header(HttpHeaders.Authorization, "Bearer ${token()}"); contentType(ContentType.Application.Json); setBody(meta.toString()) }
        return idOf(r)
    }

    private fun io.ktor.client.request.HttpRequestBuilder.multipart(meta: JsonObject, bytes: ByteArray, mime: String) {
        val b = "plad-boundary-7f3a"
        header(HttpHeaders.Authorization, "Bearer ${token()}")
        contentType(ContentType.parse("multipart/related; boundary=$b"))
        setBody("--$b\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$meta\r\n--$b\r\nContent-Type: $mime\r\n\r\n".encodeToByteArray() + bytes + "\r\n--$b--".encodeToByteArray())
    }

    private suspend fun idOf(r: HttpResponse): String = Json.parseToJsonElement(ok(r)).jsonObject["id"]!!.jsonPrimitive.content

    private suspend fun ok(r: HttpResponse): String {
        val body = r.bodyAsText()
        if (!r.status.isSuccess()) throw DriveException(r.status.value, "Drive respondeu ${r.status.value}: ${body.take(200)}")
        return body
    }
}

/** Pastas do relatório no Drive, da raiz para dentro. [organize]: month | type | single. */
fun driveFolders(root: String, organize: String, rec: Recording, report: Report): List<String> = listOf(root) + when (organize) {
    "month" -> listOf(monthKey(rec.startedAt))
    "type" -> listOf(when (report.analise.foco) { "vendas" -> "Vendas"; "equipe" -> "Equipe"; else -> "Geral" })
    else -> emptyList()
}

fun driveFileName(rec: Recording, report: Report): String = "${dayTimeKey(rec.startedAt)} – ${report.titulo}".replace('/', '-')
