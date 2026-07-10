# Spring Boot 2.7 → 3.x Migration Reference

Official source: [Spring Boot 3.0 Migration Guide (wiki)](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-3.0-Migration-Guide)

## What this migration actually is

One structural change (javax → jakarta) that touches almost every file, plus a cluster
of smaller breaking changes around Spring Security, Actuator, and configuration
properties. Unlike 3→4, there's no way to phase in the namespace change gradually —
you can't mix `javax.*` and `jakarta.*` EE APIs in the same classpath, so it's a
stop-the-world rename.

## Prerequisites before you touch the version number

1. **Get to Spring Boot 2.7.x first.** It's the last 2.x minor and specifically ships
   deprecation warnings for everything removed in 3.0 — treat every warning as a
   pre-migration to-do item.
2. **Upgrade the JDK to 17.** Spring Boot 3.0 requires Java 17 as a hard minimum
   (compile-time and runtime). Do this as a separate step, before bumping Spring Boot,
   so JDK issues and Spring Boot issues don't get tangled in the same debugging session.
3. **Clean test coverage.** The namespace rename touches persistence, servlet, and
   validation code paths uniformly — without tests you're finding breakage in
   production.

## Tier 1 — won't compile without this

### The javax → jakarta rename

Every import that belongs to a **Jakarta EE specification** (not core JDK) changes
namespace. This is the one everyone knows about, and it's also the one people get subtly
wrong: not every `javax.*` import changes.

| Changes (Jakarta EE) | Does NOT change (core JDK) |
|---|---|
| `javax.persistence.*` → `jakarta.persistence.*` | `javax.sql.*` |
| `javax.servlet.*` → `jakarta.servlet.*` | `javax.crypto.*` |
| `javax.validation.*` → `jakarta.validation.*` | `javax.swing.*` |
| `javax.annotation.*` (JSR-250 subset) → `jakarta.annotation.*` | `javax.net.*` |

Automate it — don't hand-edit thousands of import lines:

```bash
# Quick sed pass for the common Jakarta namespaces (review the diff before committing)
find src -name "*.java" -exec sed -i \
  's/import javax\.persistence\./import jakarta.persistence./g;
   s/import javax\.servlet\./import jakarta.servlet./g;
   s/import javax\.validation\./import jakarta.validation./g;
   s/import javax\.annotation\./import jakarta.annotation./g' {} \;
```

For anything beyond a trivial codebase, prefer the **OpenRewrite** `UpgradeSpringBoot_3_0`
recipe or IntelliJ's "Migrate to Jakarta EE 9" refactoring over a hand-rolled script —
both understand the JDK-vs-EE distinction above and won't mis-rewrite `javax.sql`.

### Dependency coordinates, not just imports

Namespace changes also apply to Maven/Gradle coordinates, not only Java imports:

```xml
<!-- Before -->
<dependency>
  <groupId>javax.servlet</groupId>
  <artifactId>javax.servlet-api</artifactId>
</dependency>

<!-- After -->
<dependency>
  <groupId>jakarta.servlet</groupId>
  <artifactId>jakarta.servlet-api</artifactId>
  <version>6.0.0</version>
</dependency>
```

If you manage Hibernate directly (excluded from the starter), bump it to a 6.x
`org.hibernate.orm` coordinate — the group ID itself changed:

```xml
<dependency>
  <groupId>org.hibernate.orm</groupId>
  <artifactId>hibernate-core</artifactId>
  <version>6.1.4.Final</version>
</dependency>
```

### Third-party libraries with no Jakarta-compatible release

Some libraries never shipped a Jakarta-compatible version and need replacing outright,
not just recompiling:

- **Springfox** (Swagger 2 for Spring) — abandoned; migrate to **SpringDoc** (OpenAPI 3).
- **Apache Solr's Jetty-based `Http2SolrClient`** — incompatible with Jetty 11; Boot 3
  dropped Solr support entirely.
- **Apache Johnzon** dependency management removed in favor of Eclipse Yasson (a
  Jakarta EE 10-compatible Johnzon exists, but you pin the version yourself now).

Run `mvn dependency:tree` / `gradle dependencies` before you start and flag every
library still on `javax.*` — a library with no Jakarta release is the single biggest
time sink in this migration, more than your own code.

## Tier 2 — compiles, breaks at runtime or in tests

### Spring Security 6 configuration model

Do this in two steps, not one: upgrade to **Spring Security 5.8 on Boot 2.7 first**,
then move to Security 6 + Boot 3 together. Jumping straight from an old Security 5.x
config to 6 compounds two unrelated migrations into one debugging session.

- `WebSecurityConfigurerAdapter` is gone — component-based `SecurityFilterChain` beans
  are now the only pattern.
- `authorizeRequests()` still compiles in 3.x (deprecated, not removed until 4.0) — but
  migrate to `authorizeHttpRequests()` now rather than carrying the deprecation forward.
- SAML2 relying-party properties moved from
  `spring.security.saml2.relyingparty.registration.{id}.identity-provider` to
  `...asserting-party`.

### Circular bean references now fail by default

Boot 3 enables circular-dependency detection by default. An application that happened
to work with a circular bean graph on 2.x will fail to start on 3.x with no code change
of your own. Fix the cycle (introduce an interface or `@Lazy` injection); only use the
escape hatch as a temporary measure while you do:

```yaml
spring:
  main:
    allow-circular-references: true # temporary — fix the actual cycle
```

### Deprecated configuration properties removed

Run on 2.7.x first and watch for `DeprecatedPropertiesDetector` warnings at startup —
they list exactly which properties you need to rename. Common ones:

| Removed in 3.0 | Replacement |
|---|---|
| `spring.redis.*` | `spring.data.redis.*` |
| `spring.datasource.initialization-mode` | `spring.sql.init.mode` |
| `logging.file` | `logging.file.name` |

Add the properties migrator as a **runtime-scoped, temporary** dependency — it reports
deprecated keys at startup and migrates them transparently so you're not debugging blind:

```xml
<dependency>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-properties-migrator</artifactId>
  <scope>runtime</scope>
</dependency>
```
Remove it once the startup log is clean — it's a diagnostic tool, not a permanent
dependency (same pattern applies in the 3→4 guide).

### Trailing-slash URL matching removed

`/api/users` and `/api/users/` are no longer treated as equivalent routes by default.
If your API or your tests rely on trailing-slash tolerance, either update the tests or
re-add the behavior explicitly — see the
[Baeldung note on this specific change](https://www.baeldung.com/spring-boot-3-url-matching)
for the exact configuration.

### Spring Batch: `@EnableBatchProcessing` auto-configuration changes

If you were relying on `@EnableBatchProcessing` to trigger Boot's auto-configuration,
review the Batch section of the official migration guide — the interaction between the
annotation and auto-configuration changed in ways that are easy to miss in a quick skim.

## Checklist

- [ ] On Spring Boot 2.7.x with a clean build (no deprecation warnings)
- [ ] JDK upgraded to 17, CI/build images updated
- [ ] `mvn dependency:tree` reviewed; every `javax.*`-only library flagged and replaced
      or confirmed Jakarta-compatible
- [ ] Namespace migration run via OpenRewrite/IDE refactor, diff reviewed (not blind sed)
- [ ] Spring Security config ported to `SecurityFilterChain` + `authorizeHttpRequests()`
- [ ] `spring-boot-properties-migrator` added, startup log clean, then removed
- [ ] Circular bean references fixed (not just flagged with `allow-circular-references`)
- [ ] Full test suite green, with specific attention to URL-matching assumptions
