# Halyava Radar

Консольное приложение на Java 21, которое собирает игровые предложения и другие данные из внешних API и сохраняет их в JSON или CSV. Сохранённые записи можно читать без обращения к API и фильтровать по источнику.

## Источники

| Имя для CLI | API | Что получаем сейчас |
|---|---|---|
| `cheapshark` | [CheapShark](https://www.cheapshark.com/api/1.0/deals) | Скидки GOG до $10 и бесплатные предложения; до двух предложений в каждой выборке |
| `freetogame` | [FreeToGame](https://www.freetogame.com/api/games) | Два последних по дате выхода бесплатных PC-шутера |
| `kursrublya` | [Курс рубля](https://kurs-rublya.ru/api/v1/rates/USD/series/?limit=3) | История USD/RUB: до трёх точек в одной записи |

Параметры запросов заданы в `ApplicationFactory`. Источники опрашиваются последовательно; при сбое одного сбор остальных продолжается, причина попадает в лог. Прерывание потока останавливает сбор без сохранения незавершённого результата.

## Запуск

Нужен JDK 21. Команды выполняются из корня проекта; Gradle запускается через wrapper (`gradlew.bat` в Windows).

```bash
# Справка: без аргументов — общая, с именем команды — подробная
./gradlew run
./gradlew run --args="fetch --help"
./gradlew run --args="read --help"

# Все источники → JSON; файл будет перезаписан
./gradlew run --args="fetch --path data/records.json"

# Выбранные источники → CSV
./gradlew run --args="fetch --sources cheapshark,freetogame --format csv --path data/records.csv"

# Добавить записи к уже сохранённым
./gradlew run --args="fetch --sources kursrublya --mode append --path data/records.json"

# Читать файл целиком или отфильтровать записи
./gradlew run --args="read --path data/records.json"
./gradlew run --args="read --format csv --path data/records.csv --source cheapshark"

# Тесты и сборка дистрибутива со скриптами запуска и зависимостями
./gradlew test
./gradlew installDist
./build/install/halyava-radar/bin/halyava-radar --help
```

По умолчанию: все источники, формат `json`, режим `overwrite`. Параметр `--path` обязателен; `append` добавляет записи без удаления дубликатов, в CSV заголовок остаётся один. Значения формата и режима можно писать в любом регистре.

Повторные имена в `--sources` удаляются: `--sources freetogame,cheapshark,freetogame` опросит каждый из двух источников один раз. Порядок опроса выбранных источников не гарантируется. Пустой выбор источников и неизвестные имена отклоняются до запросов и записи файла.

| Результат сбора | Сохранение | Сообщение |
|---|---|---|
| Все выбранные источники ответили успешно | По выбранному режиму | В логе указано число сохранённых записей |
| Часть источников завершилась ошибкой | Сохраняются записи успешных источников | Предупреждение с именами источников с ошибками |
| Все выбранные источники завершились ошибкой | Файл не создаётся и не изменяется | Ошибка с именами источников с ошибками |
| Поток выполнения прерван | Сбор прекращается без сохранения | Ошибка выполнения команды |
| Ошибка аргументов, включая пустой выбор | Запросы и сохранение не выполняются | Ошибка аргументов и справка |

Успешный ответ без записей отличается от ошибки: он считается успехом. При `overwrite` такой результат заменяет содержимое JSON на `[]`, а CSV — на один заголовок. При частичном сбое `overwrite` также заменяет старое содержимое только полученными записями; записи недоступных источников из старого файла не переносятся. `append` сохраняет старые записи и добавляет новые.

## Данные и вывод

`read` выводит JSON независимо от формата входного файла. Ниже условная запись с сокращённым содержимым `data`; так же выглядит элемент массива в сохранённом JSON:

```json
[
  {
    "source": "cheapshark",
    "title": "Example Game",
    "url": "https://www.cheapshark.com/redirect?dealID=example",
    "fetchedAt": "2026-11-19T12:00:00Z",
    "data": { "salePrice": 1.99, "currency": "USD", "type": "DISCOUNT" }
  }
]
```

Та же запись в CSV: поля `ApiRecord` становятся колонками, а `data` хранится как JSON внутри одной ячейки. Кавычки внутри CSV-ячейки удваиваются.

```csv
"source","title","url","fetchedAt","data"
"cheapshark","Example Game","https://www.cheapshark.com/redirect?dealID=example","2026-11-19T12:00:00Z","{""salePrice"":1.99,""currency"":""USD"",""type"":""DISCOUNT""}"
```

Служебные сообщения идут в stderr, логи уровня INFO и выше — также в `logs/halyava-radar.log`. Каталоги `data/` и `logs/` исключены из Git. Команды реализуют `Runnable` и сами не возвращают коды завершения. `Main` не вызывает `System.exit`: при нормальном возврате из `main`, включая обработанные ошибки, процесс обычно завершается с кодом `0`. Ошибки нужно проверять по сообщениям; код процесса не является признаком успешного сбора. Picocli сохраняет внутренние коды ошибки аргументов и выполнения, требуемые его обработчиками, но `Main` не передаёт их операционной системе.

## Структура пакетов

- `org.halyavaradar.core` (`model`, `http`, `service`, `source`, `storage`) — ядро, не зависит от CLI и `config`.
- `org.halyavaradar.config` — сборка объектов приложения.
- `org.halyavaradar.cli` — консольные команды на picocli и фабрика CLI.
- `org.halyavaradar.Main` — точка входа.

## Как связаны классы

Основные зависимости показаны стрелками, создание объектов — пунктиром. Поля параметров CLI и детали отдельных API опущены, чтобы схема оставалась компактной.

```mermaid
classDiagram
    class ApplicationFactory {
        -JsonMapper jsonMapper
        -HttpClient httpClient
        -ApiHttpClient apiHttpClient
        -Clock clock
        +createSourceRegistry() SourceRegistry
        +createAggregator(sourceRegistry) ApiAggregator
        +getJsonMapper() JsonMapper
        +createStorageService(path, format) StorageService
        +close()
    }
    class StorageServiceFactory {
        <<interface>>
        +createStorageService(path, format) StorageService
    }
    class CommandLineFactory {
        -ApiAggregator aggregator
        -SourceRegistry sourceRegistry
        -StorageServiceFactory storageServiceFactory
        -JsonMapper jsonMapper
        +create() CommandLine
    }
    class FetchCommand {
        -ApiAggregator aggregator
        -SourceRegistry sourceRegistry
        -StorageServiceFactory storageServiceFactory
        +run() void
    }
    class ReadCommand {
        -StorageServiceFactory storageServiceFactory
        -JsonMapper jsonMapper
        +run() void
    }
    class SourceRegistry {
        -Map~String,ApiSource~ sources
    }
    class ApiSource {
        <<interface>>
        +fetch() List~ApiRecord~
    }
    class ApiHttpClient {
        -HttpClient httpClient
        -Duration requestTimeout
    }
    class FileStorage {
        <<interface>>
        +save(records)
        +append(records)
        +load() List~ApiRecord~
    }
    Main ..> ApplicationFactory : создаёт и закрывает
    Main ..> CommandLineFactory : создаёт CLI
    ApplicationFactory ..> SourceRegistry : создаёт
    ApplicationFactory ..> ApiAggregator : создаёт
    StorageServiceFactory <|.. ApplicationFactory
    CommandLineFactory ..> RadarCommand : создаёт корневую команду
    CommandLineFactory ..> FetchCommand : создаёт
    CommandLineFactory ..> ReadCommand : создаёт
    CommandLineFactory --> ApiAggregator
    CommandLineFactory --> SourceRegistry
    CommandLineFactory --> StorageServiceFactory
    ApplicationFactory ..> StorageService : создаёт для выбранного формата
    FetchCommand --> StorageServiceFactory
    ReadCommand --> StorageServiceFactory
    FetchCommand --> ApiAggregator : aggregator
    FetchCommand --> SourceRegistry : sourceRegistry
    ApiAggregator --> SourceRegistry : sourceRegistry
    SourceRegistry --> ApiSource : sources
    ApiSource <|.. CheapSharkSource
    ApiSource <|.. FreeToGameSource
    ApiSource <|.. KursRublyaSource
    CheapSharkSource --> ApiHttpClient
    FreeToGameSource --> ApiHttpClient
    KursRublyaSource --> ApiHttpClient
    FetchCommand ..> StorageService : write
    ReadCommand ..> StorageService : read
    StorageService --> FileStorage : storage
    FileStorage <|.. JsonFileStorage
    FileStorage <|.. CsvFileStorage
```

У каждого источника есть общий `ApiHttpClient`, свой mapper, общий `JsonMapper`, адреса запросов и `Clock`. Источники создают `ApiRecord(source, title, url, fetchedAt, data)`. Контракт `ApiSource.fetch()` требует возвращать список, никогда `null`; отсутствие записей обозначается пустым списком, сбой — исключением. Агрегатор объединяет записи и возвращает `FetchResult`: записи, число успешных источников (включая вернувшие пустой список) и имена источников с ошибками. Сами исключения сразу записываются в лог и в результате не хранятся. `FetchResult` хранит переданные списки без копирования. `FetchCommand` решает, сохранять ли результат, и сообщает о сбоях через лог.

Оба хранилища содержат `Path filePath` и общий `JsonMapper`. Фабрика создаёт только выбранную реализацию хранилища, а `Main` закрывает её HTTP-клиент после выполнения команды.
