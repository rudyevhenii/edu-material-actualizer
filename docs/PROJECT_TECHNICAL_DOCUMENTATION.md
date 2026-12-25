# Технічна документація проєкту edu-material-actualizer (ультимативна версія)

Цей документ є цілковитим технічним описом проєкту `edu-material-actualizer`. Він поєднує інвентаризацію репозиторію, опис архітектури, детальні алгоритми, механізми паралельного виконання, метрики, тестування та обмеження. Усі твердження підтверджені вихідним кодом. Секрети (ключі API, паролі) не включено.

## 1. Загальна інформація про проєкт

| Атрибут | Значення | Джерело |
|---|---|---|
| Назва проєкту | `edu-material-actualizer` | `settings.gradle`, рядок 1 |
| Group / версія | `dev.rudyevhenii` / `0.0.1-SNAPSHOT` | `build.gradle`, рядки 10–11 |
| Тип застосунку | Spring Boot серверний REST API (без фронтенду, без автентифікації) | `EduMaterialActualizerApplication.java`, `DocumentController.java` |
| Мова / runtime | Java 21 (Gradle toolchain) | `build.gradle`, рядки 13–16 |
| Основний фреймворк | Spring Boot 4.1.1 | `build.gradle`, рядок 5 |
| Збірка | Gradle 9.8.1 (wrapper) | `gradle/wrapper/gradle-wrapper.properties` |
| Базовий пакет | `dev.rudyevhenii.edu_material_actualizer` | вихідний код |
| Точка входу | `EduMaterialActualizerApplication.main()` | `src/main/java/dev/rudyevhenii/edu_material_actualizer/EduMaterialActualizerApplication.java`, рядки 9–11 |
| Розмір вихідного коду | 89 Java-файлів у `src/main` + 3 тестові класи + Gatling симуляція | інвентаризація репозиторію |
| Dockerfile застосунку | Відсутній | перевірка кореня репозиторію |
| CI/CD | Відсутній (директорії `.github` немає) | перевірка кореня репозиторію |
| Ліцензія | Не вказана | перевірка кореня репозиторію |

Призначення системи (за кодом): автоматичний парсинг навчальних документів формату `.docx`, двозрівнева перевірка застарілості текстових фрагментів (локальна модель через Ollama + OpenAI GPT з веб-пошуком через MCP) і запис оновлених текстів безпосередньо у вихідний OOXML-файл. Стан обробки зберігається в Redis, файли — у MinIO.

## 2. Технологічний стек

| Рівень | Технологія / версія | Роль | Підтвердження (код / конфігурація) |
|---|---|---|---|
| Мова | Java 21 | основна мова | `build.gradle` |
| Фреймворк | Spring Boot 4.1.1 (webmvc, validation, restclient, data-redis, actuator) | REST API, DI, події, асинхронність, планувальник, метрики | `build.gradle` |
| Генерація API | OpenAPI Generator Gradle Plugin 7.4.0 + springdoc-openapi-starter-webmvc-ui 3.1.0 | контракт API, Swagger UI, згенерований інтерфейс `DocumentApi` | `build.gradle` рядки 77–98, `openapi-document.yaml` |
| MapStruct | 1.6.3 | мапери DTO ↔ домен ↔ Redis-сутність | `build.gradle` рядки 45–46 |
| Lombok | compile-only | boilerplate (@Builder, @Data, @RequiredArgsConstructor) | `build.gradle` рядки 51–54 |
| Документи | Apache POI poi-ooxml 5.5.1 | читання/запис `.docx` (XWPF) | `build.gradle` рядок 37 |
| AI, рівень 1 (System One) | Ollama через Spring Boot RestClient, `POST /v1/systemone` | класифікація «фрагмент потребує актуалізації?» | `systemone/*` |
| AI, рівень 2 (System Two) | Spring AI 2.0.1 `spring-ai-starter-model-openai`, OpenAI `gpt-5-mini` | структуроване переписування тексту | `build.gradle` рядок 31, `llm/openai/*` |
| Веб-пошук (інструмент LLM) | Spring AI MCP Client `spring-ai-starter-mcp-client`, сервер Wigolo (streamable-http `:3333/mcp`) | інструменти пошуку для LLM | `build.gradle` рядок 33, `OpenAiChatClientConfig.java` |
| Структований вивід | Spring AI `BeanOutputConverter<List<ParagraphResponse>>` | десеріалізація відповіді LLM у типи проєкту | `OpenAiExecutionService.java`, `OpenAiActualizerServiceImpl.java` |
| Токенайзер | jtokkit 1.1.0 (`O200K_BASE`) | підрахунок «зекономлених» токенів для метрики | `build.gradle` рядок 39, `EncodingConfig.java` |
| Сховище файлів | MinIO (minio-java 9.0.3), бакети `temporal` / `results` | вхідні та оброблені файли | `build.gradle` рядок 40, `minio/*` |
| База даних / метадані | Redis 7 (Spring Data Redis, `@RedisHash`, TTL 86400 с) | `DocumentInfo` (статус обробки) | `build.gradle` рядок 32, `document/entity/DocumentInfoEntity.java` |
| Метрики | Micrometer + `micrometer-registry-prometheus`, AspectJ AOP | лічильники токенів, гістограма тривалості, пули потоків | `build.gradle` рядки 38, 35, `metrics/*` |
| Моніторинг | Prometheus 3.8.0, Grafana 12.3.0 (Docker Compose) | scrape `/actuator/prometheus`, дашборди | `docker-compose.yaml`, `monitoring/` |
| Тести | JUnit 5, Spring Boot Test, commons-csv 1.14.1 | інтеграційний бенчмарк System One | `build.gradle` рядки 56–59 |
| Навантажувальне тестування | Gatling 3.16.1 (`io.gatling.gradle` плагін) | симуляція завантаження документів | `build.gradle` рядок 8, `src/gatling/` |
| Аналіз результатів | Python + pandas + scikit-learn + matplotlib | accuracy/precision/recall/F1, PNG-графіки | `../visualization/rq2` |
| Промпти | `.st` шаблони (StringTemplate-стильні ресурси) | системні промпти обох рівнів AI | `src/main/resources/prompts/` |
| HTTP-колекція | Bruno (`bruno/`) | ручне тестування API | `bruno/document/` |

Навмисно відсутнє (підтверджено відсутністю залежностей та коду): Spring Security / авторизація, SQL / JPA / Hibernate / Flyway / Liquibase, RabbitMQ / Kafka, векторні БД / embeddings / RAG, LangChain, OCR / PDFBox / Tika, Spring Retry / Resilience4j, бібліотеки моків (Mockito не додано), unit-тести сервісів, тести API, E2E-тести.

## 3. Структура репозиторію

```
edu-material-actualizer/
├─ build.gradle                # залежності, плагіни, generateDocumentApi (openapi-generator, gatling)
├─ settings.gradle             # rootProject.name = 'edu-material-actualizer'
├─ gradlew, gradlew.bat        # Gradle wrapper 9.8.1
├─ gradle/wrapper/             # gradle-wrapper.jar, gradle-wrapper.properties
├─ docker-compose.yaml         # інфраструктура: redis, minio, wigolo, prometheus, grafana
├─ .env.example                # шаблон змінних оточення (секрети не у репозиторії)
├─ .env                        # локальні секрети (виключено з git через .gitignore)
├─ HELP.md                     # згенерований Spring Initializr README
├─ docs/                       # документація (проєктна, незгенерована)
├─ bruno/                      # HTTP-колекція Bruno: opencollection.yml, document/, environments/local.yml
├─ monitoring/                 # prometheus.yml, grafana/provisioning/{datasources,dashboards}
├─ visualization/              # build_graphs.py, output/{d1,kev,tev1}/*.png (виключено з git)
└─ src/
   ├─ main/
   │  ├─ java/dev/rudyevhenii/edu_material_actualizer/
   │  │  ├─ EduMaterialActualizerApplication.java     # точка входу (@SpringBootApplication)
   │  │  ├─ core/                                       # наскрізна логіка
   │  │  │  ├─ config/   ExecutorServiceConfig, RedisConfig, SchedulerConfig, PropertiesConfig
   │  │  │  ├─ exceptions/ GlobalExceptionHandler + 10 класів RuntimeException
   │  │  │  ├─ dto/      ErrorResponse (+ FieldError)
   │  │  │  ├─ properties/ ExecutorProperties
   │  │  │  └─ util/     GeneratorUtils, StreamUtils
   │  │  ├─ document/    # життєвий цикл документа
   │  │  │  ├─ DocumentController.java, DocumentStatus.java
   │  │  │  ├─ dto/      DocumentInfoRequest, DocumentResponse, DocumentStatusResponse
   │  │  │  ├─ domain/   Document, DocumentInfo, AggregatedBlock, ParagraphChunk, TextChunk
   │  │  │  ├─ entity/   DocumentInfoEntity (@RedisHash, TTL 86400)
   │  │  │  ├─ event/    DocumentUploadCompletedEvent, DocumentStatusChangedEvent
   │  │  │  ├─ listener/ DocumentProcessingListener, DocumentTrackerListener
   │  │  │  ├─ mapper/   DocumentMapper, DocumentEntityMapper (MapStruct)
   │  │  │  ├─ repository/ DocumentInfoRepository, DocumentInfoRepositoryImpl, SpringDataDocumentInfoRepository
   │  │  │  └─ service/  DocumentProcessingService(+Impl), DocumentInfoService(+Impl),
   │  │  │                DocumentParserService(+Impl), DocumentModifierService(+Impl)
   │  │  ├─ llm/openai/  # рівень System Two (OpenAI)
   │  │  │  ├─ config/          OpenAiChatClientConfig
   │  │  │  ├─ integration/dto/ TextRequest, ParagraphRequest, ParagraphResponse, TextResponse
   │  │  │  ├─ mapper/          OpenAiMessageConverter, OpenAiActualizerMapper
   │  │  │  └─ service/         OpenAiActualizerService(+Impl), OpenAiExecutionService
   │  │  ├─ systemone/         # рівень System One (Ollama)
   │  │  │  ├─ AbstractSystemOneClient.java, SystemOneClient.java, SystemOneType.java
   │  │  │  ├─ ai/ollama/       OllamaClient, OllamaModel, properties/OllamaProperties
   │  │  │  ├─ config/          SystemOneRestClientConfig, SystemOnePropertiesConfig
   │  │  │  ├─ constants/       QuestionKey
   │  │  │  ├─ integration/dto/ Request, Response, Question, Answer
   │  │  │  ├─ properties/      SystemOneProperties
   │  │  │  ├─ service/         SystemOneExecutionService
   │  │  │  └─ validator/       SystemOneThresholdValidator
   │  │  ├─ metrics/            # спостережуваність
   │  │  │  ├─ TrackTokenUsage.java, TrackTokenSavings.java
   │  │  │  ├─ DocumentProcessingMetrics.java, ExecutorPoolMetrics.java
   │  │  │  ├─ aop/             TokenUsageAspect, TokenSavingsAspect
   │  │  │  ├─ config/          MetricsConfig, EncodingConfig
   │  │  │  └─ service/         TokenCounterService
   │  │  └─ minio/              # об'єктне сховище
   │  │     ├─ config/          MinioConfig, MinioPropertiesConfig
   │  │     ├─ constants/       MinioBucketName (temporal, results)
   │  │     ├─ properties/      MinioProperties
   │  │     ├─ scheduler/       MinioFilesScheduler
   │  │     └─ service/         MinioStorageService
   │  └─ resources/
   │     ├─ application.yaml               # основна конфігурація
   │     ├─ openapi/openapi-document.yaml  # OpenAPI 3.1 контракт (Document API)
   │     ├─ openapi/common-components.yaml # спільні компоненти OpenAPI
   │     └─ prompts/
   │        ├─ llm/actualizationSystemPrompt.st   # системний промпт System Two
   │        └─ system-one/instructions.st         # питання для System One
   ├─ gatling/
   │  ├─ java/dev/rudyevhenii/edu_material_actualizer/performance/
   │  │  └─ DocumentUploadSimulation.java   # симуляція завантаження документів
   │  └─ resources/feeders/
   │     └─ documents.csv                   # список DOCX для навантажувального тесту
   └─ test/
      ├─ java/dev/rudyevhenii/edu_material_actualizer/
      │  ├─ EduMaterialActualizerApplicationTests.java   # contextLoads
      │  ├─ systemone/SystemOneBenchmarkQualityTest.java # інтеграційний бенчмарк System One
      │  └─ utils/DatasetGeneratorTest.java              # генерація CSV-датасетів з .docx
      └─ resources/
         ├─ application-test.yaml               # тестовий профіль (threshold 0.3, модель kev)
         └─ systemone/datasets/{ua,en}/{given,expected,result/{d1,kev,tev1}}/  # .docx + CSV
```

Директорії `build/`, `.gradle/`, `.idea/`, `target`-подобні артефакти містять лише згенеровану компіляцію (в тому числі `build/generated-openapi` зі згенерованим інтерфейсом `DocumentApi` та DTO). Важливих скриптів або конфігурацій у них немає.

## 4. Архітектура системи

### 4.1. Загальний опис

Фактична архітектура — шарований event-driven моноліт в одному Spring Boot-застосунку, організований за технічною ознакою пакетів (`core`, `document`, `llm/openai`, `systemone`, `metrics`, `minio`). DDD / Hexagonal / порти та адаптери не виділяються.

Система є двозрівневою каскадною:
- **Рівень 1 (System One):** локальна модель через Ollama, класифікує текстовий блок на наявність часовочутливих фактів (встановлює прапорець `requiredActualization`). Це не генеративне оновлення, а рішення про потребу в подальшій перевірці.
- **Рівень 2 (System Two):** генеративна модель OpenAI gpt-5-mini з веб-пошуком через MCP Wigolo, оновлює лише блоки з `requiredActualization=true`.

### 4.2. Компоненти та пошук відповідальностей

| Компонент | Файл | Призначення | Ключові методи | Статус | Обмеження |
|---|---|---|---|---|---|
| EduMaterialActualizerApplication | `.../EduMaterialActualizerApplication.java` | Точка входу `@SpringBootApplication` | `main()` | Реалізовано | – |
| DocumentController | `.../document/DocumentController.java` | REST API, 5 ендпоїнтів, реалізує згенерований `DocumentApi` | `uploadDocument`, `getAllDocumentsInfo`, `getAllDocumentsInfoByStatus`, `getDocumentStatus`, `downloadDocument` | Реалізовано | Немає валідації типу файлу/MIME, немає авторизації |
| DocumentProcessingService | `.../document/service/DocumentProcessingService.java` + `DocumentProcessingServiceImpl.java` | Точка початку обробки: створення `DocumentInfo`, збереження у MinIO, публікація події | `processDocument(MultipartFile)`, `downloadResultFile(UUID)` | Реалізовано | – |
| DocumentInfoService | `.../document/service/DocumentInfoService.java` + `DocumentInfoServiceImpl.java` | CRUD метаданих документів у Redis через репозиторій | `createDocumentInfo`, `getDocumentInfoById`, `updateDocumentInfoStatus`, `findAll`, `findAllByStatus` | Реалізовано | Redis TTL 86400 с — метадані зникають через добу |
| DocumentInfoRepository / SpringDataDocumentInfoRepository | `.../document/repository/` | spring-data-redis CrudRepository над `DocumentInfoEntity` | `create`, `findById`, `findAll`, `findAllByStatus`, `update` | Реалізовано | `@EnableRedisRepositories` у `RedisConfig`; Redis обов'язковий при старті |
| DocumentParserService | `.../document/service/DocumentParserService.java` + `DocumentParserServiceImpl.java` | Парсинг `.docx` через Apache POI XWPF на 3 рівні | `parseDocument(InputStream)` | Реалізовано | Лінійний парсинг абзаців; хвостовий фрагмент включається у останній блок; лише абзаци |
| DocumentModifierService | `.../document/service/DocumentModifierService.java` + `DocumentModifierServiceImpl.java` | Запис `updatedText` назад у `XWPFRun` in-place | `updateTextBlocks(Document)` | Реалізовано | Замінює лише текст runs; структуру не змінює |
| DocumentProcessingListener | `.../document/listener/DocumentProcessingListener.java` | Оркестратор конвеєра (подія → парсинг → S1 → S2 → модифікація → збереження) | `handleDocument(DocumentUploadCompletedEvent)` (`@Async("virtualExecutor")`) | Реалізовано | Будь-який виняток → FAILED, повторних спроб немає |
| DocumentTrackerListener | `.../document/listener/DocumentTrackerListener.java` | Оновлення статусу в Redis за подією зміни статусу | `onJobStatusChangedEvent(DocumentStatusChangedEvent)` | Реалізовано | – |
| DocumentStatus | `.../document/DocumentStatus.java` | Перелік статусів: PENDING, PROCESSING, COMPLETED, FAILED | enum | Реалізовано | – |
| Доменні класи | `.../document/domain/{Document,DocumentInfo,AggregatedBlock,ParagraphChunk,TextChunk}.java` | Внутрішня модель документа з посиланнями на живі POI-об'єкти | builders, getters/setters (Lombok) | Реалізовано | Тримають живі посилання на POI — небезпечно після закриття потоку |
| OllamaClient | `.../systemone/ai/ollama/OllamaClient.java` | Конкретний клієнт Ollama (`@ConditionalOnProperty app.system-one.type=ollama`) | `getEndpoint()` → `/v1/systemone`, `getModel()` | Реалізовано | Активний лише при `type=ollama` |
| AbstractSystemOneClient | `.../systemone/AbstractSystemOneClient.java` | Базова реалізація: шаблонний метод, асинхронні виклики Ollama на кожен блок | `doActualizationCheck`, `makeAsyncCall` | Реалізовано | Немає обробки `null` відповіді, ClassCastException у валідаторі → FAILED |
| SystemOneExecutionService | `.../systemone/service/SystemOneExecutionService.java` | RestClient виклик Ollama, замір тривалості | `executeCall(endpoint, request)` (`@Timed`) | Реалізовано | Немає тайм-аутів на рівні RestClient, немає retry |
| SystemOneThresholdValidator | `.../systemone/validator/SystemOneThresholdValidator.java` | Порогова перевірка `noul` | `verifyThreshold(AggregatedBlock, Response)` (`@TrackTokenSavings`) | Реалізовано | Приведення `(Answer.Noul)` без перевірки типу; `noul` без null-перевірки |
| OllamaModel | `.../systemone/ai/ollama/OllamaModel.java` | Доступні моделі: `tev1:0.8b`, `d1:3b`, `kev:4b-q4_k_m` | enum | Реалізовано | Вибір однієї моделі через `app.system-one.ollama.model` |
| OpenAiActualizerService | `.../llm/openai/service/OpenAiActualizerService.java` + `OpenAiActualizerServiceImpl.java` | Актуалізація блоків, позначених System One | `actualizeMaterials(Document)` | Реалізовано | Обробляються лише блоки з `requiredActualization=true` |
| OpenAiExecutionService | `.../llm/openai/service/OpenAiExecutionService.java` | Виклик ChatClient, замір токенів | `executeCall(converter, paragraph, block)` (`@TrackTokenUsage`) | Реалізовано | Тайм-аути HTTP-клієнта 60/600/120/600 с |
| OpenAiChatClientConfig | `.../llm/openai/config/OpenAiChatClientConfig.java` | Конфігурація ChatClient: MCP-інструменти Wigolo, `SimpleLoggerAdvisor`, системний промпт | `chatClient(...)`, `openAiHttpClientBuilderCustomizer()` | Реалізовано | Фактичний виклик інструменту пошуку моделлю не підтверджений коду |
| OpenAiMessageConverter | `.../llm/openai/mapper/OpenAiMessageConverter.java` | Серіалізація блоку у JSON масиву `{id, textRequests:[{id, originalText}]}` | `convertToString(AggregatedBlock)` | Реалізовано | – |
| OpenAiActualizerMapper | `.../llm/openai/mapper/OpenAiActualizerMapper.java` | MapStruct мапінг ParagraphChunk/TextChunk → ParagraphRequest/TextRequest | `map(...)` | Реалізовано | – |
| MinioStorageService | `.../minio/service/MinioStorageService.java` | Завантаження/завантаження об'єктів у бакети `temporal` / `results` | `saveTemporaryFile`, `saveResultFile`, `downloadTemporalFile`, `downloadResultFile` | Реалізовано | Об'єктне ім'я `{id}/{originalFileName}` |
| MinioFilesScheduler | `.../minio/scheduler/MinioFilesScheduler.java` | Щогодинне очищення об'єктів старших за `app.minio.files.cleanup` | `cleanupOldFiles()` (`@Scheduled`) | Реалізовано | Ключ конфігурації містить помилку пису `exriration` |
| TokenUsageAspect | `.../metrics/aop/TokenUsageAspect.java` | Підрахунок вхідних/вихідних токенів LLM | `llm.input.tokens`, `llm.output.tokens` (Counter) | Реалізовано | – |
| TokenSavingsAspect | `.../metrics/aop/TokenSavingsAspect.java` | Оцінка токенів, які «не потрібно було відправити» через відфільтрований S1 блок | `system_one.tokens.saved` (Counter) | Реалізовано | Це оцінка, не рахунок-фактура OpenAI |
| DocumentProcessingMetrics | `.../metrics/DocumentProcessingMetrics.java` | Лічильники та таймер обробки документів | `document.processing.completed/failed/active/duration` | Реалізовано | – |
| ExecutorPoolMetrics | `.../metrics/ExecutorPoolMetrics.java` | Гейжери пулів потоків (active, queued, size, max) | `app.executor.pool.active.threads`, `app.executor.pool.queued.tasks`, тощо | Реалізовано | – |
| GlobalExceptionHandler | `.../core/exceptions/GlobalExceptionHandler.java` | `@RestControllerAdvice`: 10+ обробників винятків → `ErrorResponse` | обробники винятків | Реалізовано | – |
| ExecutorServiceConfig | `.../core/config/ExecutorServiceConfig.java` | `virtualExecutor` (virtual threads); `systemOneExecutor` (fixed 10); `llmExecutor` (fixed 8); `@EnableAsync` | `virtualExecutor()`, `systemOneExecutor()`, `llmExecutor()` | Реалізовано | – |

## 4.3. Загальна архітектура (Mermaid)

```mermaid
flowchart TB
    subgraph Client["Клієнт / інтегратор"]
        U[Користувач / Bruno / curl]
    end

    subgraph App["edu-material-actualizer (Spring Boot 4.1.1, Java 21)"]
        direction TB
        API["DocumentController<br/>REST API (згенерований DocumentApi)"]
        DPS["DocumentProcessingServiceImpl<br/>створення DocumentInfo, подія upload"]
        DIS["DocumentInfoServiceImpl<br/>CRUD DocumentInfo у Redis"]
        subgraph AsyncPipeline["Асинхронний конвеєр (@Async virtualExecutor)"]
            L1["DocumentProcessingListener<br/>@EventListener DocumentUploadCompletedEvent"]
            PRS["DocumentParserServiceImpl<br/>Apache POI XWPF: .docx -> AggregatedBlock[]"]
            S1["AbstractSystemOneClient<br/>-> OllamaClient -> SystemOneExecutionService<br/>POST /v1/systemone (Ollama)"]
            S1V["SystemOneThresholdValidator<br/>noul >= threshold -> requiredActualization"]
            S2["OpenAiActualizerServiceImpl<br/>-> OpenAiExecutionService -> ChatClient<br/>Spring AI OpenAI gpt-5-mini + MCP Wigolo"]
            MODS["DocumentModifierServiceImpl<br/>run.setText(updatedText, 0)"]
            L2["DocumentTrackerListener<br/>@EventListener DocumentStatusChangedEvent -> Redis"]
        end
        METRICS["Метрики: TokenUsageAspect, TokenSavingsAspect,<br/>DocumentProcessingMetrics, ExecutorPoolMetrics,<br/>TokenCounterService (jtokkit O200K_BASE), @Timed<br/> Micrometer -> Prometheus /actuator/prometheus"]
        EXC["GlobalExceptionHandler (@RestControllerAdvice) -> ErrorResponse"]
        SCHED["MinioFilesScheduler (@Scheduled щогодини)"]
    end

    subgraph Infra["Зовнішня інфраструктура"]
        REDIS[("(Redis 7)<br/>DocumentInfoEntity, TTL 86400 с")]
        MINIO[("(MinIO)<br/>бакети temporal / results")]
        OLLAMA[("Ollama<br/>моделі tev1:0.8b, d1:3b, kev:4b-q4_K_M")]
        OPENAI[("OpenAI API<br/>модель gpt-5-mini")]
        WIGOLO[("Wigolo MCP server<br/>streamable-http :3333/mcp, веб-пошук")]
        PROM["Prometheus<br/>scrape /actuator/prometheus"]
        GRAF["Grafana<br/>дашборди JVM / System One / Token savings / пули потоків"]
    end

    U -->|"POST /api/documents"| API
    U -->|"GET /api/documents, status, download"| API
    API --> DPS
    DPS --> MINIO
    DPS --> DIS
    DPS -->|"publish DocumentUploadCompletedEvent"| L1
    API --> EXC
    L1 --> PRS
    PRS -->|"XWPFDocument (в пам'яті)"| L1
    L1 --> S1
    S1 --> OLLAMA
    S1 --> S1V
    S1V -->|"requiredActualization=true"| S2
    S2 --> OPENAI
    OPENAI <-.->|"MCP tool callbacks"| WIGOLO
    S2 --> MODS
    MODS --> MINIO
    L1 -->|"publish DocumentStatusChangedEvent"| L2
    L2 --> REDIS
    S2 -.->|"TrackTokenUsage"| METRICS
    S1V -.->|"TrackTokenSavings"| METRICS
    S1 -.->|"@Timed system_one.block.duration"| METRICS
    App -.->|"/actuator/prometheus"| PROM
    PROM --> GRAF
    SCHED -.->|"@Scheduled cron"| MINIO
```

## 4.4. Потоки даних (послідовність, happy path)

```mermaid
sequenceDiagram
    autonumber
    participant U as Користувач
    participant API as DocumentController
    participant DPS as DocumentProcessingServiceImpl
    participant DIS as DocumentInfoServiceImpl / Redis
    participant MINIO_T as MinIO (temporal)
    participant BUS as Подія DocumentUploadCompletedEvent
    participant L1 as DocumentProcessingListener (@Async)
    participant P as DocumentParserServiceImpl (Apache POI)
    participant S1 as System One: Ollama (POST /v1/systemone)
    participant S1V as SystemOneThresholdValidator (поріг 0.7)
    participant S2 as System Two: OpenAI gpt-5-mini + MCP Wigolo
    participant M as DocumentModifierServiceImpl
    participant MINIO_R as MinIO (results)
    participant L2 as DocumentTrackerListener / Redis

    U->>API: POST /api/documents (multipart .docx)
    API->>DPS: processDocument(file)
    DPS->>DIS: createDocumentInfo -> Redis (PENDING)
    DPS->>MINIO_T: saveTemporaryFile (temporal/{id}/{fileName})
    DPS->>BUS: publish DocumentUploadCompletedEvent(id, path)
    BUS->>L1: @EventListener, @Async("virtualExecutor")
    L1->>L1: статус PROCESSING (DocumentStatusChangedEvent)
    L1->>MINIO_T: downloadTemporalFile(path)
    L1->>P: parseDocument(inputStream)
    P-->>L1: Document (AggregatedBlock[], живі XWPF-об'єкти)
    L1->>S1: doActualizationCheck(blocks) - паралельно x10
    S1->>S1: POST /v1/systemone на кожен блок
    S1-->>L1: Response.answers.requires_actualization.noul (Double)
    L1->>S1V: verifyThreshold(block, response)
    S1V->>S1V: noul >= 0.7 -> block.requiredActualization = true
    L1->>S2: actualizeMaterials(blocks) - тільки requiredActualization, паралельно x8
    S2->>S2: ChatClient: system(aggregatedText) + user(format + JSON chunkів)
    S2->>OPENAI: gpt-5-mini (MCP-інструменти Wigolo доступні)
    OPENAI-->>S2: BeanOutputConverter<List<ParagraphResponse>> (updatedText за id)
    S2-->>L1: оновлені TextChunk
    L1->>M: updateTextBlocks(document) -> run.setText(updatedText, 0)
    L1->>MINIO_R: saveResultFile -> results/{id}/{fileName}
    L1->>L2: DocumentStatusChangedEvent(id, COMPLETED)
    L2->>DIS: updateDocumentInfoStatus -> Redis (COMPLETED)
    L1-->>API: обробка завершена (відповідь користувачу уже була 202)
    U->>API: GET /api/documents/{id}/status -> COMPLETED
    U->>API: GET /api/documents/{id}/download -> .docx з MinIO (results)
```

Альтернативний scenарій помилки: будь-яке виняток у `handleDocument` → `catch (Exception e)` → лог `error` → `DocumentStatusChangedEvent(id, FAILED)` → Redis `FAILED`; завантаження результату кидає `DocumentStatusStateException` → HTTP 404. Повторних спроб немає.

## 5. Життєвий цикл документа

### 5.1. Завантаження документа (початковий етап)

`DocumentController.uploadDocument` (`DocumentController.java`, рядки 36–40) приймає `MultipartFile` та викликає `DocumentProcessingServiceImpl.processDocument` (`DocumentProcessingServiceImpl.java`, рядки 28–36):

1. `toCreateDocumentInfo(multipartFile)` створює `DocumentInfoRequest` з `fileName` і `contentType` з `MultipartFile`.
2. `documentInfoService.createDocumentInfo(documentInfoRequest)` (`DocumentInfoServiceImpl.java`, рядки 26–30) генерує UUID через `GeneratorUtils.uuid()`, встановлює `createdAt`/`updatedAt` через `GeneratorUtils.now()`, статус за замовчуванням `PENDING` (`DocumentInfo.java`, рядок 19), і викликає `repository.create(documentInfo)` → `DocumentInfoRepositoryImpl.create` (`DocumentInfoRepositoryImpl.java`, рядки 23–27), який мапить у `DocumentInfoEntity` і зберігає через `SpringDataDocumentInfoRepository.save`.
3. `minioStorageService.saveTemporaryFile(documentInfo.getId(), multipartFile)` (`MinioStorageService.java`, рядки 50–64) завантажує файл у бакет `temporal` з іменем об'єкта `{id}/{originalFileName}`.
4. `publisher.publishEvent(DocumentUploadCompletedEvent.create(documentInfo.getId(), savedFilePath))` публікує подію.
5. Контролер повертає `202 ACCEPTED` з `DocumentInfoDto`.

### 5.2. Асинхронна обробка

Подаття `DocumentUploadCompletedEvent` перехоплюється `DocumentProcessingListener.handleDocument` (`DocumentProcessingListener.java`, рядки 43–71), позначене `@Async("virtualExecutor")` та `@EventListener`. Обробка відбувається у virtual-thread пулі (`Executors.newVirtualThreadPerTaskExecutor()`).

Послідовність всередині `handleDocument`:

1. `documentProcessingMetrics.start()` — починає замір тривалості та інкрементує лічильник активних документів.
2. `publisher.publishEvent(DocumentStatusChangedEvent.create(id, PROCESSING))` — статус змінюється на `PROCESSING`.
3. `minioStorageService.downloadTemporalFile(savedFilePath)` — завантажує вхідний файл з MinIO бакету `temporal`.
4. `documentParserService.parseDocument(inputStream)` — парсить DOCX через Apache POI XWPF.
5. `systemOneClient.doActualizationCheck(document)` — класифікація блоків через Ollama (System One).
6. `llmActualizerService.actualizeMaterials(document)` — актуалізація через OpenAI (System Two, лише для блоків з `requiredActualization=true`).
7. `documentModifierService.updateTextBlocks(document)` — запис змін у `XWPFRun`.
8. `uploadProcessedDocument(event, document)` — серіалізація `XWPFDocument.write()` у байти і збереження у MinIO бакет `results`.
9. `DocumentStatusChangedEvent.create(id, COMPLETED)` — фінальний статус.

У блоці `catch (Exception e)` статус стає `FAILED`, а в `finally` викликається `documentProcessingMetrics.recordCompleted` або `recordFailed`.

### 5.3. Завантаження результату

`DocumentProcessingServiceImpl.downloadResultFile` (`DocumentProcessingServiceImpl.java`, рядки 39–47):
1. Отримує `DocumentInfo` з Redis через `documentInfoService.getDocumentInfoById(id)`.
2. Якщо статус не `COMPLETED`, кидає `DocumentStatusStateException` → HTTP 404.
3. Завантажує файл з MinIO бакету `results` через `minioStorageService.downloadResultFile(documentInfo)`.
4. Повертає `DocumentResponse` з `InputStreamResource` та `documentInfo`.

### 5.4. Перегляд статусу та переліку

- `GET /api/documents/{documentId}/status` → `DocumentStatusResponseDto` (`DocumentController.getDocumentStatus`, рядки 61–65).
- `GET /api/documents` → список всіх документів (`DocumentController.getAllDocumentsInfo`, рядки 43–49).
- `GET /api/documents/{status}` → фільтр за статусом (`DocumentController.getAllDocumentsInfoByStatus`, рядки 52–58).

### 5.5. Можливі стани документа

| Статус | Значення | Коли встановлюється |
|--------|----------|---------------------|
| PENDING | Документ принято, обробка не починалася | Після створення запису у `processDocument` |
| PROCESSING | ОбробкаGoing на | Після публікації `DocumentUploadCompletedEvent`, на початку `handleDocument` |
| COMPLETED | Успішна обробка | Після збереження результату у MinIO |
| FAILED | Помилка обробки | У блоці `catch` у `handleDocument` |

Перехід PENDING → PROCESSING → COMPLETED|FAILED є лінійним. Повторна обробка документа після FAILED не передбачається.

## 6. Завантаження та парсинг DOCX-документів

### 6.1. Бібліотеки та класи

Для роботи з DOCX використовується Apache POI `poi-ooxml:5.5.1` (`build.gradle`, рядок 54). Ключові класи:

- `XWPFDocument` — представлення DOCX-документа в пам'яті
- `XWPFParagraph` — абзац документа
- `XWPFRun` — запуск (run) — найменша одиниця тексту з однорідним форматуванням

Безпека POI ініціалізується у `@PostConstruct initPoiSecuritySettings` (`DocumentParserServiceImpl.java`, рядки 42–46): `ZipSecureFile.setMaxFileCount(10_000)` і `ZipSecureFile.setMinInflateRatio(0.001)` для захисту від zip-бомб.

### 6.2. Читання тексту

`DocumentParserServiceImpl.parseDocument` (`DocumentParserServiceImpl.java`, рядки 49–62):

```java
@Override
public Document parseDocument(InputStream inputStream) {
    try {
        XWPFDocument document = new XWPFDocument(inputStream);
        return Document.builder()
                .id(generator.uuid())
                .aggregatedBlocks(extractParagraphAggregatedText(document))
                .document(document)
                .build();
    } catch (NotOfficeXmlFileException | POIXMLException e) {
        throw new InvalidDocumentFormatException("File should be using modern format .docx");
    } catch (IOException e) {
        throw new DocumentProcessingException("Error while reading file: " + e.getMessage());
    }
}
```

Безпека POI ініціалізується у `@PostConstruct initPoiSecuritySettings` (`DocumentParserServiceImpl.java`, рядки 42–46):

```java
@PostConstruct
public void initPoiSecuritySettings() {
    ZipSecureFile.setMaxFileCount(MAX_FILE_COUNT);
    ZipSecureFile.setMinInflateRatio(MIN_INFLATE_RATIO);
}
```

де `MAX_FILE_COUNT = 10_000` і `MIN_INFLATE_RATIO = 0.001` (рядки 30–31) для захисту від zip-бомб.

### 6.3. Алгоритм формування AggregatedBlock

Метод `extractParagraphAggregatedText` (`DocumentParserServiceImpl.java`, рядки 64–98):

```java
private List<AggregatedBlock> extractParagraphAggregatedText(XWPFDocument document) {
    List<AggregatedBlock> aggregatedBlocks = new ArrayList<>();
    List<XWPFParagraph> allParagraphs = document.getParagraphs();

    if (allParagraphs.isEmpty()) {
        return aggregatedBlocks;
    }

    StringBuilder textBuilder = new StringBuilder();
    List<XWPFParagraph> paragraphs = new ArrayList<>();

    for (int i = 0; i < allParagraphs.size(); i++) {
        XWPFParagraph paragraph = allParagraphs.get(i);
        for (XWPFRun run : paragraph.getRuns()) {
            String text = run.getText(0);
            if (text != null) {
                textBuilder.append(text);
            }
        }
        paragraphs.add(paragraph);

        boolean isLastParagraph = (i == allParagraphs.size() - 1);
        if (!isLastParagraph) {
            textBuilder.append(System.lineSeparator());
        }

        if (textBuilder.length() >= charactersPerParagraph || (isLastParagraph && !textBuilder.isEmpty())) {
            aggregatedBlocks.add(buildAggregatedBlock(textBuilder, paragraphs));
            textBuilder.setLength(0);
            paragraphs.clear();
        }
    }

    return aggregatedBlocks;
}
```

Метод `buildAggregatedBlock` (`DocumentParserServiceImpl.java`, рядки 100–107):

```java
private AggregatedBlock buildAggregatedBlock(StringBuilder textBuilder, List<XWPFParagraph> paragraphs) {
    String aggregatedText = textBuilder.toString().replaceAll("\\s", " ");
    return AggregatedBlock.builder()
            .id(generator.uuid())
            .aggregatedText(aggregatedText)
            .paragraphChunks(extractParagraphChunks(paragraphs))
            .build();
}
```

Метод `extractParagraphChunks` (`DocumentParserServiceImpl.java`, рядки 109–120):

```java
private List<ParagraphChunk> extractParagraphChunks(List<XWPFParagraph> paragraphs) {
    List<ParagraphChunk> paragraphChunks = new ArrayList<>();
    for (XWPFParagraph paragraph : paragraphs) {
        ParagraphChunk paragraphChunk = ParagraphChunk.builder()
                .id(generator.uuid())
                .textChunks(extractTextChunks(paragraph))
                .paragraph(paragraph)
                .build();
        paragraphChunks.add(paragraphChunk);
    }
    return paragraphChunks;
}
```

Метод `extractTextChunks` (`DocumentParserServiceImpl.java`, рядки 122–137):

```java
private List<TextChunk> extractTextChunks(XWPFParagraph paragraph) {
    if (CollectionUtils.isEmpty(paragraph.getRuns())) {
        return Collections.emptyList();
    }
    List<TextChunk> textChunks = new ArrayList<>();

    for (XWPFRun run : paragraph.getRuns()) {
        TextChunk textChunk = TextChunk.builder()
                .id(generator.uuid())
                .originalText(run.getText(0))
                .run(run)
                .build();
        textChunks.add(textChunk);
    }
    return textChunks;
}
```

1. Отримує всі абзаци документа через `document.getParagraphs()`. Якщо список порожній — повертає порожній результат.
2. Ітерує абзаци за індексом (`for (int i = 0; ...)`), щоб знати, чи є поточний абзац останнім (`isLastParagraph`).
3. Для кожного абзацу ітерує всі `XWPFRun`, збирає текст через `run.getText(0)` у `StringBuilder textBuilder`.
4. Додає абзац у тимчасовий список `paragraphs`.
5. Додає розділювач рядка (`System.lineSeparator()`) між абзацами, окрім останнього.
6. Створює `AggregatedBlock` коли:
   - довжина `textBuilder` достигла або перевищила `charactersPerParagraph` (конфігурація `app.document.parser.aggregated-text.characters-per-paragraph`), **або**
   - це останній абзац і накопичений текст не порожній (хвостий фрагмент включається у блок).
7. Нормалізує текст: `textBuilder.toString().replaceAll("\\s", " ")`.
8. Очищує `textBuilder` та `paragraphs` після створення блоку.
9. Повертає список створених блоків.

**Приклад:** Якщо документ має три абзаци по 43, 55 та 46 символів (сумарно ≈146 з розділювачами), вони потрапляють у один `AggregatedBlock`, оскільки сума менше 500. Якщо останній абзац залишає хвіст < 500 символів після попередніх блоків, цей хвіст тепер включається у останній `AggregatedBlock` (раніше він втрачався).

### 6.4. Внутрішня структура документа

Три рівні вкладеності (`document/domain/`):

| Клас | Поля | Призначення |
|------|------|-------------|
| `Document` | `id: UUID`, `aggregatedBlocks: List<AggregatedBlock>`, `document: XWPFDocument` | Верхній рівень, тримає живе посилання на POI-документ |
| `AggregatedBlock` | `id: UUID`, `aggregatedText: String`, `requiredActualization: boolean`, `paragraphChunks: List<ParagraphChunk>` | Об'єднаний текстовий блок (~500 символів) |
| `ParagraphChunk` | `id: UUID`, `textChunks: List<TextChunk>`, `paragraph: XWPFParagraph` | Абзац всередині блоку |
| `TextChunk` | `id: UUID`, `originalText: String`, `updatedText: String`, `run: XWPFRun` | Окремий XWPFRun з оригінальним та оновленим текстом |

Кожен `TextChunk` тримає пряме посилання на `XWPFRun`, що дозволяє замінити текст in-place через `run.setText(updatedText, 0)` без перескладання документа.

### 6.5. Ідентифікатори

Кожен рівень має власний UUID, генерований через `GeneratorUtils.uuid()`:
- `Document.id` — унікальний ідентифікатор документа у межах одного прогону обробки.
- `AggregatedBlock.id` — ідентифікатор текстового блоку.
- `ParagraphChunk.id` — ідентифікатор абзацу всередині блоку.
- `TextChunk.id` — ідентифікатор текстового фрагменту (run), використовується для пов'язки з відповіддю від OpenAI.

### 6.6. Обмеження парсера

1. **Лише текстові абзаци.** Парсер ітерує лише `document.getParagraphs()`. Таблиці, зображення, колонтитули, гіперпосилання, списки як окремі елементи не обробляються.
2. **Нормалізація пробілів.** Агрегований текст нормалізується через `replaceAll("\\s", " ")`, що змінює всі види пробілів на один пробіл.

### 6.7. Що не підтримується

Парсер не обробляє: таблиці, зображення, колонтитули, примітки, оголошення, оголошення полів, оголошення сносок, хедерів/футерів DOCX. Лише texte абзаців через `XWPFParagraph.getRuns()`.

## 7. Перший етап — класифікація текстових блоків (System One)

### 7.1. Призначення

Перший етап — це класифікація, а не генеративне оновлення. Його мета — вияснити, чи містить текстовий блок factual claims, які можуть застаріти, і потребують перевірки. Рішення про те, чи застаріла інформація factually, НЕ приймається на цьому етапі. Етап лише встановлює прапорець `requiredActualization`, який визначає, чи потрібно відправляти блок на генеративну обробку.

### 7.2. Моделі та конфігурація

Доступні локальні моделі Ollama (`OllamaModel.java`, рядки 8–11):

| Модель | Ідентифікатор | Опис |
|--------|--------------|------|
| TEV1 | `tev1:0.8b` | Базова модель за замовчуванням |
| D1 | `d1:3b` | Альтернативна модель |
| KEV | `kev:4b-q4_K_M` | Квантована модель |

Вибір моделі konfigurujється через `app.system-one.ollama.model` (`application.yaml`, рядок 57: `tev1`). Тип рівня S1 — `app.system-one.type: ollama` (`application.yaml`, рядок 60). Клас `OllamaClient` активний лише якщо `type=ollama` (`@ConditionalOnProperty`, `OllamaClient.java`, рядок 15).

Endpoint: `ollamaProperties.endpoint()` за замовчуванням `/v1/systemone` (`OllamaProperties.java`, рядок 12), базова URL `http://localhost:11434` (`OllamaProperties.java`, рядок 11). Повний URL формується `RestClient` із `baseUrl` (`SystemOneRestClientConfig.java`, рядки 12–16).

### 7.3. Формування запиту

`AbstractSystemOneClient.makeAsyncCall` (`AbstractSystemOneClient.java`, рядки 58–71) створює об'єкт `Request`:

```java
Request request = Request.builder()
    .state(aggregatedBlock.getAggregatedText())  // текст блоку
    .questions(Map.of(
        QuestionKey.REQUIRES_ACTUALIZATION.getValue(),  // "requires_actualization"
        Question.Noul.builder()
            .instructions(instructionsText)  // вміст prompts/system-one/instructions.st
            .build()
    ))
    .model(getModel())  // ім'я моделі Ollama
    .build();
```

Поле `state` містить агрегований текст блоку. Поле `questions` — мапа з одним ключем `requires_actualization`, значення — `Question.Noul` із текстом інструкцій з файлу `prompts/system-one/instructions.st`:

```
Does this text contain specific software or hardware versions, exact dates,
statistical figures, active legal regulations, current industry standards,
current scientific consensus, or time-sensitive factual claims that are
prone to becoming obsolete and require factual verification against current data?
```

Поле `model` — ім'я моделі (наприклад, `tev1:0.8b`).

### 7.4. Виклик моделі

Запит відправляється через `SystemOneExecutionService.executeCall` (`SystemOneExecutionService.java`, рядки 17–23):

```java
@Timed(value = "system_one.block.duration", histogram = true)
public Response executeCall(String endpoint, Request request) {
    return ollamaRestClint.post()
            .uri(endpoint)
            .body(request)
            .retrieve()
            .body(Response.class);
}
```

Виклик синхронний HTTP POST на `{base-url}/v1/systemone`. Тайм-аути HTTP-клієнта конфігуруються глобально через `spring.http.clients.connect-timeout: 30s` і `spring.http.clients.read-timeout: 120s` (`application.yaml`, рядки 25–27). Для викликів до Ollama немає власних тайм-аутів на рівні `RestClient`.

Анотація `@Timed` реєструє гістограму `system_one.block.duration` через Micrometer. Виклики паралельні: кожен блок обробляється окремим `CompletableFuture` на `systemOneExecutor` (`AbstractSystemOneClient.doActualizationCheck`, рядки 45–56).

### 7.5. Формат відповіді

Відповідь моделлі десеріалізується у запис `Response` (`systemone/integration/dto/Response.java`):

```java
public record Response(
    String model,
    Map<String, Answer> answers,
    Usage usage
) {
    public record Usage(
        @JsonProperty("input_tokens") Long inputTokens,
        @JsonProperty("output_tokens") Long outputTokens
    ) {}
}
```

`Answer` — інтерфейс з `@JsonTypeInfo`, де єдиний підтип `Answer.Noul(Double noul)` (`systemone/integration/dto/Answer.java`, рядки 10–13). Поле `noul` — це оцінка (ймовірність/індекс) того, що текст містить застарілу інформацію.

### 7.6. Вирішення про требу актуалізації

`SystemOneThresholdValidator.verifyThreshold` (`SystemOneThresholdValidator.java`, рядки 22–30):

```java
public void verifyThreshold(AggregatedBlock aggregatedBlock, Response response) {
    Map<String, Answer> answers = response.answers();
    Answer answer = answers.get(QuestionKey.REQUIRES_ACTUALIZATION.getValue());
    Answer.Noul noul = (Answer.Noul) answer;

    if (noul.noul() >= threshold) {
        aggregatedBlock.setRequiredActualization(true);
    }
}
```

Поріг `threshold` з конфігурації `app.system-one.response.threshold` (за замовчуванням `0.7`, `application.yaml` рядок 59). Якщо `noul >= 0.7`, прапорець `requiredActualization` встановлюється в `true`. Якщо модель повертає `noul < 0.7`, прапор залишається `false` (значення за замовчуванням `AggregatedBlock.java`, рядок 18).

**Важливе уточнення:** це класифікація "потенційно потребує перевірки", а не підтвердження фактичної застарілості. Модель оцінює, чи містить текст часовочутливі факти, але не підтверджує, що вони застаріли.

### 7.7. Паралельне виконання

Усі блоки документа обробляються паралельно:

```java
List<CompletableFuture<Void>> futures = document.getAggregatedBlocks().stream()
    .map(block -> makeAsyncCall(block)
            .thenAccept(response -> thresholdValidator.verifyThreshold(block, response)))
    .toList();

CompletableFuture<Void> allOf = CompletableFuture.allOf(
    futures.toArray(new CompletableFuture[0])
);
allOf.join();
```

Кількість одночасно завантажених запитів обмежена розміром пулу `systemOneExecutor` — 10 потоків (`ExecutorProperties.systemOne`, `application.yaml` рядок 63). Якщо блоків більше, ніж 10, зайві задачі очікують у неobмеженій черзі `LinkedBlockingQueue` (`Executors.newFixedThreadPool` використовує неobмежену чергу за замовчуванням).

### 7.8. Обробка помилок

- Якщо `Answer` не є екземпляром `Answer.Noul`, виникає `ClassCastException` (`SystemOneThresholdValidator.java`, рядок 25). Це призведе до винятку у `handleDocument` і статусу `FAILED`.
- Якщо `noul` є `null`, виникає `NullPointerException` при розпаковуванні (`noul.noul()`).
- Немає повторних спроб (retry) для неудачливих запитів до Ollama.
- Немає обробки некоректної JSON-відповіді крім стандартної десеріалізації Jackson.

## 8. Другий етап — актуалізація тексту (System Two, OpenAI)

### 8.1. Призначення

Другий етап оновлює лише ті текстові блоки, для яких System One встановив `requiredActualization=true`. Це генеративний етап, який використовує OpenAI gpt-5-mini з можливістю веб-пошуку через MCP-інструменти.

### 8.2. Фільтрація блоків

`OpenAiActualizerServiceImpl.actualizeMaterials` (`OpenAiActualizerServiceImpl.java`, рядки 38–47):

```java
List<CompletableFuture<Void>> futures = document.getAggregatedBlocks().stream()
    .filter(AggregatedBlock::isRequiredActualization)
    .map(block -> fetchActualizedDocument(block)
            .thenAccept(responses -> applyUpdatesToBlock(block, responses)))
    .toList();

CompletableFuture<Void> allOf = CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]));
allOf.join();
```

Лише блоки з `requiredActualization=true` відправляються на обробку. Якщо жоден блок не позначений, викликів до OpenAI не відбувається.

### 8.3. Формування запиту

Для кожного блоку:
1. `OpenAiMessageConverter.convertToString(aggregatedBlock)` (`OpenAiMessageConverter.java`, рядки 18–23) серіалізує ієрархію блоків у JSON масив `List<ParagraphRequest>`, де кожен `ParagraphRequest` містить `id` і список `TextRequest{id, originalText}`.
2. Створюється `BeanOutputConverter<List<ParagraphResponse>>` для десеріалізації структурованої відповіді.
3. Виклик `OpenAiExecutionService.executeCall(converter, paragraph, aggregatedBlock)`.

У `OpenAiExecutionService.executeCall` (`OpenAiExecutionService.java`, рядки 23–30):

```java
return chatClient.prompt()
    .system(spec -> spec
            .param("aggregatedText", aggregatedBlock.getAggregatedText()))
    .user(u -> u.text("{format_instructions}\n\n{paragraphText}")
            .param("format_instructions", converter.getFormat())
            .param("paragraphText", paragraph))
    .call()
    .chatResponse();
```

- Системне повідомлення: вміст файлу `prompts/llm/actualizationSystemPrompt.st` з підставленою змінною `{aggregatedText}` (контекст поточного блоку).
- Користувацьке повідомлення: шаблон `"{format_instructions}\n\n{paragraphText}"`, де `format_instructions` — JSON-схема відповіді з `BeanOutputConverter`, а `paragraphText` — серіалізований JSON масиву чанків.

### 8.4. Структура вхідних даних для OpenAI

Відправляється JSON масив у форматі:

```json
[
  {
    "id": "<UUID>",
    "textRequests": [
      {"id": "<UUID>", "originalText": "<текст run>"}
    ]
  }
]
```

Кожен `ParagraphRequest` відповідає одному абзацу, кожен `TextRequest` — одному `XWPFRun`. Ідентифікатори зберігаються для подальшого пов'язання відповіді з початковими фрагментами.

### 8.5. Structured output та десеріалізація

Відповідь моделі очікується у форматі `List<ParagraphResponse>`, де кожен `ParagraphResponse` містить `id` і список `TextResponse{id, updatedText}` (`llm/openai/integration/dto/`).

`BeanOutputConverter.convert(text)` перетворює текстовий вивід моделі у список Java-об'єктів. Якщо модель повертає некоректний JSON, виникає виняток десеріалізації, який перехоплюється у `handleDocument` і призводить до статусу `FAILED`.

### 8.6. Застосування оновлень

`OpenAiActualizerServiceImpl.applyUpdatesToBlock` (`OpenAiActualizerServiceImpl.java`, рядки 62–76):

1. Будується мапа `Map<UUID, TextChunk>` з усіх текстових фрагментів блоку за їхніми ID.
2. Для кожного `ParagraphResponse` і кожного `TextResponse` пошук `TextChunk` за `id`.
3. Якщо `TextChunk` знайдено, встановлюється `textChunk.setUpdatedText(textResponse.updatedText())`.
4. ID, яких немає у початковому блоці, ігноруються мовчазно.

### 8.7. Вимоги системного промпта

Системний промпт `actualizationSystemPrompt.st` (оновлена версія, 27 рядків) встановлює такі правила:

**Правила дослідження (RESEARCH RULES):**
1. Переглянути ввередь вхід перед пошуком.
2. Використовувати Web Search Tool лише коли необхідна зовнішня перевірка.
3. **Максимально ОДИН виклик пошуку** для всього вхідного вводу, одна сфокусована кількість запитів, `max_results` = 3, `max_fetches` = 1 (якщо підтримується).
4. Ніколи не викликати пошук з порожнім або пробільним запитом.
5. Якщо сенсовий запит неможливо сформувати, не викликати інструмент і залишити оригінальний текст.
6. Не виконувати додаткових пошуків, фетчів або сканів.
7. Якщо дані невистачають або є неоднозначними — залишити оригінальний текст.
8. Не шукати чисто стилістичні або граматичні зміни.

**Правила редагування (EDITING RULES):**
1. Забереже мову, стиль, тон, термінологію, значення та поновлення речень.
2. Оновлювати лише інформацію, що вимагає фактичної коректки чи актуалізації.
3. Забереже кожен ID фрагменту, його порядок та розподіл оригінального тексту між фрагментами. Ніколи не об'єднувати, не розділяти, не вилучати, не змінювати порядок фрагментів.
4. Забереже усі початкові/кінцеві пробіли, пунктуацію та формулювальні символи.
5. Якщо зміна не необхідна, `updatedText` має дорівнювати `originalText`.

**Критичне розмежування:** ці правила є інструкціями моделлі. Програмний код НЕ гарантує їх виконання. Обмеження на один виклик пошуку задано лише текстом промпта, а не кодом. MCP-інструменти зареєстровані як доступні для моделі, але факт фактичного виклику інструменту пошуку моделлю під час актуалізації не підтверджений жодним тестом або логом у репозиторії.

### 8.8. Паралельне виконання

Виклики до OpenAI для кожного блоку виконуються паралельно на `llmExecutor` (`OpenAiActualizerServiceImpl.fetchActualizedDocument`, рядки 53–59). Розмір пулу — 10 потоків (`app.executor.pool-size.llm: 10`, `application.yaml` рядок 64). Бар'єр `allOf.join()` чекає завершення всіх блоку перед подальшим продолженням.

### 8.9. Тайм-аути

Налаштовані через `OpenAiChatClientConfig.openAiHttpClientBuilderCustomizer` (`OpenAiChatClientConfig.java`, рядки 37–44):
- connect: 60 секунд
- read: 600 секунд
- write: 120 секунд
- request: 600 секунд

## 9. Використання зовнішнього пошуку через MCP

### 9.1. Підключення MCP-сервера

Конфігурація у `application.yaml` (`application.yaml`, рядки 13–19):

```yaml
spring:
  ai:
    mcp:
      client:
        streamable-http:
          connections:
            wigolo:
              url: http://localhost:3333
              endpoint: /mcp
        request-timeout: 180s
```

MCP-сервер Wigolo (`ghcr.io/knockoutez/wigolo`) піднімається через Docker Compose (`docker-compose.yaml`, рядки 23–32), порт 3333, без автентифікації (`WIGOLO_SERVE_ALLOW_UNAUTHENTICATED=1`).

### 9.2. Реєстрація інструментів

У `OpenAiChatClientConfig.chatClient` (`OpenAiChatClientConfig.java`, рядки 25–34):

```java
List<ToolCallback> toolCallbacks = McpToolUtils.getToolCallbacksFromSyncClients(mcpSyncClients);

return chatClientBuilder
    .defaultTools(toolCallbacks)
    .defaultAdvisors(new SimpleLoggerAdvisor())
    .defaultSystem(systemPromptResource)
    .build();
```

`List<McpSyncClient> mcpSyncClients` автоматично підставляється Spring AI MCP Client автоконфігурацією. `McpToolUtils.getToolCallbacksFromSyncClients` перетворює MCP-клієнти у список `ToolCallback`, які реєструються як `defaultTools` у `ChatClient`. Це робить інструменти пошуку Wigolo доступними для виклику моделлю під час генерації.

### 9.3. Як модель ініціює пошук

Модель отримує доступ до інструментів через `defaultTools`. Системний промпт (`actualizationSystemPrompt.st`, правило 2) надає模ле вказівку використовувати Web Search Tool. Однак:
- Програмний код НЕ викликає інструмент пошуку явно.
- Програмний код НЕ перехоплює результати пошуку.
- Програмний код НЕ встановлює програмні ліміти на кількість викликів інструменту.
- Обмеження "максимум один виклик пошуку" задано лише текстом промпта, а не кодом.

### 9.4. Тайм-аути

`spring.ai.mcp.client.request-timeout: 180s` (`application.yaml`, рядок 19).

### 9.5. Розмежування інструкцій та реалізації

| Аспект | Де задано | Фактична реалізація в коді |
|--------|-----------|---------------------------|
| Використання веб-пошуку | Системний промпт (правило 2) | Інструменти зареєстровані, виклик моделлю не підтверджений |
| Ліміт пошукових викликів | Системний промпт (правило 3: максимум 1) | Немає програмного ліміту |
| max_results = 3 | Системний промпт (правило 3) | Немає програмного ліміту |
| Тайм-аут MCP | `application.yaml` (180s) | spring.ai.mcp.client.request-timeout |

## 10. Паралельне та асинхронне виконання

### 10.1. Виконавці потоків

`ExecutorServiceConfig` (`src/main/java/dev/rudyevhenii/edu_material_actualizer/core/config/ExecutorServiceConfig.java`):

| Бін | Тип | Розмір пулу | Джерело конфігурації | Призначення |
|-----|-----|-------------|---------------------|-------------|
| `virtualExecutor` | `Executors.newVirtualThreadPerTaskExecutor()` | не обмежений (virtual threads) | — | Асинхронна обробка документів (`@Async("virtualExecutor")`) |
| `systemOneExecutor` | `Executors.newFixedThreadPool(10)` | 10 | `app.executor.pool-size.system-one` | Паралельні запити до Ollama (System One) |
| `llmExecutor` | `Executors.newFixedThreadPool(8)` | 8 | `app.executor.pool-size.llm` | Паралельні запити до OpenAI (System Two) |

`ExecutorProperties` (`core/properties/ExecutorProperties.java`, рядки 6–10) мапить `app.executor.pool-size.{systemOne,llm}`.

### 10.2. Асинхронна обробка документів vs паралельні запити до моделей

Це два різні рівні паралелізму:

1. **Асинхронна обробка документів:** Кожен завантажений документ обробляється у власному virtual-потоку через `@Async("virtualExecutor")` у `DocumentProcessingListener.handleDocument`. Кілька документів можуть оброблятися одночасно, кожен у своєму потоці.

2. **Паралельні запити до моделей всередині одного документа:**
   - System One: кожен `AggregatedBlock` блоку обробляється окремим `CompletableFuture` на `systemOneExecutor` (макс. 10 одночасно).
   - System Two: кожен прапорений блок обробляється окремим `CompletableFuture` на `llmExecutor` (макс. 8 одночасно).

Усередині одного документу обробка етапів послідовна: parsing → System One → System Two → modify → save. Бар'єр `CompletableFuture.allOf().join()` чекає завершення всіх блоків на кожному етапі перед переходом до наступного.

### 10.3. Типи черг

Обидва `FixedThreadPool` створюються через `Executors.newFixedThreadPool(n)`, який використовує неobмежену `LinkedBlockingQueue` за замовчуванням. Це означає:
- Немає межі на кількість завдань, що можуть очікувати.
- Якщо всі потоки зайняті, нові задачі додаються у чергу.
- Немає відхилення завдань або блокування з тайм-аутом при додаванні у чергу.

### 10.4. Вплив черг на час обробки

Оскільки черги неobмежені, число одночасно оброблюваних документів обмежує лише liczba virtual threads (практично не обмежена). Усередині одного документу паралелізм обмежений розмірами пулів: 10 для System One, 8 для System Two. Якщо документ містить багато блоків, зайві чекають у чергах, що збільшує загальний час обробки цього документа.

### 10.5. Відсутність механізмів обмеження навантаження

У коді немає:
- Semaphore для ліміту одночасних HTTP-викликів.
- Circuit breaker.
- Retry механізму.
- Back-pressure.
- Rate limiting.

## 11. Застосування змін до DOCX-документа

### 11.1. Пошук відповідних фрагментів

Після отримання відповіді від OpenAI, `OpenAiActualizerServiceImpl.applyUpdatesToBlock` будує мапу всіх `TextChunk` блоку за їхніми UUID (`TextChunk::getId`), потім шукає відповідний `TextChunk` для кожного `TextResponse` з відповіддю. Це дозволяє точно поставити оновлений текст на місце початкового фрагменту.

### 11.2. Оновлення тексту у XWPFRun

`DocumentModifierServiceImpl.updateTextBlocks` (`DocumentModifierServiceImpl.java`, рядки 10–30):

```java
package dev.rudyevhenii.edu_material_actualizer.document.service;

import dev.rudyevhenii.edu_material_actualizer.document.domain.AggregatedBlock;
import dev.rudyevhenii.edu_material_actualizer.document.domain.Document;
import dev.rudyevhenii.edu_material_actualizer.document.domain.ParagraphChunk;
import dev.rudyevhenii.edu_material_actualizer.document.domain.TextChunk;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class DocumentModifierServiceImpl implements DocumentModifierService {

    @Override
    public void updateTextBlocks(Document document) {
        for (AggregatedBlock aggregatedTextBlock : document.getAggregatedBlocks()) {
            for (ParagraphChunk paragraphChunk : aggregatedTextBlock.getParagraphChunks()) {
                for (TextChunk textChunk : paragraphChunk.getTextChunks()) {
                    if (StringUtils.hasText(textChunk.getUpdatedText())) {
                        replaceOriginalText(textChunk);
                    }
                }
            }
        }
    }

    private void replaceOriginalText(TextChunk textChunk) {
        String updatedText = textChunk.getUpdatedText();
        textChunk.getRun().setText(updatedText, 0);
    }
}
```

Змінюється лише текст у `XWPFRun` через `run.setText(updatedText, 0)`. Форматування (шрифт, розмір, жирність, курсив, колір, відступи) зберігається, оскільки змінюється лише текстовий вміст run, а не сам об'єкт run або його властивості.

### 11.3. Розподіл тексту між фрагментами

Кожен `XWPFRun` стає окремим `TextChunk` з власним `originalText`. Якщо одна фраза розділена між декількома runs (наприклад, "Web" в одному run, "Security" в другому), модель має сама розподілити оновлений текст між цими ID відповідно до правил промпта ("Preserve every fragment ID, its order, and the original text distribution across fragments").

### 11.4. Формування кінцевого DOCX

Після оновлення всіх run, `DocumentProcessingListener.uploadProcessedDocument` (`DocumentProcessingListener.java`, рядки 73–85):
1. Створює `ByteArrayOutputStream`.
2. Викликає `poiDocument.write(out)` — серіалізує модифікований `XWPFDocument` у байти.
3. Створює `ByteArrayInputStream` з байтів.
4. Викликає `minioStorageService.saveResultFile(documentInfo, is, documentBytes.length)` — зберігає у бакет `results` з іменем `{id}/{originalFileName}`.
5. Публікує `DocumentStatusChangedEvent(id, COMPLETED)`.

### 11.5. Обмеження модифікації

- Змінюється лише текст runs. Структура документа (абзаци, таблиці, стилі) не змінюється.
- Якщо `updatedText` порожній або null, run не оновлюється (`StringUtils.hasText` перевірка).
- Якщо модель повертає `updatedText` для ID, яких немає у початковому блоці, таку відповідь ігнорує.
- Немає валідації, що оновлений текст не порушує структуру документа.

## 12. API, зберігання та статуси документів

### 12.1. REST API

Контролер `DocumentController` реалізує всі 5 ендпоїнтів через згенерований інтерфейс `DocumentApi`. Відповіді мапяться через `DocumentMapper` (MapStruct).

| Ендпоїнт | Метод | Дія | Ключові класи |
|----------|-------|-----|---------------|
| `/api/documents` | POST | Завантажити DOCX, статус PENDING | `DocumentController.uploadDocument`, `DocumentProcessingServiceImpl.processDocument` |
| `/api/documents` | GET | Список всіх документів | `DocumentController.getAllDocumentsInfo`, `DocumentInfoServiceImpl.getAllDocumentsInfo` |
| `/api/documents/{status}` | GET | Фільтр за статусом | `DocumentController.getAllDocumentsInfoByStatus`, `DocumentInfoServiceImpl.getDocumentsInfoByStatus` |
| `/api/documents/{documentId}/status` | GET | Отримати статус | `DocumentController.getDocumentStatus`, `DocumentInfoServiceImpl.getDocumentInfoStatus` |
| `/api/documents/{documentId}/download` | GET | Завантажити результат (лише COMPLETED) | `DocumentController.downloadDocument`, `DocumentProcessingServiceImpl.downloadResultFile` |

### 12.2. MinIO — сховище файлів

Два бакети (`MinioBucketName.java`):
- `temporal` — вхідні файли (завантажені користувачем)
- `results` — оброблені файли (результат актуалізації)

`MinioStorageService` (`minio/service/MinioStorageService.java`):
- `saveTemporaryFile(id, file)` — завантажує у `temporal/{id}/{filename}`, повертає ім'я об'єкта.
- `saveResultFile(documentInfo, stream, length)` — завантажує у `results/{id}/{filename}`.
- `downloadTemporalFile(objectName)` — завантажує з `temporal`.
- `downloadResultFile(documentInfo)` — завантажує з `results`.
- `@PostConstruct init()` — перевіряє існуючість бакетів і створює їх якщо відсутні.

Об'єктне ім'я формується як `{id}/{originalFileName}` (`resolveObjectName`, рядок 100).

### 12.3. Redis — метадані та статуси

`DocumentInfoEntity` (`document/entity/DocumentInfoEntity.java`):
- `@RedisHash(value = "documentInfo", timeToLive = 86400)` — сутність з TTL 24 години.
- `@Id UUID id`, `@Indexed DocumentStatus documentStatus`, `fileName`, `contentType`, `createdAt`, `updatedAt`.

`SpringDataDocumentInfoRepository` (`document/repository/SpringDataDocumentInfoRepository.java`) розширює `CrudRepository<DocumentInfoEntity, UUID>` і додає `findByDocumentStatus(DocumentStatus)`.

`DocumentInfoRepositoryImpl` (`document/repository/DocumentInfoRepositoryImpl.java`) — реалізація репозиторія з мапінгом через `DocumentEntityMapper`.

TTL 86400 секунд означає, що метадані документа автоматично видаляються Redis через добу. Файли у MinIO залишаються до планового очищення `MinioFilesScheduler`.

### 12.4. Життєвий цикл даних

| Етап | Збереження | Читання | Життєвий цикл |
|------|-----------|---------|---------------|
| Завантаження | Redis: `DocumentInfo` (PENDING) | — | TTL 24 години |
| Завантаження | MinIO `temporal/{id}/{file}` | — | Очищення планувальником |
| Обробка | Redis: оновлення статусу (PROCESSING → COMPLETED/FAILED) | Redis: читання статусу | TTL 24 години |
| Результат | MinIO `results/{id}/{file}` | MinIO: завантаження за documentId | Очищення планувальником |
| Завантаження результату | — | MinIO `results`, Redis: перевірка статусу | — |

### 12.5. Очищення файлів

`MinioFilesScheduler.cleanupOldFiles` (`minio/scheduler/MinioFilesScheduler.java`, рядки 32–35):
- `@Scheduled(cron = "${app.minio.files.scheduler.exriration.cron}")` — щогодини (`0 0 * * * *`).
- Видаляє об'єкти старші за `app.minio.files.cleanup` (`1d` за замовчуванням) з обох бакетів (`temporal` і `results`).

Примітка: ключ конфігурації містить орфографічну помилку `exriration` замість `expiration`, яка збережена і в коді, і в конфігурації.

### 12.6. Можливі стани документа

| Статус | Значення | Коли встановлюється |
|--------|----------|---------------------|
| PENDING | Документ принято, обробка не починалася | Після створення запису у `processDocument` |
| PROCESSING | ОбробкаGoing на | Після публікації `DocumentUploadCompletedEvent`, на початку `handleDocument` |
| COMPLETED | Успішна обробка | Після збереження результату у MinIO |
| FAILED | Помилка обробки | У блоці `catch` у `handleDocument` |

Перехід PENDING → PROCESSING → COMPLETED|FAILED є лінійним. Повторна обробка документа після FAILED не передбачається.

### 12.7. Обробка помилок

`GlobalExceptionHandler` (`src/main/java/dev/rudyevhenii/edu_material_actualizer/core/exceptions/GlobalExceptionHandler.java`) перехоплює винятки на рівні контролерів і повертає `ErrorResponse{code, message, errors[]}`:

| Виняток | HTTP статус |
|---------|-------------|
| `MethodArgumentTypeMismatchException` | 400 |
| `DocumentInfoNotFoundException` | 404 |
| `DocumentStatusStateException` | 404 |
| `StorageInitializationException` | 500 |
| `FileUploadException` | 500 |
| `FileRetrievalException` | 500 |
| `MinioCleanupException` | 500 |
| `InstructionsReadException` | 500 |
| `ConfigurationPropertiesBindException` | 500 |
| `Exception` (загальний) | 500 |

`downloadResultFile` кидає `DocumentStatusStateException`, якщо статус не `COMPLETED` (`DocumentProcessingServiceImpl.java`, рядки 41–44), що призводить до 404.

## 13. Моніторинг і збір метрик

### 13.1. Метрики, що генеруються застосунком

#### 13.1.1. Лічильники токенів LLM (`TokenUsageAspect`)

`metrics/aop/TokenUsageAspect.java` (`@AfterReturning @TrackTokenUsage` на `OpenAiExecutionService.executeCall`):
- `llm.input.tokens` — Counter, вхідні токени з `ChatResponse.getMetadata().getUsage().getPromptTokens()`.
- `llm.output.tokens` — Counter, вихідні токени з `getCompletionTokens()`.

#### 13.1.2. Лічильник екомілених токенів (`TokenSavingsAspect`)

`metrics/aop/TokenSavingsAspect.java` (`@AfterReturning @TrackTokenSavings` на `SystemOneThresholdValidator.verifyThreshold`):
- `system_one.tokens.saved` — Counter, оцінка токенів, які не потрібно відправляти OpenAI через фільтрацію System One.
- Розраховується через `TokenCounterService` з jtokkit `O200K_BASE`, повторною побудовою промпту для непрапорених блоків.

**Важливо:** це оцінка потенційної економії, а не рахунок-фактура OpenAI.

#### 13.1.3. Гістограма тривалості блоку System One

`SystemOneExecutionService.executeCall` (@Timed):
- `system_one.block.duration` — histogram, час виконання одного виклику до Ollama.
- Використовується для обчислення p50/p95/p99 у Grafana.

#### 13.1.4. Метрики обробки документів (`DocumentProcessingMetrics`)

`metrics/DocumentProcessingMetrics.java`:
- `document.processing.completed` — Counter, кількість успішних обробок.
- `document.processing.failed` — Counter, кількість невдалих обробок.
- `document.processing.active` — Gauge, кількість документів, що зараз обробляються (`AtomicInteger`).
- `document.processing.duration` — Timer з міткою `result=completed|failed`, гістограма тривалості обробки однієї документа всередині `handleDocument`.

Таймер починається на вході в `handleDocument` (`documentProcessingMetrics.start()`, рядок 46) і зупиняється у `finally` блоці (`recordCompleted`/`recordFailed`, рядки 66–69).

#### 13.1.5. Метрики пулів потоків (`ExecutorPoolMetrics`)

`metrics/ExecutorPoolMetrics.java`:
- `app.executor.pool.active.threads{pool="system_one"|"llm"}` — Gauge, активні потоки.
- `app.executor.pool.queued.tasks{pool="system_one"|"llm"}` — Gauge, завдання в черзі.
- `app.executor.pool.size{pool="system_one"|"llm"}` — Gauge, поточний розмір пулу.
- `app.executor.pool.max.size{pool="system_one"|"llm"}` — Gauge, maksymalny розмір пулу.

### 13.2. Експорт до Prometheus

- `management.endpoints.web.exposure.include=health,info,prometheus` (`application.yaml`, рядки 33–36).
- Ендпоінт `/actuator/prometheus` disponibilizuje всі Micrometer-метрики.
- Prometheus скрейпить `host.docker.internal:8080/actuator/prometheus` кожні 15 с (`monitoring/prometheus.yml`).

### 13.3. Grafana-дашборди

`monitoring/grafana/provisioning/dashboards/system-one-metrics.json` містить дашборд "RQ4 — Document processing and System One performance" із панелями:

| Панель | Метрика | Опис |
|--------|---------|------|
| System One blocks processed | `increase(system_one_block_duration_seconds_count)` | Кількість оброблених блоків |
| System One throughput | `sum(rate(system_one_block_duration_seconds_count))` | Блоків за секунду |
| System One mean block duration | `sum(rate(..._sum)) / sum(rate(..._count))` | Середній час класифікації блоку |
| HTTP 5xx responses | `increase(http_server_requests_seconds_count{status=~"5.."})` | Помилки сервера |
| System One block latency p50/p95/p99 | `histogram_quantile(0.50|0.95|0.99, ..._bucket)` | Перцентилі латентності |
| HTTP request rate by status | `sum by (status) (rate(http_server_requests_seconds_count))` | HTTP throughput |
| CPU utilization | `process_cpu_usage * 100`, `system_cpu_usage * 100` | CPU JVM/система |
| JVM heap memory | `jvm_memory_used_bytes{area="heap"}`, `jvm_memory_max_bytes` | Heap пам'ять |
| JVM live threads | `jvm_threads_live_threads`, `jvm_threads_daemon_threads` | Потоки JVM |
| Documents completed | `increase(document_processing_completed_total)` | Успішні документи |
| Documents failed | `increase(document_processing_failed_total)` | Невдалі документи |
| Document processing throughput | `sum(rate(document_processing_completed_total))` | Документів за секунду |
| Full document processing duration p50/p95/p99 | `histogram_quantile(..., document_processing_duration_seconds_bucket)` | Перцентилі повного циклу |
| Currently processing documents | `document_processing_active` | Активні обробки |
| Mean full document processing duration | `sum(rate(..._sum)) / sum(rate(..._count))` | Середній час |
| Executor active threads vs max | `app_executor_pool_active_threads`, `app_executor_pool_max_size` | Потоки пулів |
| Executor queued tasks | `app_executor_pool_queued_tasks` | Завдання в чергах |

### 13.4. Розмежування застосунок vs Prometheus/Grafana

Застосунок генерує підручні лічильники, гейги та таймери через Micrometer. Prometheus обчислює rate, increase, histogram_quantile на основі сирих даних. Grafana відображає вже обчислені показники. Virtual threads не відображаються окремо у стандартних метриках JVM потоків (`jvm_threads_live_threads` — це платформні потоки), їхню паралельність потрібно інструментувати додатково (зауваження в дашборді).

## 14. Тестування та оцінювання продуктивності

### 14.1. Наявні тести

| Клас | Шлях | Тип | Що перевіряється |
|------|------|-----|------------------|
| `EduMaterialActualizerApplicationTests` | `src/test/java/.../EduMaterialActualizerApplicationTests.java` | Unit/Integration | Завантаження контексту Spring (`contextLoads`) |
| `DatasetGeneratorTest` | `src/test/java/.../utils/DatasetGeneratorTest.java` | Integration | Генерація CSV-датасетів із `.docx` через `DocumentParserService` |
| `SystemOneBenchmarkQualityTest` | `src/test/java/.../systemone/SystemOneBenchmarkQualityTest.java` | Integration (бенчмарк) | Прогін `SystemOneClient.doActualizationCheck` над датасетами UA/EN через реальний Ollama |

Моків (Mockito тощо) у проєкті немає. Тести інтеграційні через `@SpringBootTest` із реальними зовнішніми сервісами.

### 14.2. Набори даних

`src/test/resources/dev/rudyevhenii/edu_material_actualizer/systemone/datasets/{ua,en}/`:
- `given/` — вихідні `.docx` лекції (UA: 25 файлів, EN: 7 файлів).
- `expected/` — CSV з розміткою ground truth: стовпці `id`, `text`, `expected_label`, `language`.
- `result/{d1,kev,tev1}/` — вихідні CSV бенчмарку (`id,text,expected_label,predicted_label,model,language`), виключені з git (`.gitignore` рядок 43).

Мітка `expected_label=true` означає, що текст потребує оновлення (за правилом з `instructions.st`).

### 14.3. SystemOneBenchmarkQualityTest

`SystemOneBenchmarkQualityTest.java` (`src/test/java/.../systemone/SystemOneBenchmarkQualityTest.java`):
1. Для кожного CSV у `expected/` створює `Document` з `AggregatedBlock` для кожного рядка.
2. Викликає `systemOneClient.doActualizationCheck(document)` — реальний HTTP до Ollama.
3. Записує результат у `result/{model}/{file}.csv` зі стовпцями `predicted_label`, `model`, `language`.
4. Тест не містить assert на якість моделі — це генератор звітів expected vs predicted, а не перевірочний тест з порогом пройдення.
5. Запуск під профілем `test` (`application-test.yaml`: `threshold=0.3`, модель `kev`).

Тест виконувся 2026-11-03 (підтверджено `build/test-results/`), час ≈ 46 хв, 0 помилок.

### 14.4. DatasetGeneratorTest

`DatasetGeneratorTest.java` (`src/test/java/.../utils/DatasetGeneratorTest.java`):
1. Читає `.docx` з `given/`.
2. Викликає `documentParserService.parseDocument(inputStream)`.
3. Записує кожен `AggregatedBlock` у CSV: `id, text, false, language` (мітка `false` — замовчування, без фактичної розмітки).
4. Використовується для генерації ground-truth датасетів.

### 14.5. Gatling навантажувальне тестування

`src/gatling/java/dev/rudyevhenii/edu_material_actualizer/performance/DocumentUploadSimulation.java`:

**Сценарій `DOCX full processing`:**
1. Під картину з CSV-фідера (`feeders/documents.csv`, 2 файли: Лекція №3, Лекція №4).
2. `POST /api/documents` з multipart DOCX, перевірка статусу 202, збереження `documentId` з JSON відповіді.
3. Очікування термінального статусу (COMPLETED або FAILED) через polling `GET /api/documents/{id}/status` кожні 5 секунд.
4. Максимум 480 спроб polling (~40 хвилин при 5-с інтервалі).
5. Якщо статус не COMPLETED після всіх спроб — VU помічається як failed.

**Конфігурація навантаження:**
- `rampConcurrentUsers(0).to(TARGET_USERS).during(RAMP_SECONDS)` — розгін.
- `constantConcurrentUsers(TARGET_USERS).during(HOLD_SECONDS)` — утримання.
- Параметри за замовчуванням: `targetUsers=1`, `rampSeconds=10`, `holdSeconds=60`, `pollIntervalSeconds=5`, `maxStatusPollAttempts=480`.
- Базова URL: `http://localhost:8080` (можна перевизначити через `-DbaseUrl`).

**Gatling Gradle плагін:** `io.gatling.gradle` version 3.16.1 (`build.gradle`, рядок 8), `gatlingVersion = 3.16.1` (рядок 21).

### 14.6. Оцінка продуктивності

Система дозволяє оцінити:
- **Пропускну здатність HTTP:** метрика `http_server_requests_seconds_count` (стандартна Micrometer/Tomcat).
- **Пропускну здатність обробки документів:** `sum(rate(document_processing_completed_total))` — документів за секунду.
- **Час обробки:** `document_processing_duration_seconds` гістограма з p50/p95/p99.
- **Навантаження на System One:** `system_one_block_duration_seconds` — час на один блок, throughput блоків/сек.
- **Черги пулів:** `app_executor_pool_queued_tasks` — стійке зростання черги є ознакою перевантаження (обидва `FixedThreadPool` мають неobмежену `LinkedBlockingQueue`).
- **Активні потоки:** `app_executor_pool_active_threads` порівнюється з `app_executor_pool_max_size`.

Гарантованої пропускної здатності (SLA) не реалізовано. Немає circuit breaker, retry або rate limiting для захисту від перевантаження.

## 15. Обмеження та невирішені питання

| # | Обмеження / питання | Підтвердження (код) | Статус |
|---|---|---|---|
| 1 | Підтримується лише `.docx`; таблиці, зображення, колонтитули, гіперпосилання не обробляються | `DocumentParserServiceImpl.parseDocument` використовує лише `XWPFDocument.getParagraphs()` / `getRuns()` | Не реалізовано |
| 2 | Хвостовий фрагмент тепер включається у останній `AggregatedBlock` | `DocumentParserServiceImpl.extractParagraphAggregatedText`, рядки 85–94 | Виправлено |
| 3 | Логіка `currentParagraph` видалена, використано індексну ітерацію | `DocumentParserService`, рядки 64–98 | Виправлено |
| 4 | Немає повторних спроб / circuit-breaker для викликів Ollama, OpenAI, Wigolo; будь-який виняток → `FAILED` без повторної спроби | `DocumentProcessingListener.handleDocument` (`catch (Exception e)` → FAILED, рядки 61–63) | Не реалізовано |
| 5 | `SystemOneThresholdValidator` робить `(Answer.Noul)` приведення без перевірки типу та розпаковує `noul` без null-перевірки | `SystemOneThresholdValidator.verifyThreshold`, рядки 25–27 | Потенційна проблема (ClassCastException / NPE → FAILED) |
| 6 | Немає Human-in-the-Loop: користувач не може підтвердити/скасувати зміни LLM | відсутність компонентів рев'ю змін | Не реалізовано |
| 7 | Немає автентифікації / авторизації | відсутність Spring Security; контролер без `@PreAuthorize` | Не реалізовано |
| 8 | Немає версійування документів / історії змін (лише `createdAt`/`updatedAt` + TTL 1 день) | `DocumentInfoEntity`, `DocumentInfo` | Не реалізовано |
| 9 | Metaдані Redis зникають через TTL 86400 с; файли у MinIO залишаються до планового очищення (можуть залишиться «осиротілими») | `DocumentInfoEntity` `@RedisHash(timeToLive = 86400)`, `MinioFilesScheduler` | Обмеження реалізації |
| 10 | Валідація завантаженого файлу відсутня (контролер не перевіряє розширення/MIME; тільки розмір ≤ 20 MB) | `DocumentController.uploadDocument` | Не реалізовано |
| 11 | Фактичний виклик веб-пошуку Wigolo моделлю не підтверджений: промпт вимагає пошук, інструменти зареєстровані, але немає тестів/логів фактичного tool-calling під час актуалізації | `OpenAiChatClientConfig` (`defaultTools`), `actualizationSystemPrompt.st` (правило 2) | Непідтверджене використання |
| 12 | Оцінки якості System Two відсутня; є лише офлайн-бенчмарк System One без assert на якість | `SystemOneBenchmarkQualityTest` (без assert на метрики) | Не реалізовано |
| 13 | Немає unit-тестів сервісів, тестів API, E2E; моків (Mockito) у проєкті немає | інвентаризація `src/test` | Не реалізовано |
| 14 | Dockerfile застосунку відсутній; лише `docker-compose.yaml` для інфраструктури | перевірка кореня репозиторію | Не реалізовано |
| 15 | CI/CD відсутній (немає `.github`) | перевірка кореня репозиторію | Не реалізовано |
| 16 | Два рівні паралелізму (документи virtual threads, моделі fixed pools) | `ExecutorServiceConfig.java` | Архитектурна особливість |
| 17 | Неobмежені черги пулів (`LinkedBlockingQueue`) | `Executors.newFixedThreadPool` у `ExecutorServiceConfig.java` | Можливе перевантаження |

Примітка: `.env` містить реальне значення `OPENAI_API_KEY`, але файл виключено з git (`.gitignore`) і не надається у документації.

## 16. Глосарій

| Термін / клас | Опис |
|---|---|
| `DocumentInfo` | Доменна метадана dokument: id, статус, fileName, contentType, createdAt, updatedAt (`document/domain/DocumentInfo.java`). |
| `DocumentInfoEntity` | Redis-сутність `@RedisHash("documentInfo")`, TTL 86400 с, `@Indexed` статус (`document/entity/DocumentInfoEntity.java`). |
| `AggregatedBlock` | Агрегований текстовий блок (~500 символів) з прапорцем `requiredActualization` та списком `ParagraphChunk` (`document/domain/AggregatedBlock.java`). |
| `ParagraphChunk` | Частка блоку: список `TextChunk` + посилання на `XWPFParagraph` (`document/domain/ParagraphChunk.java`). |
| `TextChunk` | Окремий фрагмент тексту: `originalText`, `updatedText` (заповнюється LLM), посилання на `XWPFRun` (`document/domain/TextChunk.java`). |
| `Document` | Збірний об'єкт обробки: `id`, `aggregatedBlocks[]`, живе `XWPFDocument` (`document/domain/Document.java`). |
| System One | Перший рівень AI: локальна модель через Ollama, класифікує чи потребує блок оновлення (`noul` ≥ порогу). Це класифікація, а не генеративне оновлення. |
| System Two | Другий рівень AI: OpenAI `gpt-5-mini` з веб-пошуком (MCP Wigolo), переписує застарілі фрагменти. |
| NOUL | Оцінка/ймовірність застарілості фрагмента у відповіді Ollama (`Answer.Noul.noul: Double`). |
| `BeanOutputConverter` | Механізм Spring AI для структурованого виводу LLM у типи Java (`OpenAiExecutionService`). |
| Wigolo | MCP-сервер веб-пошуку (`ghcr.io/knockoutez/wigolo`), підключається через `spring-ai-starter-mcp-client`. |
| Virtual executor | `Executors.newVirtualThreadPerTaskExecutor()` для `@Async("virtualExecutor")` конвеєра обробки (`ExecutorServiceConfig`). |
| `jtokkit O200K_BASE` | Кодування токенайзера OpenAI для підрахунку «екомілених» токенів (`EncodingConfig`). |
| MCP | Model Context Protocol — стандарт для підключення інструментів до LLM. У проєкті використовується через Spring AI MCP Client. |

---

*Документ створено на основі аналізу вихідного коду репозиторію `edu-material-actualizer`. Усі посилання на класи, методи та рядки належать поточному стану репозиторію. Секрети (ключі API, паролі) не включено. Файл `PROJECT_TECHNICAL_DOCUMENTATION.md` є ультимативним поєднанням інформації з `PROJECT_TECHNICAL_DOCUMENTATION.md` та `PROJECT_TECHNICAL_DOCUMENTATION_2.md` без повторень.*
