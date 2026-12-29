# PostgreSQL configuration and TLS testing plan

[Implementation](2026-12-28-postgresql-pr-2.1-pack-configuration-and-tls.md) ·
[Ticket](../tickets/postgresql-pr-2.1-pack-configuration-and-tls.md) ·
[Existing evidence](../research/2026-12-28-postgresql-pr-2.1-pack-configuration-and-tls.md)

## Scope and first failing check

The root builds only Decisions. Its TypeSafeSettingsTest and installed
PublicationConsumerTest cover separate settings and absent credentials for
that pack. No PostgreSQL behavior exists. Principal risks are cross-tenant
credentials, unintended startup work, invalid defaults, destination injection
and trust leaking across connections.

After adding the POM, write `PostgresqlStartupTest` first. Start Boot through
normal discovery with a valid Framework configuration, no PostgreSQL entry
and an unknown `loomspan-extensions.postgresql.typo` property. Assert a bind
failure naming the key. Without registration the context starts. Pair with a
clean startup to exclude unrelated failures. Run the focused test before wiring.

## Checks to add

Under `extensions/postgresql/src/test/java/ai/loomspan/extensions/postgresql`
mirror production packages. Use JUnit and Boot test support and synthetic data
in `src/test/resources`. Numbers below follow ticket acceptance order.

1. **PostgresqlStartupTest** (Boot integration, criteria 1, 2, 5, 7, 8).
   Check strict Framework binding remains active and one immutable policy loads
   with no entry. Assert all seven defaults from the implementation table.
   Set every override, including application above and below engine, durations,
   byte/row counts and mode subsets. Verify mutation is impossible and a new
   context sees changed settings. Parameterize zero, negatives, malformed,
   blank, overflow, empty/unsupported modes, unknown nested keys and misplaced
   connections. Each failure identifies its setting. Run with and without the
   `both-packs` profile, positively checking Decisions discovery when enabled.
   Across startup and close check no DataSource, PostgreSQL executor, pack
   workers or eager driver/trust setup. Use a test class-loading observer or
   direct construction/connection interception to detect attempts, including
   short-lived work. Do not rely solely on a final thread count.

2. **ControlledJdbcTest** (fixture unit, criteria 2, 3, 6). Exercise a test-only
   standard Driver returning distinct controlled Connection instances with
   attempt, close and outstanding counts. Repeat setup, use and teardown on
   normal and exceptional exits. Keep registration scoped and restore state.
   Record the settings handed to the double only after successful resolution.
   No new production opener, admission logic or Framework simulator.

3. **ConnectionSettingsTest** (unit, criteria 6, 8). Mock the public final
   invocation with captured maps, including equal local views, empty owner,
   matching owner, empty consumer, two consumers sharing a name, multiple
   names and a dotted exact key. Verify only skill and consumer accessors
   used. Compare retained and new host, resolved password and CA snapshots
   in alternating order under the same policy. Mutate returned properties
   and check isolation. Exercise absent, null, malformed, case-mismatched
   and blank selectors, maps and required fields, wrong types and invalid
   ports including fractional and out-of-range. Require field-specific
   terminal errors and zero attempts despite usable owner/input data.
   Skill and executor policy keys must never alter limits or authorize disable.
   Reject unknown selected fields. Check no credential values in errors.

4. **DriverSettingsTest** (pgJDBC integration without sockets, criteria 8–10).
   Parse the production URL and Properties with the resolved Driver.parseURL.
   Check effective single host, 5432 and explicit numeric/string ports,
   IPv4, DNS and IPv6, exact database, username, password and stringtype.
   Include Unicode, spaces, plus, percent escapes, slash, question mark,
   ampersand and option-like values in data. Reject host lists, embedded
   ports, userinfo, paths, raw URLs, query fragments and arbitrary driver
   keys including factory and hostname overrides. Verify no option injection.
   Cross omitted/verify-full/disable against each allowed set. Omission
   always requests verify-full. Reject prohibited selections and null, blank,
   prefer, allow, require, verify-ca and other spellings before attempts.
   Assert effective GSS encryption disabled, no weaker negotiation mode,
   chain and hostname checks on the verified path and no alternate verifier.

5. **ConnectionTrustTest** (JSSE and driver factory integration, criteria 9–10).
   Use deterministic valid CA and leaf chains for a configured Java test store,
   a private additional CA and an unrelated issuer. Isolate any custom JVM
   store in a test fork. Instantiate the selected factory through pgJDBC and
   exercise actual trust decisions using the same trust manager construction
   as the factory or local TLS handshakes. Default chain passes with and
   without added PEM. Private chain passes only with the matching CA. Repeat
   interleaved with another connection and after replacement. Unrelated chain
   fails throughout. Check JVM default trust and store unchanged. Reject
   malformed, truncated, trailing, expired, non-CA and path inputs before
   connecting. Test driver hostname policy separately from chain acceptance.

## Run and exit criteria

From repository root with Maven 3.9+, Java 21 and researched local starter,
using offline mode with cached dependencies. No server or credentials needed.

```powershell
mvn -version
mvn -B -o validate
mvn -B -o -f extensions/postgresql/pom.xml validate
mvn -B -o -f extensions/postgresql/pom.xml "-Dtest=PostgresqlStartupTest" test
mvn -B -o -f extensions/postgresql/pom.xml clean install
mvn -B -o -f extensions/postgresql/pom.xml dependency:tree "-Dscope=runtime"
mvn -B -o -f extensions/decisions/pom.xml clean install
mvn -B -o -f extensions/postgresql/pom.xml -Pboth-packs clean verify
```

- [x] Record the first failure and green rerun, test counts, skips, actual
  Java/Maven/Framework/Boot/pgJDBC versions and any deferrals per roadmap.
- [x] Inspect installed JAR entries and POM against design coordinates, package
  and Boot imports. Exclude fixtures, credentials, test libraries and Decisions
  from runtime. Confirm no supported API or bean customization surface added.
- [x] All checks above pass. Cross-check research prerequisite matrix (4)
  against resolved build. Review standalone/shared examples against tested
  keys, limits, variable references, restart and CA semantics (11).
- [x] Record PG4/PG5 handoffs and buffer controls. Preserve PG6 installed
  invocation and publication checks, PG8 real TLS, isolation, rotation and
  retrieval verification. Controlled settings cannot prove these guarantees.

## Implementation evidence

JetBrains Java 21.0.2 and Maven 3.9.6 resolved Framework 1.0.0-beta.11-SNAPSHOT
(starter SHA-256 matches the research matrix), Boot 4.2.0-RC2 and pgJDBC
42.7.14. The initial offline run lacked Central cache metadata for pgJDBC
and checker-qual. After Maven resolved those dependencies, clean startup
passed and the unknown-key assertion failed because Boot started successfully
without pack wiring. The focused rerun passed all 20 startup checks.

Both validations passed. Standalone install and both-pack verify each passed
32 checks with no skips (20 startup, 5 selection, 2 controlled JDBC,
3 driver, 2 trust). Decisions independently installed with 89 passing and
none skipped. The runtime tree excludes Decisions and test libraries.
The installed POM matches the module POM. The JAR contains only the four
production types, nested trust manager, Boot import, manifest and Maven
metadata. Only the pgJDBC reflection entry point needs public visibility.

The pack README examples match the tested fields and mode matrix. Framework
authoring guidance remains **aligned** on exact namespace selection, Public
visibility and whole-node variables. PG6 still verifies those flows through
the installed executor. PG8 owns live qualification. No local deferrals.
