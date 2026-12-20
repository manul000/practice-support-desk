# Сервис заявок в техподдержку

Java отвечает за операции с заявками и их историю, Kotlin формирует отчёт. PostgreSQL хранит данные, Flyway применяет миграции при запуске.

## Локальный запуск

Нужен Docker с Compose. Скопируйте `.env.example` в `.env` и задайте собственный пароль `DB_PASSWORD`.

```bash
docker compose up --build --wait
curl -fsS http://127.0.0.1:18085/actuator/health/readiness
```

Сценарий ручной проверки есть в [requests.http](docs/requests.http). В [контракте OpenAPI](docs/openapi.yaml) описаны поля и коды ответа. Для остановки выполните `docker compose down`. Том с данными сохраняется.

## Автотесты

Нужны JDK 21 и запущенный Docker. Зависимости и запуск Gradle закреплены в проекте.

```bash
./gradlew test jacocoTestReport
```

Интеграционные тесты запускают изолированную PostgreSQL через Testcontainers. HTML-отчёты находятся в `build/reports/tests/test/` и `build/reports/jacoco/test/html/`.

[Спецификация](docs/specification.md) содержит истории, критерии приёмки и диаграммы. Тест-план и результаты проверок приведены в [отчёте по практике](<Отчёт по практике.docx>).

## CI/CD и откат

GitHub Actions запускает проверки на pull request. После обновления `main` пайплайн публикует образ и разворачивает его на учебном стенде. Для отката откройте **Actions → Rollback Support Desk → Run workflow**, выберите `main` и укажите полный SHA предыдущего образа в `image_sha`. После запуска сверьте SHA в Summary и прочитайте контрольную заявку по её ID.

## Копия базы и диагностика

Выполните из каталога проекта. Копия может содержать данные заявок и остаётся локальной. Восстановление создаёт отдельную базу `support_restore` и не меняет основную. Имя восстановленной базы должно быть свободно.

```bash
docker compose exec -T db sh -c 'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc' > support.dump
docker compose exec -T db sh -c 'createdb -U "$POSTGRES_USER" support_restore'
docker compose exec -T db sh -c 'pg_restore --exit-on-error -U "$POSTGRES_USER" -d support_restore' < support.dump
docker compose exec -T db sh -c 'psql -U "$POSTGRES_USER" -d support_restore -c "SELECT id, title, status FROM ticket ORDER BY id"'
```

Сверьте восстановленные заявки и историю с основной базой. Для проверки постоянного тома можно создать заявку, выполнить `docker compose restart`, дождаться результата `docker compose up --wait` и снова прочитать заявку по ID.

| Симптом | Что проверить |
| --- | --- |
| База недоступна | Посмотрите `docker compose ps` и `docker compose logs db`. Проверьте согласованность `DB_USER` и `DB_PASSWORD` с параметрами, использованными при первом создании тома. |
| Приложение не готово | Проверьте `/actuator/health/readiness` и `docker compose logs app`. Readiness учитывает доступность базы. |
| Прервалась миграция | Посмотрите ошибку Flyway в `docker compose logs app` и состояние `flyway_schema_history` в базе. Сверьте номер и контрольную сумму миграции перед исправлением. |
