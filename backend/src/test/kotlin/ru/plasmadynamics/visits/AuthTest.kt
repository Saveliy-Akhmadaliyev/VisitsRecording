package ru.plasmadynamics.visits

import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import ru.plasmadynamics.visits.auth.issueToken
import ru.plasmadynamics.visits.config.AppConfig
import ru.plasmadynamics.visits.domain.UserRole
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Проверка защиты маршрутов. Не ходит в БД: маршруты отклоняются на этапе
 * аутентификации/авторизации ДО обработчика (401/403).
 */
class AuthTest {

    private val jwt = AppConfig.JwtConfig(secret = "test-secret", ttlSeconds = 3600)

    private fun token(role: UserRole) = issueToken(jwt, UUID.randomUUID(), role)

    @Test
    fun adminWithoutTokenReturns401() = testApplication {
        application { module(jwtConfig = jwt) }
        val response = client.get("/api/admin/users")
        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun mobileWithoutTokenReturns401() = testApplication {
        application { module(jwtConfig = jwt) }
        val response = client.post("/api/mobile/sync") {
            contentType(ContentType.Application.Json)
            setBody("{}")
        }
        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun inspectorTokenOnAdminReturns403() = testApplication {
        application { module(jwtConfig = jwt) }
        val response = client.get("/api/admin/users") { bearerAuth(token(UserRole.INSPECTOR)) }
        assertEquals(HttpStatusCode.Forbidden, response.status)
    }

    @Test
    fun adminTokenOnMobileReturns403() = testApplication {
        application { module(jwtConfig = jwt) }
        val response = client.post("/api/mobile/sync") {
            contentType(ContentType.Application.Json)
            setBody("{}")
            bearerAuth(token(UserRole.ADMIN))
        }
        assertEquals(HttpStatusCode.Forbidden, response.status)
    }
}
