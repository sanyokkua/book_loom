# Licence rule

*Why each licence in `allowed-licenses.json` is allowed. For people who add or change a dependency.*

BookLoom is MIT-licensed, so everything that reaches a user must have a permissive licence. The rule:

- **Allowed:** Apache-2.0, MIT, and the BSD family (2-clause, 3-clause, zero-clause).
- **Banned, no exceptions:** GPL, LGPL, AGPL and SSPL.
- **A few named exceptions** (below), each limited to one dependency.

`./gradlew checkLicense` enforces the rule against `allowed-licenses.json`. JSON has no comments, so the reason for
every entry is written here. **Change the two files together.** An entry in the JSON without a row here widens the rule
without explanation, which is what this page exists to prevent.

## What the check reads

Only the `runtimeClasspath` of the eight subprojects, which is everything that ships to a user. Build tools and test
libraries are not on it. The comment above `licenseReport` in the root `build.gradle.kts` explains why this scoping
matters.

## How licence names are written

POMs spell one licence many ways ("Apache 2", "The Apache Software License, Version 2.0", a bare URL). The
`LicenseBundleNormalizer` in the root build script folds those spellings onto one canonical name before the check.
The JSON uses those canonical names, for example `Apache License, Version 2.0` and `MIT License`. A name that is not
canonical matches nothing. A licence the normalizer does not know (ICU, JDOM, the public-domain entry) is matched by
its raw POM text.

## Allowed everywhere

| Entry in the JSON | Why |
|---|---|
| `Apache License, Version 2.0` | Permissive. |
| `MIT License`, `MIT No Attribution License` | Permissive. BookLoom itself is MIT. |
| `The 2-Clause BSD License`, `The 3-Clause BSD License`, `BSD Zero Clause License` | The BSD family. |

## Named exceptions

Each is limited to one dependency by a `moduleName` pattern. A blanket entry would let any future dependency with that
licence in without a look.

| Entry | Dependency | Why |
|---|---|---|
| `Eclipse Public License - v 1.0` | `ch.qos.logback:*` | A weak, file-level copyleft that puts no duty on BookLoom's own MIT code. Logback is used unmodified. It is EPL-1.0 and LGPL-2.1 dual-licensed, and BookLoom takes the EPL-1.0 option. |
| `Unicode/ICU License`, `ICU License`, `Unicode-3.0`, `Unicode License v3` | `com.ibm.icu:icu4j` | An MIT-style licence that asks only for attribution. ICU4J is used for charset detection, sentence splitting and message formatting. Several spellings are listed because the normalizer does not know this licence, so the raw POM text is matched. |
| `JDOM License`, `Similar to Apache License but with the acknowledgment clause removed` | `org.jdom:jdom2` | A permissive, BSD-style licence that asks only for attribution. JDOM2 reads and writes the XML of EPUB and FB2. The normalizer does not know it either. |
| `GNU GENERAL PUBLIC LICENSE, Version 2 + Classpath Exception` | `org.openjfx:*` | JavaFX is distributed on the same terms as the JDK. The Classpath Exception is what lets an independently licensed app link to it. Only the JavaFX runtime modules get this. |
| `PUBLIC DOMAIN` | `aopalliance:aopalliance` | Guice 7.0.0 needs it, and Guice has no variant without it. Public domain asks for nothing, so it is less strict than MIT. Any other public-domain dependency still fails. (ADR-0020) |

## Deliberately not allowed

- **LGPL-2.1.** Checkstyle and SpotBugs use it. They pass because the check never sees them: they are developer
  tools on the `checkstyle` and `spotbugs` configurations and never reach a user. Allowing the licence would also have
  let LGPL code into the shipped image.
- **EPL-2.0.** JUnit uses it. It is test-only, so it is off `runtimeClasspath` for the same reason.
- **GPL, AGPL, SSPL.** Banned, with no exception mechanism.

## Changing the rule

If a runtime dependency has a licence that is not allowed, replace the dependency. Do not add an entry. An entry is
right only when the licence is permissive and a row above records why.
