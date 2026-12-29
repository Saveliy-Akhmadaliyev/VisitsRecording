package ru.plasmadynamics.visits.mobile.net

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.hostWithPort
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import java.io.File

/**
 * REST-клиент бекенда. 10.0.2.2 — это localhost хост-машины, как его видит
 * Android-эмулятор. Для реального устройства поменять на IP машины с беком
 * (или домен в проде).
 *
 * Аутентификация: access-токен из AuthStore подставляется в заголовок
 * Authorization; 401 на защищённом эндпоинте — сигнал разлогина.
 */
const val BASE_URL = "http://10.0.2.2:8080"

/** Сессия недействительна (401) или аккаунт заблокирован (403) — нужно выйти на вход. */
class UnauthorizedException(message: String) : RuntimeException(message)

/** Ошибка входа (неверный логин/пароль, деактивация и т.п.). */
class LoginException(message: String) : RuntimeException(message)

class VisitsApi(
    private val baseUrl: String = BASE_URL,
    private val tokenProvider: () -> String? = { null },
) {

    private val client = HttpClient(OkHttp) {
        install(ContentNegotiation) {
            json(Json {
                ignoreUnknownKeys = true
                encodeDefaults = true
            })
        }
    }

    /** Вход: единый эндпоинт для админов и инспекторов (сотрудников создаёт админ). */
    suspend fun login(request: LoginRequest): LoginResponse {
        val response = client.post("$baseUrl/api/auth/login") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        if (!response.status.isSuccess()) {
            throw LoginException(response.errorMessage() ?: "Не удалось войти")
        }
        return response.body()
    }

    suspend fun presign(request: PresignRequest): PresignResponse {
        val response = client.post("$baseUrl/api/mobile/media/presign") {
            contentType(ContentType.Application.Json)
            auth()
            setBody(request)
        }
        response.ensureAuthorized()
        return response.body()
    }

    suspend fun sync(request: SyncRequest): SyncResponse {
        val response = client.post("$baseUrl/api/mobile/sync") {
            contentType(ContentType.Application.Json)
            auth()
            setBody(request)
        }
        response.ensureAuthorized()
        return response.body()
    }

    /** Прямая загрузка файла в MinIO по presigned URL (мимо бекенда). */
    suspend fun upload(uploadUrl: String, file: File, contentType: String): Boolean {
        val originalHost = io.ktor.http.Url(uploadUrl).hostWithPort
        val response: HttpResponse = client.put(devRewrite(uploadUrl)) {
            header(HttpHeaders.Host, originalHost)
            header(HttpHeaders.ContentType, contentType)
            setBody(file.readBytes())
        }
        return response.status.isSuccess()
    }

    /** Добавить Authorization: Bearer, если есть сохранённый токен. */
    private fun HttpRequestBuilder.auth() {
        tokenProvider()?.let { header(HttpHeaders.Authorization, "Bearer $it") }
    }

    private suspend fun HttpResponse.ensureAuthorized() {
        // 401 — токен недействителен; 403 — аккаунт деактивирован или нет прав.
        if (status == HttpStatusCode.Unauthorized || status == HttpStatusCode.Forbidden) {
            throw UnauthorizedException(errorMessage() ?: "Сессия истекла, войдите снова")
        }
        if (!status.isSuccess()) {
            throw RuntimeException(errorMessage() ?: "Ошибка сервера (HTTP ${status.value})")
        }
    }

    private suspend fun HttpResponse.errorMessage(): String? =
        runCatching { body<ErrorResponse>().error }.getOrNull()

    /**
     * DEV-костыль для эмулятора: presigned URL содержит хост MinIO, как его
     * видит бек (localhost:9000), а для эмулятора localhost — он сам.
     * TODO(прод): убрать; задать беку S3_ENDPOINT, доступный с телефона.
     */
    private fun devRewrite(url: String): String = url
        .replace("://localhost:", "://10.0.2.2:")
        .replace("://127.0.0.1:", "://10.0.2.2:")
}
