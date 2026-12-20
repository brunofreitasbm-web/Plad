package com.plad.shared.export

import com.plad.shared.model.*
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class DriveApiTest {
    private val calls = mutableListOf<Pair<HttpRequestData, String>>()

    /** Drive falso: pastas e arquivos ficam em [existing] (nome -> id); o resto é criado com ids novos. */
    private fun api(existing: Map<String, String> = emptyMap(), missingId: String? = null): DriveApi {
        var n = 0
        val engine = MockEngine { req ->
            val body = String(req.body.toByteArray())
            calls += req to body
            val json = headersOf(HttpHeaders.ContentType, "application/json")
            val url = req.url.toString()
            when {
                req.method == HttpMethod.Get -> {
                    val q = req.url.parameters["q"]!!
                    val hit = existing.entries.firstOrNull { "name = '${it.key}'" in q }
                    respond(if (hit != null) """{"files":[{"id":"${hit.value}"}]}""" else """{"files":[]}""", headers = json)
                }
                req.method == HttpMethod.Patch && missingId != null && url.contains(missingId) -> respond("{}", HttpStatusCode.NotFound, json)
                else -> respond("""{"id":"new${++n}"}""", headers = json)
            }
        }
        return DriveApi(HttpClient(engine)) { "tok" }
    }

    private val html = "<h1>Olá</h1>".encodeToByteArray()

    @Test fun createsRootThenMonthThenConvertsHtmlToGoogleDoc() = runTest {
        val api = api()
        val root = api.folder("Plad"); val month = api.folder("2026-12", root)
        val doc = api.put("2026-12-20 14h30 – Proposta", month, html, "text/html", convertTo = DOC_MIME)

        val creates = calls.filter { it.first.method == HttpMethod.Post }
        assertEquals(3, creates.size)
        assertContains(creates[0].second, "\"name\":\"Plad\""); assertContains(creates[0].second, "application/vnd.google-apps.folder")
        assertContains(creates[1].second, "\"parents\":[\"$root\"]")
        val up = creates[2]
        assertEquals("multipart", up.first.url.parameters["uploadType"])
        assertContains(up.first.url.toString(), "/upload/drive/v3/files")
        assertContains(up.second, "\"mimeType\":\"$DOC_MIME\""); assertContains(up.second, "\"parents\":[\"$month\"]")
        assertContains(up.second, "Content-Type: text/html"); assertContains(up.second, "<h1>Olá</h1>")
        assertEquals("Bearer tok", up.first.headers[HttpHeaders.Authorization])
        assertEquals("new3", doc)
    }

    @Test fun reusesExistingFolders() = runTest {
        val api = api(existing = mapOf("Plad" to "rootId"))
        assertEquals("rootId", api.folder("Plad"))
        assertFalse(calls.any { it.first.method == HttpMethod.Post })
    }

    @Test fun knownDocIsUpdatedNotCopied() = runTest {
        val id = api().put("x", "month", html, "text/html", convertTo = DOC_MIME, knownId = "doc42")
        assertEquals("new1", id)   // o Drive devolve o id; o que importa é a chamada abaixo
        val r = calls.single().first
        assertEquals(HttpMethod.Patch, r.method)
        assertContains(r.url.toString(), "/upload/drive/v3/files/doc42")
    }

    @Test fun sameNameInFolderIsUpdatedToo() = runTest {
        api(existing = mapOf("rel" to "docA")).put("rel", "month", html, "text/html", convertTo = DOC_MIME)
        assertEquals(listOf(HttpMethod.Get, HttpMethod.Patch), calls.map { it.first.method })
        assertContains(calls[1].first.url.toString(), "/files/docA")
    }

    @Test fun deletedDocIsCreatedAgain() = runTest {
        api(missingId = "gone").put("x", "month", html, "text/html", convertTo = DOC_MIME, knownId = "gone")
        assertEquals(listOf(HttpMethod.Patch, HttpMethod.Post), calls.map { it.first.method })
    }

    @Test fun errorsCarryTheStatus() = runTest {
        val http = HttpClient(MockEngine { respond("no", HttpStatusCode.Forbidden) })
        val e = runCatching { DriveApi(http) { "t" }.folder("Plad") }.exceptionOrNull() as DriveException
        assertEquals(403, e.status)
    }

    @Test fun folderAndFileNames() {
        val rec = Recording(startedAt = 1_797_777_000_000)
        val rep = Report(titulo = "A/B", resumo = "", analise = Analysis(foco = "vendas"))
        assertEquals(listOf("Plad", monthKey(rec.startedAt)), driveFolders("Plad", "month", rec, rep))
        assertEquals(listOf("Plad", "Vendas"), driveFolders("Plad", "type", rec, rep))
        assertEquals(listOf("Plad"), driveFolders("Plad", "single", rec, rep))
        assertContains(driveFileName(rec, rep), "A-B")
    }
}
