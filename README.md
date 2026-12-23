# Halyava Radar

Сервис на Java 21 и Spring Boot, который параллельно и периодически опрашивает три открытых REST API, приводит ответы к единой модели `ApiRecord` и сохраняет их в JSON или CSV. Опрос запускается, останавливается и проверяется через собственный REST API; сохранённые записи можно получить целиком или по источнику.

## Источники

| Имя | API | Что получаем | Пример набора параметров |
|---|---|---|---|
| `cheapshark` | [CheapShark](https://apidocs.cheapshark.com/) | Скидки и бесплатные раздачи игр: цена, обычная цена, тип предложения (`DISCOUNT`, `GIVEAWAY`, `FREE_TO_PLAY`), магазин, рейтинги | `storeID=7 upperPrice=10 pageSize=2 onSale=1` |
| `freetogame` | [FreeToGame](https://www.freetogame.com/api-doc) | Бесплатные игры: жанр, платформа, издатель, системные требования, скриншоты; не больше двух игр на задачу | `platform=pc category=shooter sort-by=release-date` |
| `kursrublya` | [Курс рубля](https://kurs-rublya.ru/) | История курса валюты к рублю по данным ЦБ РФ: одна запись с массивом точек | `currency=USD limit=3` |

Параметры набора передаются в запрос к API как query-параметры. Для `kursrublya` параметр `currency` обязателен и становится частью пути запроса.

Каждая запись хранится в одном формате:

```json
{
  "source": "kursrublya",
  "title": "Курс USD/RUB",
  "url": "https://kurs-rublya.ru",
  "fetchedAt": "2026-12-06T23:16:43.008991564Z",
  "data": {
    "currencyCode": "USD",
    "quoteCurrency": "RUB",
    "count": 3,
    "points": [
      { "date": "2026-12-03", "ratePerUnit": 83.0426 },
      { "date": "2026-12-04", "ratePerUnit": 82.838 },
      { "date": "2026-12-05", "ratePerUnit": 83.3782 }
    ]
  }
}
```

`data` содержит поля конкретного API (здесь показана часть). В CSV поля `source`, `title`, `url`, `fetchedAt` становятся колонками, а `data` хранится как JSON в одной ячейке.

## Настройки `application.yml`

Значения по умолчанию лежат в `src/main/resources/application.yml`:

```yaml
polling:
  max-concurrent-tasks: 3
  max-threads: 10
  interval-seconds: 10
  format: json
  mode: overwrite
  file-path: data/records
  sources:
    cheapshark:
      - storeID: "7"
        upperPrice: "10"
        pageSize: "2"
        onSale: "1"
      - upperPrice: "0"
        pageSize: "2"
    freetogame:
      - platform: pc
        category: shooter
        "[sort-by]": release-date
      - platform: browser
        category: mmorpg
        "[sort-by]": popularity
    kursrublya:
      - currency: USD
        limit: "3"
      - currency: EUR
        limit: "3"
```

| Поле | Значение |
|---|---|
| `max-concurrent-tasks` | `n` — сколько задач выполняется одновременно, не меньше 1 |
| `max-threads` | Наибольшее `n`, которое можно передать в запросе; ограничивает число потоков пула |
| `interval-seconds` | `t` — пауза в секундах между завершением опроса задачи и её следующим запуском, не меньше 0 |
| `format` | `json` или `csv` |
| `mode` | `overwrite` или `append` |
| `file-path` | Папка и имя файла без расширения; расширение добавляется по формату (`data/records.json`) |
| `sources` | Для каждого API — список наборов параметров, минимум два |

Ключ `"[sort-by]"` записан в скобках, чтобы Spring сохранил дефис в имени параметра. Неверные значения в файле (`n = 0`, `max-threads = 0`, отрицательный `t`, пустой список наборов) не дают приложению запуститься.

## Как работает опрос

- **Задача** — один API с одним набором параметров. При настройках по умолчанию задач шесть: по две на каждый API.
- Одновременно выполняется не больше `n` задач. Остальные ждут свободный поток пула.
- Следующий опрос задачи начинается не раньше, чем через `t` секунд после завершения её предыдущего опроса. Если задач больше, чем `n`, реальный интервал может быть больше `t`.
- **Одинаковые задачи** (тот же API и те же параметры): при `t ≠ 0` объединяются в одну; при `t = 0` выполняются как отдельные независимые задачи и опрашивают API без паузы.
- Ошибка, таймаут или неверный ответ одной задачи записываются в лог и не останавливают ни её следующие опросы, ни другие задачи.
- Запись в файл потокобезопасна: методы записи и чтения `StorageService` объявлены `synchronized`, поэтому записи всех задач сохраняются, а чтение не видит файл в середине записи.

### Режимы записи

| Режим | Поведение |
|---|---|
| `overwrite` | Первая успешная запись после запуска заменяет содержимое файла, следующие записи этого запуска добавляются к нему |
| `append` | Все записи добавляются к уже сохранённым |

Неудачный опрос файл не меняет. Успешный ответ без записей считается результатом: при `overwrite` он может оставить пустой файл (`[]` в JSON или один заголовок в CSV).

### Имя файла

Файл всегда сохраняется в папке из `file-path` (`data/`). В теле запуска можно указать `fileName`:

| `fileName` | `format` | Файл |
|---|---|---|
| не указан | не указан | `data/records.json` |
| `rates` | `csv` | `data/rates.csv` |
| `rates.csv` | не указан | `data/rates.csv` — формат взят из расширения |
| `rates.csv` | `json` | ошибка 400: расширение не совпадает с форматом |
| `rates.txt` | — | ошибка 400: неподдерживаемое расширение |
| `../rates` | — | ошибка 400: в имени допустимы только буквы, цифры, `_` и `-` |

## REST API

Сервер слушает порт `8080`. Все ответы — JSON.

Готовые запросы для IntelliJ — в [`requests.http`](requests.http).

| Метод и путь | Назначение |
|---|---|
| `POST /polling/start` | Запуск опроса |
| `POST /polling/stop` | Остановка опроса |
| `GET /polling/status` | Запущен ли опрос, активные задачи, `n` и `t` |
| `GET /data` | Записи из файла текущего или последнего запуска; `?source=` — только одного API |

### `POST /polling/start`

Тело необязательно, как и каждое его поле. Не переданное поле берётся из `application.yml`.

| Поле | Тип | Значение |
|---|---|---|
| `apis` | массив строк | Какие API опрашивать; по умолчанию все из `sources` в yml |
| `n` | число | Число одновременных задач, от 1 до `max-threads` |
| `t` | число | Интервал в секундах |
| `format` | `json` / `csv` | Формат файла, регистр не важен |
| `mode` | `overwrite` / `append` | Режим записи, регистр не важен |
| `fileName` | строка | Имя файла, см. «Имя файла» |
| `sources` | объект | Свои наборы параметров по API; список для API полностью заменяет его наборы из yml |

Запуск с настройками по умолчанию:

```bash
curl -X POST localhost:8080/polling/start
```

```json
{
  "running": true,
  "tasks": [
    { "source": "cheapshark", "params": { "storeID": "7", "upperPrice": "10", "pageSize": "2", "onSale": "1" } },
    { "source": "cheapshark", "params": { "upperPrice": "0", "pageSize": "2" } },
    { "source": "freetogame", "params": { "platform": "pc", "category": "shooter", "sort-by": "release-date" } },
    { "source": "freetogame", "params": { "platform": "browser", "category": "mmorpg", "sort-by": "popularity" } },
    { "source": "kursrublya", "params": { "currency": "USD", "limit": "3" } },
    { "source": "kursrublya", "params": { "currency": "EUR", "limit": "3" } }
  ],
  "n": 3,
  "t": 10
}
```

Запуск со своими параметрами — только курс рубля, два одинаковых набора, `t = 0`, CSV:

```bash
curl -X POST localhost:8080/polling/start \
  -H "Content-Type: application/json" \
  -d '{"apis":["kursrublya"],"n":2,"t":0,"fileName":"rates.csv",
       "sources":{"kursrublya":[{"currency":"USD","limit":"3"},{"currency":"USD","limit":"3"}]}}'
```

```json
{
  "running": true,
  "tasks": [
    { "source": "kursrublya", "params": { "currency": "USD", "limit": "3" } },
    { "source": "kursrublya", "params": { "currency": "USD", "limit": "3" } }
  ],
  "n": 2,
  "t": 0
}
```

С тем же телом, но `"t": 10` в `tasks` останется одна задача: одинаковые объединятся.

При `t = 0` запросы к API идут без паузы, и внешний сервис может начать отвечать `429 Too Many Requests`. Такой сценарий лучше останавливать через несколько секунд.

### `POST /polling/stop`

```bash
curl -X POST localhost:8080/polling/stop
```

```json
{ "running": false, "tasks": [], "n": 3, "t": 10 }
```

Новые опросы больше не начинаются; ответ приходит после завершения опросов, которые уже выполнялись, и записи их результатов. Повторная остановка ничего не делает и тоже возвращает `200`. Когда опрос остановлен, `n` и `t` показываются из `application.yml`.

### `GET /polling/status`

```bash
curl localhost:8080/polling/status
```

Ответ такой же, как у `start` и `stop`.

### `GET /data`

```bash
curl localhost:8080/data
curl "localhost:8080/data?source=kursrublya"
```

Возвращает массив записей в формате, показанном в разделе «Источники». Читается файл текущего запуска, после остановки — последнего; до первого запуска — файл из `application.yml`. Если файла нет, ответ — пустой массив.

### Ошибки

| Код | Когда | Пример ответа |
|---|---|---|
| `400` | Неверные значения: `n < 1`, `n > max-threads`, `t < 0`, неизвестный API, пустой список наборов, недопустимое имя файла, неизвестный `source` в `/data` | `{"error":"Неверные параметры запроса","details":"Parameter n must be at least 1"}` |
| `400` | Тело не читается: неверный JSON, неизвестное поле, `format` не `json`/`csv` | `{"error":"Некорректное тело запроса","details":"..."}` |
| `409` | Запуск, когда опрос уже идёт | `{"error":"Опрос уже запущен","details":"Polling is already running"}` |
| `500` | Файл с данными не удалось прочитать | `{"error":"Не удалось прочитать данные","details":"..."}` |

```bash
curl -X POST localhost:8080/polling/start -H "Content-Type: application/json" -d '{"apis":["weather"]}'
```

```json
{ "error": "Неверные параметры запроса", "details": "Source weather does not exist" }
```

## Логи

- `logs/polling.log` — по две строки на каждый опрос: `[START]` перед запросом и `[END]` после него. Время с миллисекундами, поток, API, параметры, результат.
- `logs/halyava-radar.log` — общий лог приложения уровня INFO и выше, со стеками ошибок.

```text
02:16:25.238 [polling-1] [START] cheapshark storeID=7 upperPrice=10 pageSize=2 onSale=1
02:16:25.957 [polling-1] [END] cheapshark storeID=7 upperPrice=10 pageSize=2 onSale=1 OK records=2
02:16:26.001 [polling-1] [START] kursrublya currency=USD limit=3
02:16:26.291 [polling-1] [END] kursrublya currency=USD limit=3 OK records=1
```

| Результат в `[END]` | Значение |
|---|---|
| `OK records=N` | Ответ получен, `N` записей переданы на сохранение |
| `ERROR <сообщение>` | Ошибка запроса или разбора ответа, например `Unexpected HTTP status: 429` |
| `TIMEOUT` | API не ответил вовремя: подключение дольше 10 секунд или ответ дольше 20 секунд |
| `INTERRUPTED` | Поток опроса прерван во время запроса |

Папки `data/` и `logs/` создаются при работе и исключены из Git.

## Запуск

Нужен JDK 21. Команды выполняются из корня проекта (`gradlew.bat` в Windows).

```bash
./gradlew bootRun
```

Или собрать исполняемый jar и запустить его:

```bash
./gradlew bootJar
java -jar build/libs/halyava-radar-1.0-SNAPSHOT.jar
```

После запуска опрос не идёт, пока не вызван `POST /polling/start`. Порт можно сменить аргументом `--server.port=9090`.

Остановка приложения — `Ctrl+C`. Spring закрывает контекст: сначала останавливается опрос (как `/polling/stop`), затем закрываются пул потоков и HTTP-клиент.

## Сборка и тесты

```bash
./gradlew test    # тесты и HTML-отчёт покрытия
./gradlew build   # тесты, проверка покрытия и сборка jar
```

Тесты не обращаются к сети: HTTP-клиент заменяется моком Mockito, контроллеры проверяются через MockMvc, многопоточные сценарии — через `CountDownLatch` и подмену времени (`Clock`).

Покрытие считает JaCoCo. `./gradlew build` падает, если тесты покрывают меньше 70% строк. Отчёт: `build/reports/jacoco/test/html/index.html`.

## Архитектура

```mermaid
flowchart LR
    Client[HTTP-клиент] --> PC[PollingController]
    Client --> DC[DataController]
    PC --> PS[PollingService]
    DC --> PS
    PS --> SCH[PollingScheduler]
    PS --> SSF[StorageServiceFactory]
    SSF -. создаёт .-> SS[StorageService]
    SCH --> POOL[ScheduledThreadPoolExecutor]
    SCH --> R[PollingTaskRunner]
    R --> REG[SourceRegistry]
    R --> SS
    REG --> CS[CheapSharkSource]
    REG --> FG[FreeToGameSource]
    REG --> KR[KursRublyaSource]
    CS --> HTTP[ApiHttpClient]
    FG --> HTTP
    KR --> HTTP
    SS --> FS{{FileStorage}}
    FS --> JSON[JsonFileStorage]
    FS --> CSV[CsvFileStorage]
```

| Пакет | Содержимое |
|---|---|
| `api` | Контроллеры и обработчик ошибок. Только принимают запрос и вызывают `PollingService` |
| `config` | `ApplicationConfig` — все бины приложения в одном классе; `PollingProperties` — настройки из yml |
| `core.polling` | `PollingService` — проверка запроса и подготовка задач; `PollingScheduler` — потоки и расписание; `PollingTaskRunner` — один опрос и лог `[START]`/`[END]` |
| `core.source` | Интерфейс `ApiSource`, реестр источников и по пакету на каждый API: источник и маппер ответа в `ApiRecord` |
| `core.http` | `ApiHttpClient` — GET-запрос с таймаутом и проверкой кода ответа |
| `core.service` | `StorageService` — запись и чтение через `synchronized`, режим `overwrite`/`append` |
| `core.storage` | Интерфейс `FileStorage` и реализации для JSON и CSV |

Новый API добавляется классом, реализующим `ApiSource`, его регистрацией в `ApplicationConfig` и наборами параметров в `application.yml`.

Путь одного опроса: поток пула вызывает `PollingTaskRunner` → источник из `SourceRegistry` делает запросы через `ApiHttpClient` → маппер превращает JSON-ответ в `ApiRecord` → `StorageService` в `synchronized`-методе записывает их через `FileStorage` → `PollingScheduler` планирует следующий запуск задачи через `t` секунд после окончания опроса.
