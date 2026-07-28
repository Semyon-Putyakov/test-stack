Инструкция по запуску observability-стека, проверке API и выполнению нагрузочных тестов Gatling.

Стек можно запустить двумя способами:

- в локальном Kubernetes-кластере Minikube;
- через Docker Compose.

> Все команды в инструкции предназначены для PowerShell.

## Содержание

- [Запуск в Minikube](#запуск-в-minikube)
- [Тесты через Docker Compose](#тесты-через-docker-compose)

---

# Запуск в Minikube

## 1. Проверка Docker

Запустите Docker Desktop и убедитесь, что Docker Engine доступен:

```powershell
docker info
```

## 2. Переход в каталог проекта

```powershell
Set-Location C:\sobesius\simple-observability-stack
```

Все последующие команды выполняйте из корня проекта.

## 3. Запуск Kubernetes

Создайте Minikube-кластер с драйвером Docker и выделите ему необходимые ресурсы:

```powershell
minikube start --driver=docker --container-runtime=containerd --cpus=4 --memory=6144
```

## 4. Проверка кластера

```powershell
kubectl get nodes
kubectl cluster-info
```

Узел должен иметь статус `Ready`.

## 5. Minikube Dashboard

Откройте веб-интерфейс Minikube для просмотра состояния кластера и его ресурсов:

```powershell
minikube dashboard
```

Команда запустит Dashboard и откроет его в браузере. Терминал с этой командой должен оставаться открытым.

## 6. Проверка постоянных дисков

Проверьте доступные классы хранилища:

```powershell
kubectl get storageclass
```

Один из `StorageClass` должен быть отмечен как `(default)`. Если такой отметки нет, включите стандартные дополнения Minikube:

```powershell
minikube addons enable storage-provisioner
minikube addons enable default-storageclass
```

Хранилище необходимо для PVC PostgreSQL и Kafka.

## 7. Сборка образов внутри Minikube

### Spring-приложение

```powershell
minikube image build -t simple-observability-app:local .
```

Параметры команды:

- `image build` — собирает образ внутри Minikube;
- `-t simple-observability-app:local` — задаёт имя и тег образа;
- `.` — использует стандартный `Dockerfile` и файлы из текущего каталога.

После сборки Kubernetes сможет использовать локальный образ:

```yaml
image: simple-observability-app:local
```

### Gatling

```powershell
minikube image build -f dockerfileGatling -t simple-observability-gatling:local .
```

Флаг `-f` указывает Dockerfile, который нужно использовать для сборки.

Убедитесь, что оба образа появились в Minikube:

```powershell
minikube image ls | Select-String "simple-observability"
```

## 8. Предварительная проверка Kustomize

```powershell
kubectl kustomize k8s | Out-Null
```

Команда формирует итоговую конфигурацию из `namespace.yaml`, `stack.yaml` и `ConfigMap`. Если в YAML есть ошибка, она появится на этом этапе до применения ресурсов.

## 9. Запуск всего стека

`observability-demo` — имя Namespace из файла `k8s/namespace.yaml`.

Если ранее PostgreSQL и Kafka запускались как `Deployment`, удалите старые ресурсы:

```powershell
kubectl -n observability-demo delete deployment postgres kafka --ignore-not-found
```

Затем примените всю конфигурацию из каталога `k8s`:

```powershell
kubectl apply -k k8s
```

Флаг `-k` применяет каталог с файлом `kustomization.yaml`. В кластере будут созданы:

- Namespace;
- StatefulSet для PostgreSQL и Kafka;
- PVC для постоянного хранения данных;
- Spring-приложение;
- postgres-exporter;
- InfluxDB;
- Prometheus;
- Grafana;
- Service и ConfigMap.

## 10. Ожидание готовности

Дождитесь перехода всех Pod в состояние готовности:

```powershell
kubectl -n observability-demo wait --for=condition=Ready pod --all --timeout=300s
```

## 11. Проверка состояния ресурсов

```powershell
kubectl -n observability-demo get pods
kubectl -n observability-demo get deployments,statefulsets,services
kubectl -n observability-demo get pvc
```

Ожидаемое состояние:

| Ресурс | Результат |
|---|---|
| Pod | `Running` |
| PVC | `Bound` |
| PostgreSQL | `postgres-0` |
| Kafka | `kafka-0` |

## 12. Освобождение портов

Остановите активные процессы `kubectl port-forward` с помощью `Ctrl+C`, чтобы освободить порты `8080`, `3000` и `9090`.

Перейдите в каждый терминал, где запущен `kubectl port-forward`, и нажмите:

```text
Ctrl+C
```

Затем проверьте в PowerShell, что нужные порты больше не заняты:

```powershell
Get-NetTCPConnection -LocalPort 8080,3000,9090 -State Listen -ErrorAction SilentlyContinue
```

Если команда ничего не вывела, порты свободны и готовы к использованию.

## 13. Открытие портов сервисов

В конфигурации нет Ingress-контроллера, поэтому для доступа к сервисам используются пробросы портов.

> Каждая команда должна оставаться запущенной в отдельном терминале.

### Spring API

```powershell
kubectl -n observability-demo port-forward service/app 8080:8080
```

### Grafana

```powershell
kubectl -n observability-demo port-forward service/grafana 3000:3000
```

### Prometheus

```powershell
kubectl -n observability-demo port-forward service/prometheus 9090:9090
```

После запуска будут доступны:

| Сервис | Адрес |
|---|---|
| REST API | <http://localhost:8080/api/messages> |
| Grafana | <http://localhost:3000> |
| Prometheus | <http://localhost:9090> |
| Spring Actuator | <http://localhost:8080/actuator/health> |
| Targets Prometheus | <http://localhost:9090/targets> |

Данные для входа в Grafana: `admin` / `admin`.

На странице Prometheus Targets цели `simple-observability-app` и `postgres` должны иметь состояние `UP`.

## 14. Проверка API

Создайте сообщение с помощью PowerShell:

```powershell
Invoke-RestMethod `
  -Method Post `
  -Uri http://localhost:8080/api/messages `
  -ContentType application/json `
  -Body '{"text":"привет"}'
```

Получите список сообщений:

```powershell
Invoke-RestMethod http://localhost:8080/api/messages
```

## 15. Нагрузочный тест Gatling в Kubernetes

В Kubernetes Gatling запускается как одноразовый `Job`. Все команды этого раздела выполняйте из корня проекта.

### 15.1. Сборка образа Gatling

```powershell
minikube image build -f .\dockerfileGatling -t simple-observability-gatling:local .
```

### 15.2. Проверка основного стека

```powershell
kubectl -n observability-demo get pods
```

Pod `app`, `influxdb`, `postgres` и `kafka` должны иметь состояние `1/1 Running`.

### 15.3. Удаление предыдущего запуска

```powershell
kubectl -n observability-demo delete job gatling-load-test --ignore-not-found
```

Kubernetes Job нельзя повторно запустить как новый тест: предыдущий Job нужно удалить, а затем создать заново.

### 15.4. Запуск теста

```powershell
kubectl apply -f .\k8s\gatling-job.yaml
```

### 15.5. Просмотр вывода Gatling

```powershell
kubectl -n observability-demo logs -f job/gatling-load-test
```

Успешный результат завершается примерно так:

```text
Global: percentage of failed requests is less than or equal to 1.0 : true
Global: 95th percentile of response time is less than 1000 : true
BUILD SUCCESS
```

### 15.6. Проверка итогового статуса

```powershell
kubectl -n observability-demo get jobs
kubectl -n observability-demo get pods
```

Успешный Job будет иметь статус:

```text
gatling-load-test   Complete
```

Статус `Completed` у Pod Gatling является нормальным: одноразовый тест завершил работу.

Метрики автоматически отправляются по внутреннему адресу <http://influxdb:8086>. Для Gatling отдельный `port-forward` не нужен. Чтобы посмотреть результаты в Grafana, используйте уже описанную команду:

```powershell
kubectl -n observability-demo port-forward service/grafana 3000:3000
```

## 16. Остановка и удаление Minikube

Остановить кластер, сохранив данные:

```powershell
minikube stop
```

Полностью удалить кластер и все его данные:

```powershell
minikube delete
```

> `minikube delete` удаляет кластер вместе с хранящимися в нём данными.

---

# Тесты через Docker Compose

Все команды выполняются в PowerShell из каталога проекта, в котором находится `compose.yaml`.

## 1. Подготовка

Запустите Docker Desktop и проверьте версии Docker и Docker Compose:

```powershell
docker version
docker compose version
```

## 2. Освобождение портов

Остановите активные процессы `kubectl port-forward` с помощью `Ctrl+C`, чтобы освободить порты `8080`, `3000` и `9090`.

Перейдите в каждый терминал, где запущен `kubectl port-forward`, и нажмите:

```text
Ctrl+C
```

Убедитесь с помощью PowerShell, что порты больше не используются:

```powershell
Get-NetTCPConnection -LocalPort 8080,3000,9090 -State Listen -ErrorAction SilentlyContinue
```

Если команда не вернула результат, Docker Compose сможет занять эти порты при запуске сервисов.

## 3. Модульные тесты

```powershell
docker compose --profile test run --rm unit-tests
```

Docker запускает Maven-контейнер и выполняет `mvn test`. PostgreSQL, Kafka и остальные сервисы не требуются, поскольку зависимости в тестах заменены mock-объектами.

Успешный запуск завершается строкой `BUILD SUCCESS`. После выполнения контейнер тестов автоматически удаляется благодаря флагу `--rm`.

## 4. Запуск всего стека

```powershell
docker compose up --build -d
docker compose ps
```

Дождитесь состояния `healthy` у сервисов `app`, `postgres`, `kafka` и `influxdb`. Команда без профиля не запускает `gatling` и `unit-tests`.

После запуска доступны следующие адреса:

| Сервис | Адрес |
|---|---|
| REST API | <http://localhost:8080/api/messages> |
| Health | <http://localhost:8080/actuator/health> |
| Grafana | <http://localhost:3000> |
| Prometheus | <http://localhost:9090> |
| InfluxDB | <http://localhost:8086> |
| Метрики PostgreSQL | <http://localhost:9187/metrics> |

Данные для входа в Grafana: `admin` / `admin`.

При запуске через Docker Compose команда `port-forward` не нужна: порты уже опубликованы в `compose.yaml`.

## 5. Smoke-тест API

После запуска стека выполните быструю проверку основных частей приложения:

```powershell
.\scripts\smoke-test.ps1
```

Скрипт отправляет реальные HTTP-запросы, проверяет цепочку `REST -> Spring -> JPA -> PostgreSQL`, а также основные ошибочные запросы.

## 6. Нагрузочный тест Gatling

```powershell
docker compose --profile load run --build --rm gatling
```

Во время запуска:

1. Стартуют необходимые зависимости: InfluxDB, Spring-приложение, PostgreSQL и Kafka.
2. Gatling ожидает готовности `app` и `influxdb`.
3. Собирается образ из `Dockerfile.gatling`.
4. 10 пользователей плавно запускаются в течение 20 секунд.
5. Каждый пользователь выполняет сценарий `POST -> GET -> LIST -> DELETE -> GET 404`.
6. Запросы отправляются на внутренний адрес <http://app:8080>.
7. Метрики записываются в базу InfluxDB `gatling`.
8. HTML-отчёт сохраняется в каталоге `gatling-results`.
9. Контейнер Gatling удаляется благодаря `--rm`, а зависимости продолжают работать.

Критерии успешного теста:

- результат `BUILD SUCCESS`;
- не более 1% запросов со статусом `KO`;
- p95 меньше 1000 мс.

`BUILD FAILURE` после выполнения запросов означает, что нарушен хотя бы один порог Gatling.

## 7. Запуск с другой нагрузкой

Например, чтобы запустить 30 пользователей в течение 60 секунд:

```powershell
docker compose --profile load run --build --rm `
  -e USERS=30 `
  -e DURATION_SECONDS=60 `
  gatling
```

## 8. Открытие HTML-отчёта

Следующая команда найдёт и откроет последний сформированный отчёт Gatling:

```powershell
Get-ChildItem .\gatling-results -Recurse -Filter index.html |
  Sort-Object LastWriteTime -Descending |
  Select-Object -First 1 |
  ForEach-Object { Start-Process $_.FullName }
```

## 9. Просмотр результатов в Grafana

Откройте <http://localhost:3000> и перейдите в папку `Simple demo`:

- `Spring API - Prometheus` (`application.json`) показывает метрики Spring, JVM, Kafka и PostgreSQL;
- `Gatling load test - InfluxDB` (`gatling.json`) показывает результаты Gatling.

После завершения теста выберите диапазон `Last 15 minutes` и подождите до 5 секунд, пока данные обновятся.

## 10. Диагностика

```powershell
docker compose ps
docker compose logs -f app
docker compose logs kafka
docker compose logs influxdb
docker compose logs prometheus
docker compose logs grafana
```

Из режима `logs -f` можно выйти с помощью `Ctrl+C`. Контейнеры при этом продолжат работать.

## 11. Пересборка после изменения кода

### Быстрая пересборка с кэшем

```powershell
docker compose --profile load build app gatling
docker compose up -d app
docker compose --profile load run --rm gatling
```

### Полная пересборка без старого кэша

```powershell
docker compose --profile load build --no-cache app gatling
```

С флагом `--no-cache` Docker повторяет все стадии сборки, поэтому Maven-зависимости могут быть загружены заново. Для `unit-tests` пересборка не нужна: исходный код подключается в контейнер через volume.

## 12. Остановка

Остановить стек, сохранив данные:

```powershell
docker compose down
```

Удалить стек вместе со всеми данными:

```powershell
docker compose down -v
```

> **Внимание:** `docker compose down -v` безвозвратно удаляет volumes PostgreSQL, Kafka, InfluxDB, Prometheus и Grafana.
