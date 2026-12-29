package ru.plasmadynamics.visits.api

import at.favre.lib.crypto.bcrypt.BCrypt
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction
import ru.plasmadynamics.visits.api.dto.LoginRequest
import ru.plasmadynamics.visits.api.dto.LoginResponse
import ru.plasmadynamics.visits.auth.issueToken
import ru.plasmadynamics.visits.config.AppConfig
import ru.plasmadynamics.visits.tables.UsersTable

/**
 * Аутентификация: POST /api/auth/login
 * Единый эндпоинт для админов и инспекторов. Сотрудников создаёт только админ
 * в админке (POST /api/admin/users) — регистрации на мобилке нет.
 */
fun Route.authRoutes(jwtConfig: AppConfig.JwtConfig) {
    route("/api/auth") {
        post("/login") {
            val req = call.receive<LoginRequest>()
            if (req.login.isBlank() || req.password.isBlank()) {
                throw ApiException(HttpStatusCode.BadRequest, "Логин и пароль обязательны")
            }

            val user = transaction {
                val row = UsersTable.selectAll().where { UsersTable.login eq req.login }.singleOrNull()
                    ?: throw ApiException(HttpStatusCode.Unauthorized, "Неверный логин или пароль")
                val verified = BCrypt.verifyer()
                    .verify(req.password.toCharArray(), row[UsersTable.passwordHash]).verified
                if (!verified) throw ApiException(HttpStatusCode.Unauthorized, "Неверный логин или пароль")
                if (!row[UsersTable.isActive]) {
                    throw ApiException(HttpStatusCode.Forbidden, "Учётная запись деактивирована")
                }
                row.toUserOut()
            }

            call.respond(LoginResponse(token = issueToken(jwtConfig, user.id, user.role), user = user))
        }
    }
}
