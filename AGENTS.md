# AGENTS.md

Контекст для AI-агентов (OpenCode и др.), работающих в этом репозитории.

## Проект

Мобильный инструмент для полевых сотрудников: фиксация проверок на объектах по шаблонам (фото, оценки, проблемы) + веб-админка для планирования и контроля. Заказчик: ООО «ПЛАЗМА ДИНАМИКА».

Первоисточники (не удалять и не переименовывать):
- `Требования/` — требования заказчика и решения куратора
- `Сущности для бека.md` — модель данных (схема БД)
- `идеи/Возможный crud.md` — контракт REST API для админки

## Архитектура и поток данных

Monorepo:

| Пакет | Стек | Роль |
|---|---|---|
| `backend/` | Kotlin + Ktor + Exposed + PostgreSQL (Flyway) | REST API + JWT: шаблоны, визиты, результаты, пользователи |
| `admin/` | React + TypeScript (Vite) | Создание шаблонов, назначение визитов, просмотр результатов, дашборд, календарь |
| `mobile/` | Android, Kotlin + Jetpack Compose | Приложение полевого сотрудника |
| `docs/` | — | Схема архитектуры, спецификации, гайды для персонала (часть сдачи, не опционально) |

Поток данных: админка создаёт Visit по Template и назначает исполнителю из списка → мобильное приложение забирает назначения при синке (pull, не push) → исполнитель заполняет форму офлайн (Room) → при появлении сети WorkManager отправляет результаты и медиа на бек → результаты видны в админке. Медиа лежат в MinIO (S3), бек хранит только метаданные.

## Backend

- Таблицы Exposed: `backend/src/main/kotlin/ru/plasmadynamics/visits/tables/`; миграции Flyway: `backend/src/main/resources/db/migration/`, применяются автоматически при старте приложения.
- Схема БД = `Сущности для бека.md`, контракт API = `идеи/Возможный crud.md`. Отклонения от схемы БД (зафиксированы по итогам обсуждения, все — в миграции V2):
  - `updated_at` добавлен в `locations`, `templates`, `template_fields` — для delta-sync с мобилкой.
  - `templates.origin_id` — все версии одного шаблона ссылаются на id первой версии (группировка в списке админки).
  - Статус `CANCELLED` вместо `OVERDUE`: «просрочен» вычисляется на лету (PLANNED + `scheduled_at < now`), в API возвращается как статус `OVERDUE`.
  - Сид-пользователи для разработки: `admin`/`admin123` (ADMIN), `inspector`/`inspector123` (INSPECTOR).
- Аутентификация: `POST /api/auth/login` (логин+пароль, bcrypt, JWT HS256; claims `sub`=id, `role`, `exp`). Закрыты по ролям: `/api/admin/*` — ADMIN, `/api/mobile/*` — INSPECTOR; `/health` и `/api/auth/login` открыты. `admin_id` визита берётся из JWT, `inspectorId` синка — из JWT (`sub`). Секрет/время жизни токена — `JWT_SECRET`/`JWT_TTL_SECONDS` (дефолты в `AppConfig`). Единый access-токен (30 дней), refresh-токена нет.
- `PUT /api/admin/templates/{id}` создаёт новую версию (новый UUID, version+1), старую архивирует — редактирования строк версий нет.
- Новые отклонения от первоисточников фиксировать в этом файле.
- Конфиг — переменные окружения: `DATABASE_URL`, `DATABASE_USER`, `DATABASE_PASSWORD`, `PORT` (дефолты совпадают с docker-compose.yml).

## Mobile API (для мобильного приложения)

- Контракт — `идеи/mobile_api.md`, реализация с аутентификацией (JWT, роль INSPECTOR).
- `POST /api/mobile/media/presign` — presigned PUT-ссылки для прямой загрузки фото в MinIO (мимо бека). Ключ `visits/{visitId}/{fileId}{ext}`, ссылка живёт 30 минут. Тело: `{"files": [{"fileId", "visitId", "contentType"}]}`.
- `POST /api/mobile/sync` — push + pull одним запросом:
  - push: `{"lastSyncedAt", "changes": {"visits", "answers", "mediaFiles"}}` — upsert по PK (id генерируются на телефоне, повторная отправка не создаёт дублей); если визит на сервере уже COMPLETED — входящий статус игнорируется (метаданные обновляются); инспектор определяется JWT-токеном;
  - pull: `{"serverTime", "updates": {"visits", "templates", "locations"}}` — визиты инспектора + шаблоны/объекты, на которые они ссылаются, плюс всё с `updatedAt > lastSyncedAt`; `lastSyncedAt = null` — первая синхронизация, сервер отдаёт всё. Телефон передаёт в следующий запрос `serverTime` из прошлого ответа (часам телефона доверять нельзя).
- Отклонения от `идеи/mobile_api.md`: camelCase вместо snake_case; `is_deleted` нет — «мягкое удаление» = статус CANCELLED (телефон убирает визит сам); `locations` отдельным списком в ответе, а не вложены в визит (иначе телефон не узнает о правке объекта без визитов); `inspectorId` синка берётся из JWT (`sub`), в теле запроса его нет.
- Код: `api/MobileRoutes.kt`, `api/MediaRoutes.kt`, `api/AuthRoutes.kt`, `api/dto/MobileDtos.kt`, `auth/Auth.kt`, `storage/MediaStorage.kt`.
- Авторизация на уровне объектов: presign и push (visits/answers/mediaFiles) проверяют, что визит принадлежит текущему инспектору (иначе 404 — не раскрываем чужой визит). Деактивированный админом инспектор блокируется на каждом запросе (`requireActiveInspector`, 403) — токен остаётся, но синк перестаёт проходить, мобилка разлогинивает.
- Конфиг MinIO: `S3_ENDPOINT`, `S3_ACCESS_KEY`, `S3_SECRET_KEY`, `S3_BUCKET` (дефолты: `http://localhost:9000` / `minioadmin` / `minioadmin` / `visits-media`). Bucket создаётся автоматически при первом presign.

## Mobile (Android-приложение)

- Стек: Kotlin + Jetpack Compose, Room, WorkManager, Ktor-клиент + kotlinx.serialization. Ручной DI (`App.container`), без Hilt — минимальность намеренная.
- План — `идеи/roadmap_mobile.md` (этап 1 MVP), локальная схема — `идеи/entities_mobile.md`. Что готово/осталось — `mobile/README.md`.
- Структура: `db/` — Room (5 таблиц: templates, template_fields, visits, visit_answers, media_files; статусы `SYNCED`/`PENDING_SYNC` и `NOT_UPLOADED`/`UPLOADED_TO_S3`); `net/` — DTO (зеркалят `backend/.../api/dto/MobileDtos.kt`, менять синхронно) + Ktor-клиент; `sync/` — SyncRepository (ядро push/pull) + SyncWorker + SyncPrefs; `ui/` — 3 экрана (список, детали, чек-лист), навигация без nav-библиотеки.
- Логика синка: фото грузятся в MinIO ДО отправки отчёта; push — визиты PENDING_SYNC + ответы + s3Key; pull применяется с last-write-wins (локальные PENDING_SYNC не перезаписываются; IN_PROGRESS не сбрасывается админским переносом); CANCELLED с сервера = удалить визит локально (каскад + удаление файлов фото).
- Аутентификация: экран входа (логин/пароль, регистрации нет — сотрудников создаёт админ), JWT хранится в `EncryptedSharedPreferences` (Android Keystore), подставляется в `Authorization` на `/api/mobile/*`. При 401 токен стирается → экран входа; при смене пользователя локальная Room и неотправленные фото очищаются. Код: `auth/AuthStore.kt`, `auth/AuthRepository.kt`, `ui/LoginScreen.kt`.
- DEV-допущения (убрать при проде): presigned-URL с localhost переписывается на 10.0.2.2 для эмулятора (`devRewrite` в `net/Api.kt`); `BASE_URL = http://10.0.2.2:8080`.
- Отклонения от roadmap_mobile.md (зафиксировано): без Hilt (ручной DI), камера — системный интент вместо CameraX, геолокация — LocationManager вместо FusedLocationProviderClient. Остальное — TODO в `mobile/README.md`.
- Сборка: `cd mobile && ./gradlew assembleDebug`. compileSdk 37 (SDK с машины разработчика), minSdk 26.

## Admin (веб-админка)

- Стек: React 18 + TypeScript + Vite, без UI-кита и без роутера — минимальность намеренная.
- Запуск: `cd admin && npm install && npm run dev` → http://localhost:5173 (Vite-прокси `/api` → `http://localhost:8080`, бек должен быть запущен).
- Структура: `src/api.ts` — весь REST-клиент (токен в localStorage + `Authorization`, при 401 — сброс сессии); `src/Login.tsx` — форма входа; `src/types.ts` — типы, зеркалят DTO бекенда (`backend/.../api/dto/Dtos.kt`), менять синхронно; `src/pages/` — вкладки; `src/ui.tsx` — общие компоненты.
- Ошибки API приходят из бека в виде `{"error": "..."}` — клиент показывает их в `ErrorBox`.
- TODO (можно делегировать по отдельности):
  - календарь визитов вместо таблицы (например, FullCalendar)
  - presigned-фото в карточке визита (когда бек отдаст URL к MinIO)
  - редактирование объектов и ФИО сотрудников (PUT/PATCH уже есть в API)
  - пагинация/поиск в таблицах

## Команды

- `docker compose up -d` — PostgreSQL (:5432) + MinIO (:9000 API, :9001 консоль), нужны для запуска бека
- `cd backend && ./gradlew run` — запуск API на :8080 (проверка: `GET /health`)
- `cd backend && ./gradlew build` — сборка + тесты; `./gradlew test` — только тесты
- `cd admin && npm run dev` — админка на :5173 (нужен запущенный бек); `npm run build` — проверка типов + прод-сборка
- Для `./gradlew` локально нужна Java 17+. Без Java: `docker run --rm --user $(id -u):$(id -g) -e GRADLE_USER_HOME=/tmp/gradle -v $PWD/backend:/work -w /work gradle:8.10.2-jdk17 gradle --no-daemon build`

## Зафиксированные решения

- Мобилка — нативный Android (Kotlin), не кроссплатформа (решение куратора).
- Бек — Kotlin + Ktor (один язык на бек и мобилку).
- Админка — React + TypeScript (решение: самая богатая экосистема для таблиц, графиков и календарей; код проверяется запуском).
- Offline-first — критерий приёмки: локальная БД, очередь отправки, идемпотентные запросы, конфликты last-write-wins на уровне полей.
- Template версионируется: каждая редакция — отдельная строка в `templates` (новый UUID, version+1); уже назначенные визиты ссылаются на старую версию и не ломаются.
- UUID для `visit_answers` и `media_files` генерируются на телефоне до отправки — повторная отправка при синке не создаёт дублей (upsert по PK).
- Аутентификация: единый `POST /api/auth/login` для админов и инспекторов, JWT HS256, роли ADMIN/INSPECTOR; сотрудников создаёт только админ в админке (в мобилке регистрации нет). Единый access-токен (без refresh), на мобилке — в Android Keystore (`EncryptedSharedPreferences`).
- Язык: код, идентификаторы, коммиты — English; документация, гайды, этот файл — русский.

## Словарь домена (использовать в коде и API)

- Template — шаблон проверки; TemplateField — пункт шаблона
- Visit — выезд на объект (назначение); ответ на пункт — VisitAnswer
- Finding — проблема (VisitAnswer с `has_issue = true`)
- Location — объект (место проверки)

## Критерии приёмки (из `Требования/description.txt`)

- Офлайн-режим + последующая синхронизация
- Полное соответствие утверждённым UX/UI макетам
- Чек-лист сдачи: создание отчёта, прикрепление медиафайлов, отсутствие блокирующих дефектов
- ИБ: интеграция с корпоративным бэкендом, TLS, Android Keystore, приватное хранилище медиа
