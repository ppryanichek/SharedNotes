# SharedNotes

SharedNotes – REST API для заметок с возможностью делиться ими с другими пользователями.

## Стек
- Java 21
- Gradle (Kotlin DSL)
- Spring Boot 4.0.3 – Web MVC, Data JPA, Security, Validation
- PostgreSQL + Flyway
- JWT-аутентификация (jjwt)
- JUnit 5, Mockito, Testcontainers

Точные версии зависимостей – в [`build.gradle.kts`](build.gradle.kts).

Архитектурные решения – в [`DECISIONS.md`](DECISIONS.md).

## Возможности
- Регистрация и вход
- Soft-delete пользователя
- Разделение ролей USER/ADMIN
- Ротация refresh-токенов
- Scheduled чистка soft-deleted пользователей и refresh-токенов

USER (свой аккаунт):
- просмотр;
- изменение;
- удаление.

ADMIN:
- просмотр списка пользователей;
- поиск пользователя по username и id;
- создание и удаление пользователя.

NOTES (свои заметки):
- создание;
- просмотр;
- поиск по заголовку или тексту;
- изменение;
- удаление.

SHARING:

Владелец:
- выдача доступа по username;
- просмотр списка получателей, смена роли и отзыв доступа.

Получатель:
- поиск и просмотр заметок, к которым есть доступ;
- изменение чужой заметки с ролью WRITER.

## Эндпоинты

### Auth

| Метод | Путь                    | Описание                               | Токен                          |
|-------|-------------------------|----------------------------------------|--------------------------------|
| POST  | `/auth/register`        | Регистрация                            | –                              |
| POST  | `/auth/login`           | Вход, выдача пары токенов              | –                              |
| POST  | `/auth/refresh`         | Выдача новых токенов (и отзыв старых)  | Refresh-токен (в теле запроса) |
| POST  | `/auth/logout`          | Выход из аккаунта, отзыв сессии        | Refresh-токен (в теле запроса) |
| POST  | `/auth/logout-all`      | Отзыв всех текущих сессий пользователя | Access-токен                   |
| POST  | `/auth/change-password` | Смена пароля                           | Access-токен                   |
| POST  | `/auth/restore`         | Восстановление soft-deleted аккаунта   | –                              |

### Users

| Метод  | Путь        | Описание                       | Токен        |
|--------|-------------|--------------------------------|--------------|
| GET    | `/users/me` | Просмотр текущего пользователя | Access-токен |
| PATCH  | `/users/me` | Обновление профиля             | Access-токен |
| DELETE | `/users/me` | Soft-delete аккаунта           | Access-токен |

### Admin

Все эндпоинты требуют access-токен и роль ADMIN.

| Метод  | Путь                               | Описание                                  |
|--------|------------------------------------|-------------------------------------------|
| GET    | `/admin/users`                     | Просмотр списка пользователей             |
| GET    | `/admin/users/{id}`                | Поиск и просмотр пользователя по id       |
| GET    | `/admin/users/username/{username}` | Поиск и просмотр пользователя по username |
| POST   | `/admin/users`                     | Создание нового пользователя              |
| DELETE | `/admin/users/{id}`                | Soft-delete аккаунта                      |

### Notes

Все эндпоинты требуют access-токен для уточнения владельца заметки.

| Метод  | Путь          | Описание                              |
|--------|---------------|---------------------------------------|
| POST   | `/notes`      | Создание заметки                      |
| GET    | `/notes/{id}` | Просмотр заметки по id                |
| GET    | `/notes`      | Поиск заметок по заголовку или тексту |
| PATCH  | `/notes/{id}` | Изменение заметки                     |
| DELETE | `/notes/{id}` | Удаление заметки                      |

Параметры поиска `text`, `page`, `size`, `sort`.
`text` необязательный, при отсутствии – возвращаются все свои заметки.
По умолчанию параметры поиска установлены на следующие значения:
- `page` = 0;
- `size` = 20;
- `sort` = `updatedAt,desc` (сначала последние изменённые).

### Sharing

Все эндпоинты требуют access-токен.
Роли: `READER` – только чтение, `WRITER` – чтение и изменение.
Удалить заметку и управлять доступом может только владелец.

| Метод  | Путь                                   | Кто                 | Описание                            |
|--------|----------------------------------------|---------------------|-------------------------------------|
| POST   | `/notes/{noteId}/shares`               | владелец            | Выдача доступа                      |
| GET    | `/notes/{noteId}/shares`               | владелец            | Список получателей                  |
| PUT    | `/notes/{noteId}/shares/{recipientId}` | владелец            | Смена роли получателя               |
| DELETE | `/notes/{noteId}/shares/{recipientId}` | владелец            | Отзыв доступа                       |
| GET    | `/shared-notes`                        | получатель          | Поиск заметок к которым есть доступ |
| PATCH  | `/shared-notes/{noteId}`               | получатель (WRITER) | Изменение заметки                   |

Параметры поиска те же, что в Notes: `text`, `page`, `size`, `sort`.
Сортировка по умолчанию: `note.updatedAt,desc`.
Заметки удалённых владельцев не показываются.

## Запуск

**Требования**

- JDK 21
- Docker

**Переменные окружения** (необходимо установить):

```bash
cp .env.example .env
```

База данных:

- DB_NAME
- DB_USER
- DB_PASSWORD

Токены:

- JWT_SECRET
- ACCESS_EXPIRATION (default 15m)
- REFRESH_EXPIRATION (default 7d)

Тестовый админ:

- ADMIN_USERNAME
- ADMIN_EMAIL
- ADMIN_PASSWORD

ADMIN_PASSWORD: минимум 8 символов, цифра, заглавная буква, спецсимвол.

JWT_SECRET:

```bash
openssl rand -base64 32
```

Запуск БД и приложения:

```bash
docker compose up -d
```

## Тесты

Команда запуска:

```bash
./gradlew test
```

Покрытие пакетов:

- note
- user
- auth
- common
- sharing
- security
- exceptions

Юнит, слайс, интеграционные на Testcontainers (поднимают PostgreSQL).

## TODO

- @Version;
- rate limit;
- filters (JPA Specifications);
- springdoc + scalar.
