package ru.plasmadynamics.visits

import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.plugins.statuspages.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.json.Json
import ru.plasmadynamics.visits.api.*
import ru.plasmadynamics.visits.api.dto.ErrorResponse
import ru.plasmadynamics.visits.auth.JWT_AUTH
import ru.plasmadynamics.visits.auth.configureAuth
import ru.plasmadynamics.visits.auth.requireRole
import ru.plasmadynamics.visits.config.AppConfig
import ru.plasmadynamics.visits.db.DatabaseFactory
import ru.plasmadynamics.visits.domain.UserRole
import ru.plasmadynamics.visits.storage.MediaStorage

fun main() {
    val config = AppConfig.fromEnv()
    DatabaseFactory.init(config.database)
    val storage = MediaStorage(config.storage)

    embeddedServer(Netty, port = config.http.port, host = "0.0.0.0") {
        module(storage, config.jwt)
    }.start(wait = true)
}

@Suppress("DEPRECATION") // Route.intercept для проверки роли; в Ktor 3 помечен устаревшим, но корректен.
fun Application.module(
    storage: MediaStorage? = null,
    jwtConfig: AppConfig.JwtConfig = AppConfig.JwtConfig.fromEnv(),
) {
    install(ContentNegotiation) {
        json(Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        })
    }

    install(StatusPages) {
        exception<ApiException> { call, cause ->
            call.respond(cause.status, ErrorResponse(cause.message ?: "Ошибка"))
        }
        exception<IllegalArgumentException> { call, cause ->
            call.respond(HttpStatusCode.BadRequest, ErrorResponse(cause.message ?: "Некорректный запрос"))
        }
        exception<BadRequestException> { call, _ ->
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("Некорректное тело запроса"))
        }
    }

    configureAuth(jwtConfig)

    routing {
        get("/health") { call.respondText("OK") }

        // Вход доступен без токена; всё остальное — по ролям.
        authRoutes(jwtConfig)

        authenticate(JWT_AUTH) {
            route("/api/admin") {
                intercept(ApplicationCallPipeline.Call) { call.requireRole(UserRole.ADMIN) }
                usersRoutes()
                locationsRoutes()
                templatesRoutes()
                visitsRoutes()
                dashboardRoutes()
            }

            route("/api/mobile") {
                intercept(ApplicationCallPipeline.Call) { call.requireRole(UserRole.INSPECTOR) }
                if (storage != null) mediaRoutes(storage)
                mobileRoutes()
            }
        }
    }
}
