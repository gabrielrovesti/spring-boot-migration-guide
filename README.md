# Spring Boot Migration Field Guide *(working title — see "Naming" below)*

Reference and runnable demo for the two breaking-change migrations most Java/Spring
teams are navigating in 2026: **2.7 → 3.x** (javax → jakarta) and **3.5 → 4.x**
(Spring Framework 7, Jakarta EE 11, Jackson 3, modular starters).

Two things live here, deliberately kept together:

1. **[`docs/`](./docs)** — the written guides. Organized by what actually breaks the
   build vs. what breaks silently at runtime, cross-checked against primary sources
   (the official `spring-projects/spring-boot` wiki, `docs.spring.io`) rather than
   just aggregated from blog posts — one widely-shared post claims Spring Boot 4
   requires Java 21, which is false, and this reference corrects that inline.
2. **[`app/`](./app)** — a small Spring Boot REST service (JPA entity, repository,
   controller, security config) that actually **is** the migration, not just a
   description of it. The same codebase, evolved across three git tags:

   | Tag | Spring Boot | What changed to get here |
   |---|---|---|
   | `2.7-baseline` | 2.7.18 | Starting point: javax namespace, `authorizeRequests()`/`antMatchers()` |
   | `3.5-bridge` | 3.5.16 | jakarta namespace, `authorizeHttpRequests()`/`requestMatchers()` |
   | `4.1-target` | 4.1.0 | Modular starter (`spring-boot-starter-webmvc`) |

   `git diff 2.7-baseline..3.5-bridge -- app` shows the real diff for the first hop;
   `git diff 3.5-bridge..4.1-target -- app` shows the second. That's the point — it's
   easier to trust a diff you can run yourself than a code block in a guide.

## Verification status — read this before trusting the code

This repository was assembled without direct access to Maven Central, so **the `app/`
code has not been compiled locally**. It's written conservatively, sticking to
long-stable Spring MVC / Spring Data / Spring Security APIs rather than anything from
the newest, least-documented corners of Boot 4.x (Jackson 3 custom serializers,
per-slice test starters), specifically to minimize the chance of an unverified error.

The `.github/workflows/build.yml` CI is the actual verification mechanism: it builds
`main` on every push, and separately re-checks out and rebuilds **all three tags** on
every push plus a monthly schedule (to catch upstream artifact drift independent of
any change here). Treat the first green CI run after this is pushed as the real
"does this work" answer, and treat this note as a flag to review the diff closely
before merging anything — not as a disclaimer to wave away.

One specific area flagged as uncertain in code comments: the exact naming of Spring
Boot 4.x's per-technology test starters (e.g. whether it's
`spring-boot-starter-webmvc-test` or something else) is based on a secondary source,
not the official BOM. `app/pom.xml` at the `4.1-target` tag keeps the general
`spring-boot-starter-test` rather than guessing at a specific name — worth tightening
once you've confirmed it against the live 4.1.0 BOM.

## Naming

This README and the repo folder are using a placeholder title. Options worth
considering, to finalize together:

- `spring-boot-migration-guide` — plain, searchable, does what it says
- `spring-boot-field-guide` — signals "practitioner notes," not "official docs mirror"
- `jakarta-and-beyond` — cute, less discoverable in search
- Something under your existing naming convention if you want it to sit alongside
  `UniPD-Swiss-Knife-Notes-Slides` as a personal-brand series

Plain and searchable (first option) is probably the better bet if the goal is for
strangers to find it via search rather than just people who already know you.

## License

MIT — see `LICENSE`.
