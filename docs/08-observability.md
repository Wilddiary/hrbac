# 08 — Observability

Wild Diary HRBAC exposes three observability surfaces: metrics, audit,
and structured logging. Each is pluggable and disabled by default except
where a backend is auto-detected.

## Metrics

### SPI

```java
public interface HrbacMetrics {
  void recordCacheHit();
  void recordCacheMiss();
  void recordResolution(long nanos);
}
```

The default engine calls these on every check. The no-op
implementation (`NoopHrbacMetrics.INSTANCE`) is used when no metrics bean
is registered, so there is zero overhead when metrics are disabled.

### Micrometer integration

The Spring Boot starter auto-registers `MicrometerHrbacMetrics` when a
`MeterRegistry` is on the classpath and `hrbac.metrics-enabled=true`
(the default). Set `hrbac.metrics-enabled=false` to disable.

### Exposed meters

| Meter name | Type | Tags | Description |
|---|---|---|---|
| `hrbac.authz.permission_cache.hit` | Counter | none | Effective-permission cache hits |
| `hrbac.authz.permission_cache.miss` | Counter | none | Effective-permission cache misses |
| `hrbac.authz.permission_resolution` | Timer | none | Wall-clock time to resolve effective permissions (cache hit or miss) |
| `hrbac.authz.denied` | Counter | `status`, `reason` | Authorization denials (only recorded when you call `recordDenied`) |

### Useful dashboards

- **Cache hit ratio**: `hit / (hit + miss)`. Target > 90% in steady
  state. A drop below 50% suggests cache thrashing or overly aggressive
  invalidation.
- **Resolution latency p99**: from the `permission_resolution` timer.
  Should be sub-millisecond on a warm cache. Spikes indicate resolver
  pressure (e.g., a slow recursive CTE).
- **Denial rate by reason**: from `hrbac.authz.denied`. A sudden
  increase in `reason=PermissionDeniedException` may indicate a
  misconfigured role or a probing attack.

### Custom metrics implementation

If you are not on Spring Boot or want a different metrics backend
(e.g., Dropwizard Metrics), implement `HrbacMetrics` directly:

```java
public final class DropwizardHrbacMetrics implements HrbacMetrics {

  private final Meter hitMeter;
  private final Meter missMeter;
  private final Timer resolutionTimer;

  public DropwizardHrbacMetrics(MetricRegistry registry) {
    this.hitMeter = registry.meter("hrbac.authz.permission_cache.hit");
    this.missMeter = registry.meter("hrbac.authz.permission_cache.miss");
    this.resolutionTimer = registry.timer("hrbac.authz.permission_resolution");
  }

  @Override public void recordCacheHit()  { hitMeter.mark(); }
  @Override public void recordCacheMiss() { missMeter.mark(); }
  @Override public void recordResolution(long nanos) {
    resolutionTimer.update(nanos, TimeUnit.NANOSECONDS);
  }
}
```

Pass it to the engine constructor (or register it as a bean in Spring
Boot to override the auto-configured one).

## Audit

### SPI

```java
public interface AuthorizationAuditSink {
  void record(AuthorizationDecision decision);
}
```

`AuthorizationDecision` is a record:

```java
public record AuthorizationDecision(
    Object principalId,
    String permission,
    Optional<Object> scopeId,
    boolean granted) {}
```

The default engine calls `auditSink.record(...)` on every check,
whether granted or denied.

### When to enable

Enable audit when you need:

- **Compliance evidence** (SOC 2, ISO 27001, HIPAA). Every access
  decision is recorded with principal, permission, scope, and outcome.
- **Security investigation.** After an incident, you can reconstruct
  who tried to access what.
- **Anomaly detection.** Feed the audit stream into your SIEM and alert
  on unusual denial patterns.

### Implementation patterns

#### Synchronous append to a local file

Simplest, but blocks the request thread on disk I/O. Suitable for
low-traffic apps.

```java
public final class FileAuditSink implements AuthorizationAuditSink {

  private final Path path;

  public FileAuditSink(Path path) { this.path = path; }

  @Override
  public void record(AuthorizationDecision d) {
    String line = String.format("%s|%s|%s|%s%n",
        Instant.now(),
        d.principalId(),
        d.permission(),
        d.granted() ? "ALLOW" : "DENY");
    try {
      Files.writeString(path, line, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    } catch (IOException e) {
      // log and continue; do not throw
    }
  }
}
```

#### Asynchronous batched append (recommended)

Buffer decisions in memory and flush in batches on a background thread.
Never block the request thread on audit I/O.

```java
public final class AsyncAuditSink implements AuthorizationAuditSink {

  private final BlockingQueue<AuthorizationDecision> queue = new LinkedBlockingQueue<>(10_000);
  private final AuditWriter writer;

  public AsyncAuditSink(AuditWriter writer) {
    this.writer = writer;
    Thread.ofVirtual().start(this::drain);
  }

  @Override
  public void record(AuthorizationDecision d) {
    if (!queue.offer(d)) {
      // queue full; drop or log a warning
    }
  }

  private void drain() {
    List<AuthorizationDecision> batch = new ArrayList<>(100);
    while (!Thread.currentThread().isInterrupted()) {
      try {
        batch.add(queue.take());
        queue.drainTo(batch, 99);
        writer.writeBatch(batch);
        batch.clear();
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    }
  }
}
```

#### Sampling

If you only need to audit denials, filter inside your sink:

```java
@Override
public void record(AuthorizationDecision d) {
  if (d.granted()) return;
  // ... write denial
}
```

### What to include in audit entries

At minimum: `principalId`, `permission`, `scopeId`, `granted`, and a
timestamp. For richer audit, add the request correlation id, source
IP, and HTTP method/path (for web apps). The library's
`AuthorizationDecision` does not carry request context; capture that in
your sink via `RequestContextHolder` (Spring) or a thread-local.

### What NOT to include

Never log secrets, tokens, passwords, or PII beyond the principal id.
The library does not log any of these; your sink should not either.

## Structured logging

The library uses `java.util.logging` indirectly through SLF4J where
Spring Boot is present. To get structured logs, configure your logging
backend (Logback, Log4j2) with a JSON encoder. The library does not
emit any logs itself by default; logs you see are from your application
code calling the engine.

A recommended log format for authorization events:

```json
{
  "timestamp": "2026-08-11T10:51:00Z",
  "level": "INFO",
  "logger": "com.example.myapp.DocumentController",
  "message": "authorization decision",
  "principalId": "alice-uuid",
  "permission": "document:write",
  "scopeId": "tenant-123",
  "granted": true,
  "durationMs": 0.3
}
```

## Health checks

The library does not expose health indicators. For Spring Boot Actuator,
add your own `HealthIndicator` that verifies the `PermissionResolver`
is callable:

```java
@Component
public class HrbacHealthIndicator implements HealthIndicator {

  private final PermissionResolver resolver;

  public HrbacHealthIndicator(PermissionResolver resolver) {
    this.resolver = resolver;
  }

  @Override
  public Health health() {
    try {
      resolver.effectivePermissions(() -> "healthcheck");
      return Health.up().build();
    } catch (Exception e) {
      return Health.down(e).build();
    }
  }
}
```

This will show up at `/actuator/health/hrbac`.
