# xcout-agent

Spring Boot starter that automatically discovers a microservice's topology and reports it to [xcout-server](https://github.com/vinaykhanchi712/xcout-server).

Drop it in. It scans on startup and re-publishes periodically — no code changes to your service required.

## What it discovers

| Category | How |
|---|---|
| REST endpoints | `@RequestMapping` / `@GetMapping` etc. |
| Feign HTTP clients | `@FeignClient(name = "...")` |
| RestTemplate / WebClient calls | Static `final String` field reflection on beans holding an HTTP client |
| Runtime HTTP calls (opt-in) | `ClientHttpRequestInterceptor` + `ExchangeFilterFunction` injection |
| Kafka producer topics | `KafkaTemplate.send(topic, ...)` |
| Kafka consumer topics | `@KafkaListener(topics = "...")` |
| Database tables | JPA `@Entity` → `@Table(name = "...")` |
| Service documentation | `xcout-docs.md` placed in the classpath root |

## Installation

**Maven (via JitPack):**

```xml
<repositories>
  <repository>
    <id>jitpack.io</id>
    <url>https://jitpack.io</url>
  </repository>
</repositories>

<dependency>
  <groupId>com.github.vinaykhanchi712</groupId>
  <artifactId>xcout-agent</artifactId>
  <version>main-SNAPSHOT</version>
</dependency>
```

## Configuration

```yaml
xcout:
  agent:
    server-url: http://your-xcout-server:8080   # required
    org-id: your-org                            # required — scopes data per organisation
    api-key: xcout_your-api-key                 # required — generated on xcout-server

    # Optional
    service-name: order-service                 # defaults to spring.application.name
    service-version: 1.0.0
    republish-interval-seconds: 300             # 0 = publish once on startup only

    # Tier 2: scan RestTemplate/WebClient beans for static path constants
    static-path-patterns:
      - /api/
      - /internal/

    # Tier 3: intercept live HTTP calls (wraps RestTemplate and WebClient beans)
    capture-runtime-calls: false
```

## Outbound call detection tiers

**Tier 1 — Feign (automatic)**  
`@FeignClient(name = "payment-service")` is resolved directly from Spring beans at startup.

**Tier 2 — Static reflection** (`static-path-patterns` configured)  
Beans that hold a `RestTemplate` or `WebClient` field are inspected for `static final String` constants whose values start with one of your configured prefixes. Useful for services that hardcode URL paths as constants.

**Tier 3 — Runtime interception** (`capture-runtime-calls: true`)  
A `ClientHttpRequestInterceptor` (RestTemplate) and `ExchangeFilterFunction` (WebClient) are injected transparently. Every live HTTP call's base URL is recorded and included in the next publish cycle.

## Configuration reference

| Property | Default | Description |
|---|---|---|
| `xcout.agent.server-url` | _(required)_ | Base URL of xcout-server |
| `xcout.agent.org-id` | _(required)_ | Organisation identifier |
| `xcout.agent.api-key` | _(required)_ | Auth token from xcout-server |
| `xcout.agent.service-name` | `spring.application.name` | Logical name in the graph |
| `xcout.agent.service-version` | `unknown` | Version label on the node |
| `xcout.agent.republish-interval-seconds` | `300` | Re-publish interval in seconds |
| `xcout.agent.static-path-patterns` | `["/"]` | Prefixes for Tier 2 constant scanning |
| `xcout.agent.capture-runtime-calls` | `false` | Enable Tier 3 live interception |

## Service documentation

Place a file named `xcout-docs.md` in your service's `src/main/resources/`. Its contents are included in the service node in the graph and surfaced on the dashboard.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md). PRs welcome.

## License

Apache 2.0 — see [LICENSE](LICENSE).
