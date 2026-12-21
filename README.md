# CI/CD для Java и Docker в GitHub Actions

В репозитории настроен pipeline, который проверяет Java-проект, собирает Docker-образ и публикует его в GitHub Container Registry. Для проверки используется небольшое консольное приложение «Неправильный попугай». Основная часть работы находится в `.github/workflows/ci-cd.yml` и `Dockerfile`.

## Структура pipeline

Workflow запускается при push в любую ветку и при pull request в `main`. В нем две job.

### 1. Сборка и тестирование Java

Job `build` выполняется при push и pull request:

1. `actions/checkout@v7` получает исходный код.
2. `actions/setup-java@v6` устанавливает Temurin JDK 17.
3. `actions/cache@v6` восстанавливает зависимости из `~/.m2/repository`.
4. `mvn -B clean verify` компилирует проект, запускает тесты и собирает JAR.
5. Готовый JAR проверяется командой `java -jar` и сохраняется через `actions/upload-artifact@v7`.

Ключ кэша Maven зависит от ОС и хэша `pom.xml`. При неизменных зависимостях повторный запуск использует сохраненный каталог. Результат обращения к кэшу выводится в сводку workflow.

### 2. Сборка и публикация Docker-образа

Job `docker` запускается после успешного `build`, но только при push. На pull request выполняются проверки Java без публикации нового образа.

Для Docker используются следующие Actions:

- `docker/setup-buildx-action@v4` настраивает Buildx.
- `docker/login-action@v4` выполняет вход в GHCR с помощью временного `GITHUB_TOKEN`.
- `docker/metadata-action@v6` формирует теги образа.
- `docker/build-push-action@v7` собирает образ и отправляет его в Registry.

Права `packages: write` выданы только job `docker`. Секреты в репозитории хранить не нужно: `GITHUB_TOKEN` автоматически создается GitHub для каждого запуска.

## Multistage Dockerfile

Dockerfile содержит два этапа.

В `build` используется образ `maven:3.9.11-eclipse-temurin-17`. Сначала копируется `pom.xml` и загружаются зависимости, затем копируется каталог `src` и выполняется `mvn -B clean package`.

В `runtime` используется `eclipse-temurin:17-jre`. Из предыдущего этапа копируется только готовый `wrong-parrot.jar`. Исходный код, Maven и тесты в итоговый образ не попадают. Приложение запускается отдельным пользователем через:

```dockerfile
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
```

Файл `.dockerignore` исключает из контекста сборки Git, IDE-файлы, каталог `target` и другие ненужные данные.

## Registry и теги

Используется GitHub Container Registry:

```text
ghcr.io/amat-andre/building-application
```

Теги формируются отдельным шагом `docker/metadata-action`, а сборка и push объединены в `docker/build-push-action`:

- `1.0.0`: основная версия образа;
- `latest`: последняя опубликованная версия;
- `sha-...`: версия конкретного коммита.

Для выпуска следующей версии нужно изменить `IMAGE_VERSION` в job `docker`.

## Проверка после публикации

После push pipeline отдельно скачивает опубликованный образ:

```bash
docker pull ghcr.io/amat-andre/building-application:1.0.0
```

Затем запускает контейнер, передает строку `Привет` и проверяет, что ответ содержит `Попка-дурак!`. Если образ не скачался или приложение ответило иначе, job завершится ошибкой.

## Локальная сборка

Для локальной проверки нужен запущенный Docker:

```bash
docker build -t wrong-parrot:local .
printf 'Привет\n' | docker run --rm -i wrong-parrot:local
```

Ожидаемый результат:

```text
Введите что-нибудь: Попка-дурак!
```

## Скачивание и запуск опубликованного образа

```bash
docker pull ghcr.io/amat-andre/building-application:1.0.0
printf 'Привет\n' | docker run --rm -i ghcr.io/amat-andre/building-application:1.0.0
```

Флаг `-i` нужен, чтобы передать текст на стандартный ввод контейнера. Флаг `--rm` удаляет контейнер после завершения.

## Проверка workflow вручную

После отправки ветки:

```bash
git push origin docker-ghcr
```

Нужно открыть вкладку **Actions** и выбрать запуск **Java CI/CD**. Сначала должна завершиться job `build`, затем job `docker`. На странице запуска также остается JAR-артефакт `wrong-parrot`, а сводка Docker job содержит адрес образа и его основные теги.
