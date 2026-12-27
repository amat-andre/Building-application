# Полный CI/CD для Java, Docker и Ansible

В репозитории настроен GitHub Actions pipeline, который объединяет три части работы:

1. автоматическую сборку и тестирование Java-проекта, кэширование Maven и публикацию JAR как артефакта;
2. создание Docker-образа через multistage build, присваивание тегов и публикацию в GitHub Container Registry;
3. security checks, E2E опубликованного образа и идемпотентный деплой на удаленный сервер через Ansible.

Во всех частях используется приложение «Неправильный попугай». Консольный режим сохранен: приложение ждет любую строку и отвечает `Попка-дурак!`. Для E2E и работы на сервере добавлен HTTP-режим с формой и API на порту 8080.

## Логика pipeline

Конфигурация находится в `.github/workflows/ci-cd.yml`.

| Job | Когда выполняется | Ответственность |
|---|---|---|
| `sast` | push, pull request, ручной запуск | CodeQL анализирует исходный Java-код. |
| `sca` | push, pull request, ручной запуск | Trivy проверяет прямые и транзитивные зависимости и сохраняет SARIF. |
| `secrets` | push, pull request, ручной запуск | Gitleaks проверяет полную Git-историю на случайно добавленные секреты. |
| `build` | После успеха всех security jobs | Восстанавливает кэш Maven, запускает unit-тесты, собирает и проверяет JAR, сохраняет отчеты и артефакт. |
| `docker` | После `build`, при push и ручном запуске | Собирает multistage image, публикует его в GHCR и проверяет pull и запуск. |
| `e2e` | После `docker` | Скачивает образ по SHA-тегу и проверяет пользовательский сценарий через HTTP API. |
| `deploy` | После `e2e`, при push в `main` или ручном запуске с `deploy=true` | Запускает Ansible, проверяет приложение на сервере и повторяет playbook для проверки идемпотентности. |

Security jobs стартуют параллельно. Дальнейшие этапы зависят от их успеха, поэтому уязвимости, найденные секреты или ошибки статического анализа останавливают путь к публикации и деплою. Pull request в `main` запускает security jobs и `build`, но не публикует образ и не меняет сервер.

При push в рабочую ветку дополнительно выполняются `docker` и `e2e`, но production-деплой пропускается. Для проверки полного сценария из рабочей ветки нужен ручной запуск **Java CI/CD** с параметром `deploy=true`. При push в `main` полный pipeline выполняется автоматически.

## Результаты проверок

Результаты доступны на странице запуска:

- отчет CodeQL публикуется в разделе **Security**, вкладка **Code scanning**;
- `trivy-sca-report` содержит SARIF с результатами SCA;
- Gitleaks выводит результат в сводку job;
- `unit-test-results` содержит XML и текстовые отчеты Maven Surefire;
- `wrong-parrot` содержит исполняемый JAR;
- `e2e-results` содержит проверенные HTTP-запросы и итог сценария;
- `ansible-idempotency` содержит recap повторного запуска Ansible с `changed=0` и результаты проверки публичного домена с GitHub runner.

JAR, отчеты тестов и проверок хранятся 14 дней. Для запуска JAR нужна Java 17 или новее.

### Проверенный полный запуск

Ручной запуск [№21](https://github.com/amat-andre/Building-application/actions/runs/52125769910) с `deploy=true` успешно выполнил все 7 jobs на коммите `32ff2a8`. Опубликован и развернут образ `ghcr.io/amat-andre/building-application:sha-32ff2a8`.

В этом запуске прошли SAST, SCA, поиск секретов, 6 тестов и E2E опубликованного образа. Ansible проверил `GET /health` и `POST /api/parrot` через `https://amat-andre.ydf-studio.com`. Повторный запуск playbook завершился с `ok=7 changed=0 unreachable=0 failed=0`, то есть без ненужных изменений.

В актуальной версии workflow добавлена еще одна независимая проверка домена с GitHub runner. Ее ответы сохраняются рядом с recap в артефакте `ansible-idempotency`.

## Приложение и API

Консольный запуск:

```bash
java -jar wrong-parrot.jar
```

HTTP-запуск:

```bash
java -jar wrong-parrot.jar --server
```

Приложение слушает `0.0.0.0:8080` и предоставляет:

- `GET /`: HTML-форма для ввода сообщения;
- `GET /health`: health check, возвращает `OK`;
- `POST /api/parrot`: принимает произвольный текст в теле запроса и возвращает `Попка-дурак!`.

Проверка API:

```bash
curl -fsS http://127.0.0.1:8080/health
curl -fsS -X POST --data-binary 'Привет' http://127.0.0.1:8080/api/parrot
```

Внешние базы данных, очереди и другие сервисы не используются, поэтому отдельные интеграционные тесты с внешними зависимостями не требуются. HTTP-тесты приложения и E2E собранного контейнера покрывают пользовательский сценарий.

## Docker и GHCR

Multistage Dockerfile использует Maven с JDK 17 на этапе сборки и JRE 17 в runtime-образе. В финальный образ копируется только `/app/app.jar`; Maven, исходники и инструменты сборки туда не попадают. Приложение запускается от пользователя `appuser`, порт 8080 объявлен через `EXPOSE`.

Образ публикуется в:

```text
ghcr.io/amat-andre/building-application
```

Создаются теги:

- `1.0.0`: версия релиза;
- `latest`: последняя опубликованная версия;
- `sha-...`: образ конкретного коммита.

Деплой использует только уникальный SHA-тег, поэтому повторный запуск одного коммита однозначно определяет версию приложения.

Локальная сборка и запуск:

```bash
docker build -t wrong-parrot:local .
docker run --rm -p 127.0.0.1:8080:8080 wrong-parrot:local --server
```

E2E собранного образа:

```bash
./scripts/e2e-container.sh wrong-parrot:local e2e-results.txt
```

Скачивание опубликованного образа:

```bash
docker pull ghcr.io/amat-andre/building-application:1.0.0
```

На компьютере с ARM при использовании образа `linux/amd64` в команды pull и run нужно добавить `--platform linux/amd64`.

## Ansible-деплой

В каталоге `ansible` находятся:

- `inventory.yml`: шаблон inventory с хостом `production`, без SSH-адреса, пользователя и ключа;
- `deploy.yml`: идемпотентный playbook;
- `templates/compose.yml.j2`: Compose-конфигурация приложения.

Playbook создает каталог приложения, рендерит Compose-файл, скачивает запрошенный образ и выполняет `docker compose up -d`. Изменение засчитывается только при создании или перезапуске контейнера. Затем Ansible проверяет health endpoint и полезный POST-запрос через публичный домен.

Compose подключает контейнер к внешней сети `proxy`, не использует `ports` и оставляет приложение доступным только через reverse proxy. Адрес развернутого приложения:

```text
https://amat-andre.ydf-studio.com
```

### GitHub Secrets

Для deploy job настроены следующие секреты:

| Имя | Назначение |
|---|---|
| `SSH_HOST` | Адрес удаленного сервера. |
| `SSH_USER` | Пользователь для SSH. |
| `SSH_PRIVATE_KEY` | Приватный SSH-ключ. |
| `SSH_HOST_KEY` | Публичный ключ сервера для строгой проверки known_hosts. |

Значения секретов отсутствуют в workflow, inventory, playbook, Compose, Docker-образе и артефактах отчетов. GHCR использует временный `GITHUB_TOKEN`, а на сервере скачивается публичный образ.

### Ручной запуск Ansible

Для локального запуска нужны Ansible 2.19, Docker Compose на удаленном сервере и уже опубликованный SHA-тег. Секретные значения передаются через переменные окружения:

```bash
export SSH_HOST='<server-address>'
export SSH_USER='<ssh-user>'
export IMAGE_TAG='sha-<commit>'

ansible-playbook \
  -i ansible/inventory.yml \
  ansible/deploy.yml \
  --private-key ~/.ssh/id_ed25519 \
  -e "ansible_host=$SSH_HOST" \
  -e "ansible_user=$SSH_USER" \
  -e "image_tag=$IMAGE_TAG"
```

Повторное выполнение той же команды не должно пересоздавать контейнер или менять файлы. В GitHub Actions эта проверка выполняется автоматически, а ее recap сохраняется как артефакт.
