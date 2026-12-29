# Damulab.kz

Учебный портал для школьников Казахстана на русском и казахском языках. Роли: ученик (`STUDENT`), родитель (`PARENT`) и администратор (`ADMIN`). Production работает на damulab.kz.

## Стек

- Java 21, Gradle wrapper (не Maven)
- Spring Boot 3.3: Spring MVC и Thymeleaf (серверный рендеринг, без SPA), Spring Security, Spring Data JPA, WebSocket/STOMP
- PostgreSQL 16 и Flyway (SQL-миграции в `src/main/resources/db/migration`, Java-миграции в `src/main/java/db/migration`)
- Вход: email и пароль, Google OAuth (включается флагом), passkeys/WebAuthn для биометрического входа в PWA
- PWA и Web Push (VAPID)
- AI-провайдеры OpenAI и DeepSeek; провайдер и модель выбираются в админке (`/admin/settings/ai`)

## Что есть в приложении

Код разложен по пакетам `kz.damulab.*`:

| Пакет | Что делает |
| --- | --- |
| `testing` | Тесты по предмету (`/student/tests`, API `/api/test-sessions`): адаптивный подбор по mastery, типы SCQ/MCQ/MATCHING/FILL_IN, проверка только на сервере. Лимит времени соблюдает сервер: после дедлайна и короткого льготного окна ответы отклоняются, а сессия закрывается по ответам, сохранённым вовремя. |
| `questions`, `content` | Банк вопросов с версиями и редакционным workflow, граф контента «предмет — класс — тема — навык», импорт и проверка качества контента. |
| `lectures` | Лекции с версиями (DRAFT/PUBLISHED/ARCHIVED), чекпоинты, AI-генерация, импорт из Lesson Studio, прогресс ученика. |
| `quiz` | Викторина: комнаты по коду до 4 игроков в реальном времени (WebSocket) с серверными таймаутами раундов; каталог игр по предмету, словарю и фактам с редакционным workflow. |
| `analytics` | Mastery по темам и навыкам, карта знаний, история и последние ошибки. |
| `gamification` | Дашборд ученика, стрики и достижения. |
| `parentlink`, `parentreports` | Привязка родителя к ребёнку, родительский кабинет, еженедельные отчёты в Telegram (за флагом). |
| `ai` | AI-генерация вопросов, мини-лекций и примеров с настройкой провайдера в админке. |
| `speaking` | English Speaking: диалог с AI, голос через STT/TTS (за флагом `SPEAKING_ENABLED`, по умолчанию выключен). |
| `translator` | Переводчик с историей запросов. |
| `tutor` | ИИ-репетитор (пошаговый разбор по тексту и фото) и поиск уроков с ИИ-подсказкой; если урока нет, ИИ пишет его и сохраняет для класса, список в `/admin/ai-lessons` (за флагом `TUTOR_ENABLED`, по умолчанию выключен, в профиле `local` включён). |
| `notifications` | Web Push и push-кампании из админки. |
| `passkeys`, `auth`, `users` | Регистрация, вход, профиль, подтверждение email (за флагом), passkeys. |

## Локальный запуск

По умолчанию активен профиль `local`: он ждёт PostgreSQL на `localhost:5432/damulab`. Подключение задаётся переменными `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` (значения по умолчанию лежат в `src/main/resources/application-local.yml`).

```powershell
.\gradlew.bat bootRun
```

Поднять PostgreSQL и приложение вместе можно через Docker Compose:

```powershell
docker compose up --build
```

Без PostgreSQL приложение запускается на профиле `test` со встроенной H2:

```powershell
$env:SPRING_PROFILES_ACTIVE="test"
$env:SERVER_PORT="18080"
.\gradlew.bat bootRun
```

Демо-пользователи (создаются во всех профилях, кроме `prod`, где выключены):

- `admin@damulab.kz` / `password`
- `student@damulab.kz` / `password`
- `parent@damulab.kz` / `password`

Внешние интеграции выключены или работают как заглушки, пока не заданы ключи и флаги: `GOOGLE_OAUTH_ENABLED`, `OPENAI_API_KEY`/`DEEPSEEK_API_KEY`, `VAPID_PUBLIC_KEY`/`VAPID_PRIVATE_KEY`, `TELEGRAM_REPORTS_ENABLED`, `SPEAKING_ENABLED`, `TUTOR_ENABLED`, `EMAIL_VERIFICATION_ENABLED`. Полный список ключей с комментариями есть в `src/main/resources/application.yml`.

## Тесты

```powershell
.\gradlew.bat test
```

Тесты используют профиль `test` и H2 в режиме совместимости с PostgreSQL. Полная проверка с компиляцией: `.\gradlew.bat build`.

## Документация

- `docs/DEPLOY_VPS.md` — настройка VPS Ubuntu и production-деплой (`docker-compose.prod.yml`, nginx, HTTPS).
- `docs/LOCAL_PROD_REFERENCE_DB.md` — синхронизация PROD ID тем в локальную БД.
- `docs/AUTH_AND_PROFILE_API.md` — регистрация, вход и профиль.
- `docs/PASSKEYS.md` — биометрический вход в PWA.
- `docs/PARENT_LINK_API.md` — привязка родителя к ребёнку.
- `docs/PWA_BASELINE.md` и `docs/PUSH_NOTIFICATIONS.md` — PWA и Web Push.
- `docs/CONTENT_GRAPH_API.md` — граф контента и админка тем.
- `docs/QUESTION_BANK_API.md` — банк вопросов, DTO и валидация.
- `docs/CONTENT_HEALTH_IMPORT.md` — проверка качества и импорт контента.
- `docs/TESTING_MECHANISM.md` и `docs/TESTING_HUB_API.md` — как устроены тесты и их API.
- `docs/QUIZ_ARENA.md` и `docs/QUIZ_PERFORMANCE.md` — викторина.
- `docs/ANALYTICS_API.md` — mastery, карта знаний и видимость для родителя.
- `docs/STUDENT_ENGAGEMENT.md` — дашборд ученика, стрики и достижения.
- `docs/LECTURES_LMS.md`, `docs/LESSON_IMPORT_FORMAT.md` — лекции и формат импорта.
- `docs/AI_CONTENT_FACTORY.md`, `docs/AI_SAFETY_BASELINE.md` — AI-генерация контента и её ограничения.
- `docs/CODE_STYLE.md` — стиль кода.

## Правила разработки

- Проверка ответов и бизнес-правила живут только на сервере; браузер ничего не решает, в том числе по таймеру теста.
- Отдельного SPA нет: страницы рендерятся Thymeleaf.
- Правила для агентов и разработчиков: [AGENTS.md](AGENTS.md).
