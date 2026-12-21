# CI/CD для Java и Docker в GitHub Actions

Основная цель репозитория: показать настройку GitHub Actions для автоматической сборки, тестирования и деплоя проекта, а также создание Docker-образа, присваивание ему тегов и публикацию в Registry. Оба результата доступны для скачивания и запуска: готовый JAR сохраняется как артефакт GitHub Actions, а Docker-образ публикуется в GitHub Container Registry.

В качестве сквозного примера используется небольшое консольное приложение «Неправильный попугай». На его примере настроены две равнозначные части одного pipeline:

- `build` проверяет исходный код, запускает тесты, собирает JAR и публикует его как артефакт;
- `docker` создает образ через multistage build, присваивает теги, отправляет образ в GHCR и проверяет его скачивание и запуск.

Конфигурация обеих частей находится в `.github/workflows/ci-cd.yml`, а правила многоэтапной сборки описаны в `Dockerfile`.

## Структура pipeline

Workflow запускается при push в любую ветку и при pull request в `main`. В нем две job.

### 1. Сборка, тестирование и деплой Java-проекта

Job `build` выполняется при push и pull request:

1. `actions/checkout@v7` получает исходный код.
2. `actions/setup-java@v6` устанавливает Temurin JDK 17.
3. `actions/cache@v6` восстанавливает зависимости из `~/.m2/repository`.
4. `mvn -B clean verify` компилирует проект, запускает тесты и собирает JAR.
5. Готовый JAR проверяется командой `java -jar` и сохраняется через `actions/upload-artifact@v7`.

Ключ кэша Maven зависит от ОС и хэша `pom.xml`. При неизменных зависимостях повторный запуск использует сохраненный каталог. Результат обращения к кэшу выводится в сводку workflow.

Эта часть самостоятельно закрывает цикл CI/CD: код проверен, тесты пройдены, исполняемый JAR доступен в разделе **Artifacts** для скачивания и запуска без Docker. Артефакт хранится 14 дней. Для его запуска нужна Java 17 или новее.

### 2. Создание, тегирование и публикация Docker-образа

Job `docker` запускается после успешного `build`, но только при push. На pull request выполняются проверки Java без публикации нового образа. Эта часть продолжает тот же pipeline и предоставляет второй способ получить и запустить проверенное приложение.

Для Docker используются следующие Actions:

- `docker/setup-buildx-action@v4` настраивает Buildx.
- `docker/login-action@v4` выполняет вход в GHCR с помощью временного `GITHUB_TOKEN`.
- `docker/metadata-action@v6` формирует теги образа.
- `docker/build-push-action@v7` собирает образ и отправляет его в Registry.

Права `packages: write` выданы только job `docker`. Секреты в репозитории хранить не нужно: `GITHUB_TOKEN` автоматически создается GitHub для каждого запуска.

## Multistage Dockerfile

Dockerfile содержит два этапа.

В `build` используется образ `maven:3.9.11-eclipse-temurin-17`. Сначала копируется `pom.xml` и загружаются зависимости, затем копируется каталог `src` и выполняется `mvn -B clean package`.

В `runtime` используется `eclipse-temurin:17-jre`. Из предыдущего этапа копируется только готовый `wrong-parrot.jar`, который сохраняется в образе как `/app/app.jar`. Исходный код, Maven и тесты в итоговый образ не попадают. Приложение запускается отдельным пользователем через:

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

Pipeline публикует образ для `linux/amd64`. На компьютере с ARM, например на Mac с Apple Silicon, в обе команды нужно добавить `--platform linux/amd64`:

```bash
docker pull --platform linux/amd64 ghcr.io/amat-andre/building-application:1.0.0
printf 'Привет\n' | docker run --rm -i --platform linux/amd64 ghcr.io/amat-andre/building-application:1.0.0
```

Флаг `-i` нужен, чтобы передать текст на стандартный ввод контейнера. Флаг `--rm` удаляет контейнер после завершения.

## Где найти результаты workflow

После `git push` workflow запускается автоматически. Нужно открыть вкладку **Actions** в репозитории и выбрать запуск **Java CI/CD**. При push сначала выполняется job `build`, затем job `docker`. При pull request в `main` выполняется только `build`, а Docker job пропускается.

В разделе **Artifacts** можно скачать `wrong-parrot`, распаковать ZIP-архив и запустить JAR:

```bash
java -jar wrong-parrot.jar
```

Сводка Docker job содержит адрес образа и его основные теги. Сам образ можно скачать и запустить командами из раздела выше. Таким образом, на странице одного запуска проверяются оба результата работы: протестированный JAR и опубликованный Docker-образ.
