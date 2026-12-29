package ru.plasmadynamics.visits.auth

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.jwt
import ru.plasmadynamics.visits.api.ApiException
import ru.plasmadynamics.visits.config.AppConfig
import ru.plasmadynamics.visits.domain.UserRole
import java.util.Date
import java.util.UUID

/** Имя провайдера аутентификации (JWT bearer). */
const val JWT_AUTH = "auth-jwt"

private const val ISSUER = "visits-backend"
private const val AUDIENCE = "visits-app"
private const val REALM = "visits"

/** Аутентифицированный пользователь: id + роль из JWT. */
data class AuthUser(val id: UUID, val role: UserRole)

/** Выпустить access-токен (HS256) для пользователя с ролью. */
fun issueToken(config: AppConfig.JwtConfig, userId: UUID, role: UserRole): String {
    val now = Date()
    return JWT.create()
        .withIssuer(ISSUER)
        .withAudience(AUDIENCE)
        .withSubject(userId.toString())
        .withClaim("role", role.name)
        .withIssuedAt(now)
        .withExpiresAt(Date(now.time + config.ttlSeconds * 1000))
        .sign(Algorithm.HMAC256(config.secret))
}

/** Установить JWT-аутентификацию: проверка подписи/signature и извлечение AuthUser. */
fun Application.configureAuth(config: AppConfig.JwtConfig) {
    install(Authentication) {
        jwt(JWT_AUTH) {
            realm = REALM
            verifier(
                JWT.require(Algorithm.HMAC256(config.secret))
                    .withIssuer(ISSUER)
                    .withAudience(AUDIENCE)
                    .build(),
            )
            validate { credential ->
                val id = credential.payload.subject
                    ?.let { runCatching { UUID.fromString(it) }.getOrNull() }
                val role = credential.payload.getClaim("role")?.asString()
                    ?.let { runCatching { UserRole.valueOf(it) }.getOrNull() }
                if (id != null && role != null) AuthUser(id, role) else null
            }
        }
    }
}

/**
 * Текущий пользователь с проверкой роли. Вызывается внутри `authenticate(JWT_AUTH)`,
 * где principal уже установлен; роль проверяем дополнительно (403 при несовпадении).
 */
fun ApplicationCall.requireRole(role: UserRole): AuthUser {
    val user = authentication.principal<AuthUser>()
        ?: throw ApiException(HttpStatusCode.Unauthorized, "Требуется аутентификация")
    if (user.role != role) throw ApiException(HttpStatusCode.Forbidden, "Недостаточно прав")
    return user
}
