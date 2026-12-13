# Instructions for AI agents

This repository builds a Maven plugin that checks radial encapsulation (a class depends only on classes of its own
package or of a parent package), published to Maven Central. Read [`README.md`](README.md) first: it describes the
rule, the configuration, the build and the release.

## 0. Language

All repository content is English: code, comments, Javadoc, documentation, commit messages, pull requests, issues,
test data and messages. A request in another language is translated before anything is written.

## 1. Layout

| Path | What it is |
|---|---|
| `src/main/java/com/mobilepetroleum/radialencapsulation/` | the plugin: the goal `radial-encapsulation`, the class file reader, the dependency graph |
| `src/test/java/` | JUnit tests; they compile their fixtures with the running JDK |
| `pom.xml` | the build; the plugin runs on JDK 17 or later (`maven.compiler.release` 17) |
| `.github/workflows/build.yml` | build on JDK 17, 21 and 25, Sonar analysis, deployment on `main` and on a tag `v<version>` |

## 2. Prohibitions

- Do not change the Maven coordinates, the goal name or a configuration parameter (`basePackage`, `excludes`,
  `includeTestSources`, `maxViolations`, `skip`) without updating `README.md`, the tests and the version:
  `b3dgs-parent` configures the plugin for LionEngine.
- No API later than Java 17 in main code, and no new dependency without a reason in the pull request.
- Never commit secrets or signing keys, and never skip a test to make a build pass.

## 3. Rules for the code

- The class file reader must accept every class file version and constant pool entry up to the latest JDK the
  workflow builds with: a new JDK in the matrix comes with a test on a class it compiles.
- Complete Javadoc on public types and members; a behavior change comes with a unit test.

## 4. Versions

- Semantic versioning. A `-SNAPSHOT` version is deployed on every push to `main`; a release is deployed when the
  tag `v<version>` matching `pom.xml` is pushed: only when the owner asks for it.

## 5. Checks before a commit

Run, and report each command with its result:

| Goal | Command |
|---|---|
| Build and tests | `mvn -B verify` |

## 6. Commits and pull requests

- [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/): `type(scope): description`, English,
  imperative. Types: `feat`, `fix`, `build`, `ci`, `docs`, `test`, `refactor`, `chore`. An incompatible change adds
  `!` and a `BREAKING CHANGE:` footer.
- One reviewable change per pull request. Pull requests target `main`.
- Merge: once every check of the pull request is green on its head commit, with no conflict and no review comment
  left open, squash-merge it without asking (owner decision of 2026-12-13), then check the run of `main` for the
  merge commit. Never merge with a red check, and never a pull request you did not open unless asked.

## 7. End of task

Report: the changes, the files added or changed, the commands run and their results, the known limitations, and
the questions left open. Never claim a check was run if it was not.
