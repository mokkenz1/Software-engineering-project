# Финальная проверка и распределение проекта

## 1. Как перенести в существующий репозиторий

Архив содержит только исходники и документацию, без .git, .env, target и IDE-кэшей.
Не пересоздавай существующий репозиторий. Сначала сделай локальную резервную копию проекта и .env.
Распакуй архив вне репозитория и скопируй **содержимое** папки Software-engineering-project
в свой существующий корень с заменой файлов. Удали старый ошибочный файл .dockeringore, если он остался.
Твой .git и .env оставь без изменений. Если .env потерян, создай его из .env.example и впиши токен локально.

## 2. Проверка из WSL

Результат предварительной проверки 28.12.2026: 22/22 unit-тестов прошли (Java 21, ECJ и JUnit Console Launcher с Byte Buddy agent). Maven не смог разрешить зависимости через сеть среды исполнения, Docker отсутствовал, поэтому интеграционный тест скомпилирован, но не запущен, compose ещё не проверен. API RUZ вернул реальный поиск групп и расписание группы 5130904/60001; запрос поиска преподавателей не завершился по таймауту. Реальный Telegram с вашим токеном не запускался.

Открой терминал VS Code в WSL, перейди в корень репозитория (там, где pom.xml):
```bash
pwd
git status --short
java -version
mvn -v
docker info
docker compose version
```

Java нужна 21. Если Docker Desktop не подключён к WSL, включи интеграцию своего дистрибутива
в Settings → Resources → WSL Integration. После проверки Docker:
```bash
mvn clean test '-Dtest=!*FlowTest' -Dsurefire.failIfNoSpecifiedTests=false
docker pull postgres:16
mvn clean test
mvn package -DskipTests
docker compose up --build -d
docker compose ps
curl -fsS http://localhost:8080/actuator/health
docker compose logs --tail=80 backend bot
```

Если полный тест упал — пришли последние 60–100 строк Maven и отчёт
backend/target/surefire-reports/ru.spbstu.schedule.backend.FavoritesAndScheduleFlowTest.txt.
Не присылай .env или токен.

Запуск Telegram: /start, Группы, Добавить, поиск 5130904/60001, карточка, Сегодня/Завтра/Неделя, /today, вторая группа, смена основной, удаление, затем преподаватели. Проверь сохранение после docker compose restart bot backend.

Остановить без потери данных: docker compose down. Сброс тома (-v) только если осознанно удаляешь БД.

## 3. Распределение файлов на 4 участников

Разделение по независимым зонам. Каждому нужно ознакомиться со своей частью,
проверить её и сделать собственные изменения/коммиты под своим Git-аккаунтом.
Не менять автора чужих коммитов и не коммитить чужие файлы без согласования.
В README вписать действительные имена и группы.

| Участник | Файлы | Проверка |
|---|---|---|
| 1 — RUZ и модели | common/pom.xml, common/src/main/java/, common/src/test/ | поиск, разбор JSON, модели, unit-тесты |
| 2 — Backend и БД | backend/pom.xml, backend/src/main/, backend/src/test/java/ru/spbstu/schedule/backend/ScheduleServiceTest.java, common/src/main/resources/ | REST, SQL, транзакции, избранное, расписание |
| 3 — Telegram | bot/pom.xml, bot/src/ | команды, кнопки, HTTP-клиент, форматирование и unit-тесты |
| 4 — QA и сборка | pom.xml, backend/Dockerfile, bot/Dockerfile, docker-compose.yml, .dockerignore, .gitignore, .gitattributes, .env.example, backend/src/test/java/ru/spbstu/schedule/backend/FavoritesAndScheduleFlowTest.java, docs/, README.md, TEAM_GUIDE.md | архитектура, интеграционный тест, Docker Compose, документация |

Каждый работает в своей ветке, создаёт PR в main. В текущем архиве исходный Git содержал
только раннюю историю; промежуточный main может не собираться, пока не слиты все четыре части.
Не удаляйте существующие коммиты и не используйте force push.
Удобно каждому иметь полный локальный проект для проверки, но добавлять только свои пути.
Если репозиторий уже содержит некоторые файлы, сначала синхронизировать main.
На чистом clone своего репозитория перед копированием архива:

```bash
git switch main
git pull --ff-only
git switch -c feature/ИМЯ_ВЕТКИ
```

После копирования проекта и проверки своих изменений выбрать только одну команду для своей зоны:

### Участник 1: feature/ruz-common
```bash
git add common/pom.xml common/src/main/java common/src/test
git diff --cached --stat
git commit -m "Implement RUZ client, models and mapper tests"
git push -u origin feature/ruz-common
```

### Участник 2: feature/backend-db
```bash
git add backend/pom.xml backend/src/main backend/src/test/java/ru/spbstu/schedule/backend/ScheduleServiceTest.java common/src/main/resources
git diff --cached --stat
git commit -m "Implement backend API, favorites and database"
git push -u origin feature/backend-db
```

### Участник 3: feature/telegram-bot
```bash
git add bot/pom.xml bot/src
git diff --cached --stat
git commit -m "Implement Telegram bot UI and unit tests"
git push -u origin feature/telegram-bot
```

### Участник 4: feature/qa-compose-docs
```bash
git add pom.xml backend/Dockerfile bot/Dockerfile docker-compose.yml .dockerignore .gitignore .gitattributes .env.example backend/src/test/java/ru/spbstu/schedule/backend/FavoritesAndScheduleFlowTest.java docs README.md TEAM_GUIDE.md
git diff --cached --stat
git commit -m "Add integration tests, Docker Compose and project documentation"
git push -u origin feature/qa-compose-docs
```

В GitHub открыть Pull Request для каждой ветки, проверить изменения и слить.
Если кто-то уже отправил часть файлов, не добавлять их повторно без собственных изменений.
После слияния всех четырёх PR на чистой копии main снова выполнить полный тест и запуск.

Перед каждым commit: git diff --cached --name-only. Никогда не загружать .env, target, .git, .vscode,
не использовать git add . при распределении.
