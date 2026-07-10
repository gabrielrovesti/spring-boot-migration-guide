# Spring Boot 3.5 → 4.x Migration Reference

Official source: [Spring Boot 4.0 Migration Guide (wiki)](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.0-Migration-Guide)

## What this migration actually is

Not a repeat of the javax → jakarta shock — there's no namespace rename that touches
every file. Instead it's a **platform-wide baseline bump**: Spring Framework 7,
Jakarta EE 11, Jackson 3, Hibernate 7, Spring Security 7, all landing in the same
release. The blast radius comes from breadth, not depth: a cataloged count from
Steve Poole's independent Spring Boot 4.0 migration guide puts it at **115 distinct
breaking changes**, of which **42 stop compilation outright** and the rest surface at
runtime or in tests. Treat it as a platform migration, not a version bump.

> **Correction to a widely-shared claim:** several migration blog posts state Spring
> Boot 4 requires **Java 21**. It doesn't. `docs.spring.io`'s System Requirements page
> and the official GitHub wiki both confirm the baseline is **Java 17**, same as 3.x —
> Java 21/25 are recommended for the performance and virtual-thread benefits, not
> required. Don't schedule an unnecessary JDK migration on top of this one.

## Prerequisites before you touch the version number

1. **Get to Spring Boot 3.5.x first.** It exists specifically as the bridge release —
   everything removed in 4.0 is deprecated (with compiler warnings) in 3.5. Build clean
   on 3.5 before moving further.
2. **If you use Undertow, migrate off it now, on 3.5.** Boot 4 requires a Servlet 6.1
   baseline, which Undertow doesn't implement — support is fully removed, not
   deprecated. Switch to Tomcat (default) or Jetty before bumping the version, or your
   build fails immediately on 4.0 with no bridge/compat path.
3. **Java 17 is enough to start; Java 21+ is where the wins are.** Hibernate 7 is
   designed to work well with virtual threads (`ReentrantLock` internally instead of
   `synchronized`), so if you're already planning a JDK bump, doing it alongside this
   migration is efficient — just don't treat it as mandatory.

## Tier 1 — won't compile without this

### Modular auto-configuration replaces the monolithic jar

This is the single biggest structural change. `spring-boot-autoconfigure` used to be one
jar covering every supported technology; it's now split into focused modules with
their own starters.

```xml
<!-- Boot 3.x — one starter pulled in a lot -->
<dependency>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-starter-web</artifactId>
</dependency>

<!-- Boot 4.x — explicit, more granular starters -->
<dependency>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-starter-webmvc</artifactId>
</dependency>
<dependency>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-starter-data-jpa</artifactId>
</dependency>
```

Several starters were also renamed for consistency with their module (e.g. OAuth2
client → `spring-boot-starter-security-oauth2-client`); the old names still resolve but
are deprecated and slated for removal.

**Migration bridge:** add `spring-boot-starter-classic` (and
`spring-boot-starter-test-classic` for tests) to get a classpath equivalent to 3.x —
all auto-configuration available, transitive dependencies excluded. Use it to get
compiling and passing tests first, then progressively replace it with the specific
starters your application actually needs. The classic starters are explicitly a
transitional aid, not a permanent target — expect them to be removed in a future
release.

```bash
# Symptom of missing a modular starter: a bean you depended on silently isn't created.
# Check startup logs for missing auto-configuration classes, then add the matching starter.
```

### Undertow removed entirely

No compatibility shim. If `spring-boot-starter-undertow` is anywhere in your dependency
tree, the build fails on 4.0. This has to be resolved on 3.5, before the version bump
(see prerequisites above).

### `authorizeRequests()` fully removed

Deprecated-but-compiling in 3.x, gone in 4.0:

```java
// Boot 3.x — deprecated, compiled anyway
http.authorizeRequests()
    .requestMatchers("/api/**").authenticated()
    .anyRequest().permitAll();

// Boot 4.x — the only supported form
http.authorizeHttpRequests(auth -> auth
    .requestMatchers("/api/**").authenticated()
    .anyRequest().permitAll());
```

### Jackson 3

Jackson's group ID and several core packages move from `com.fasterxml.jackson` to
`tools.jackson` (with some exceptions retained under the old group for compatibility).
This is one of the largest single contributors to the 115-change count — budget real
time for it, especially if you have custom `Module`, `Serializer`, or `Deserializer`
implementations that reach into Jackson internals rather than the public API.

Configuration property structure also changed to reflect Jackson 3's read/write split:

```yaml
# Boot 3.x
spring:
  jackson:
    generator:
      auto-close-target: true
    parser:
      allow-comments: true

# Boot 4.x
spring:
  jackson:
    json:
      write:
        auto-close-target: true
      read:
        allow-comments: true
```

### Removed deprecated APIs (the ~36-class cleanup)

Anything deprecated across the 2.x/3.x lines is gone. If your 3.5.x build has zero
deprecation warnings, you're already through most of this tier. If not, fix every
warning on 3.5 before bumping — don't discover them as compile errors on 4.0. Notable
removals:

| Removed | Replacement |
|---|---|
| `HttpMessageConverters` | `ClientHttpMessageConvertersCustomizer` / `ServerHttpMessageConvertersCustomizer` |
| Elasticsearch low-level `RestClient` | `Rest5Client` (and `Rest5ClientBuilderCustomizer`) |
| `PropertyMapper.alwaysApplyingWhenNonNull()` | `.always()` |
| `spring.freemarker.enabled`, `spring.groovy.template.enabled` | removed, no replacement |
| Embedded launch scripts (fully-executable jars) | `java -jar`, or your build tool's application plugin |

## Tier 2 — compiles, breaks at runtime or in tests

### CSRF now enabled by default for API endpoints

Spring Security 7's most commonly-cited migration pitfall. CSRF protection previously
applied only to form-based applications; it now applies to API endpoints too. Tests
that `POST` to REST endpoints without a CSRF token will start failing with 403s — this
is consistently reported as the single most common source of post-upgrade test
failures. Either add CSRF tokens to your tests, or explicitly scope CSRF off for
stateless API routes:

```java
@Bean
SecurityFilterChain apiFilterChain(HttpSecurity http) throws Exception {
    http
        .securityMatcher("/api/**")
        .csrf(csrf -> csrf.disable())
        .authorizeHttpRequests(auth -> auth.anyRequest().authenticated());
    return http.build();
}
```

### JSpecify null-safety annotations

Spring Framework 7 replaces its own `@Nullable`/`@NonNull` with standardized JSpecify
annotations (`org.jspecify.annotations.*`), which use `ElementType.TYPE_USE` — they can
annotate generics and array element types, which Spring's own annotations couldn't.
Mostly affects:
- Code that imported `org.springframework.lang.Nullable` directly — switch to
  `org.jspecify.annotations.Nullable`.
- Kotlin projects with strict null-checking enabled — JSpecify metadata now flows
  through to Kotlin's type system, which can surface previously-invisible nullability
  mismatches as compile errors, not just warnings.

### Hibernate 7 SQL generation changes

Hibernate 7's Semantic Query Model (SQM) can generate different (not necessarily worse)
SQL than Hibernate 6 for the same JPQL/Criteria query. This is usually transparent, but
breaks two specific patterns:
- Tests asserting on exact SQL strings.
- Database indexes tuned around a specific query shape that Hibernate 6 used to
  generate.

Spring Data's derived query methods also changed under the hood — 4.x generates them as
JPQL strings rather than via the Criteria API, and processes repository queries at
build time by default (better startup and GraalVM native-image compatibility, but a
behavior change if you were relying on runtime reflection-based query generation for
dynamic scenarios).

### DevTools live reload off by default

```yaml
spring:
  devtools:
    livereload:
      enabled: true
```

### Spring Batch runs in-memory by default

No longer requires a database for job metadata out of the box. Convenient for
development, but if you need persistent job state — which most production batch
workloads do — configure a datasource explicitly rather than discovering the in-memory
default in production.

## Step-by-step sequence

1. Stabilize on Spring Boot 3.5.x, zero deprecation warnings.
2. Migrate off Undertow if applicable (still on 3.5).
3. Bump JDK if you're doing it (optional — Java 17 remains sufficient).
4. Bump the parent/BOM version to the target 4.x release.
5. Add `spring-boot-properties-migrator` (runtime scope) to catch configuration
   renames at startup.
6. Compile, don't run yet. Work through errors by category: modular starters missing →
   security DSL → Jackson import paths → removed deprecated APIs.
7. Run the test suite. Expect CSRF-related 403s first; then Hibernate SQL-shape
   assertions; then JSpecify-triggered nullability issues if using Kotlin.
8. Remove the properties migrator once the startup log is clean.
9. Progressively replace `spring-boot-starter-classic` with the specific modular
   starters your application uses — don't leave it as the permanent end state.

## Checklist

- [ ] On Spring Boot 3.5.x, clean build, no deprecation warnings
- [ ] Undertow removed/replaced (done on 3.5, before the version bump)
- [ ] `spring-boot-starter-classic` used as a bridge, with a plan to replace it with
      specific starters
- [ ] `authorizeRequests()` replaced with `authorizeHttpRequests()`
- [ ] CSRF behavior reviewed for every API-only security filter chain
- [ ] Jackson custom modules/serializers audited against the `tools.jackson` package
      move
- [ ] JSpecify nullability reviewed, especially in Kotlin modules
- [ ] Hibernate-generated-SQL assumptions in tests re-verified, not just re-passed
- [ ] `spring-boot-properties-migrator` added, log reviewed, then removed
- [ ] OpenRewrite `UpgradeSpringBoot_4_0` run on a branch, diff reviewed line-by-line
      before merging
