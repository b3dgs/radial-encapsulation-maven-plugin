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
| `pom.xml` | the build; the plugin runs on JDK 21 or later (`maven.compiler.release` 21) |
| `.github/workflows/build.yml` | build on JDK 21 and 25, Sonar analysis, deployment on `main` and on a tag `v<version>` |
| `.github/workflows/merge-agent-pr.yml` | the merge of the pull requests of the agents (section 6) |

## 2. Prohibitions

- Do not change the Maven coordinates, the goal name or a configuration parameter (`basePackage`, `excludes`,
  `includeTestSources`, `maxViolations`, `skip`) without updating `README.md`, the tests and the version:
  `b3dgs-parent` configures the plugin for LionEngine.
- No API later than Java 21 in main code, and no new dependency without a reason in the pull request.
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

The convention of lionengine: commit messages and pull request titles follow [Conventional Commits
1.0.0](https://www.conventionalcommits.org/en/v1.0.0/), `<type>(<scope>): <description>`. A pull request is
squash-merged, so its title becomes the commit message of the default branch.

- Type: `feat`, `fix`, `docs`, `test`, `refactor`, `perf`, `build` (Maven, dependencies), `ci` (workflows), `chore`
  (anything else that changes no behavior) or `revert` (the body names the commit).
- Scope, optional: `rule`, `reader`, `deps`, `release` or `agents`; none for several.
- Description: English, imperative, lower case first letter, no final period, 72 characters at most for the whole
  line.
- An incompatible change (coordinates, goal, parameters) takes `!` before the colon and a footer `BREAKING CHANGE:
  <what changes and how to migrate>`.
- One commit, one type, signed. Never mix a functional change and a mass reformatting.
- One branch from `origin/main` and one pull request into `main` of this repository, never into the project it was
  forked from; one reviewable change.
- Merge: [merge-agent-pr.yml](.github/workflows/merge-agent-pr.yml) squash-merges the pull request of an agent by
  itself once `Build` passed and no other check is red (never one of someone else, of a fork or a draft), then starts
  the workflows of `main`, since a push of the workflow token starts none: that build deploys the snapshot. So open a
  pull request ready for review only when it may land, and as a draft while it must wait or a review comment is left
  open.
- See it merged, then check the `Build` run of `main` for the merge commit. When the workflow could not merge although
  every check is green (a draft made ready after its checks), squash-merge it without asking. Never merge with a red
  check, and never a pull request you did not open unless asked.

## 7. End of task

Report: the changes, the files added or changed, the commands run and their results, the known limitations, and
the questions left open. Never claim a check was run if it was not.

## 8. Working method

- Read the files a task concerns before proposing a change, and implement only the requested scope. Search before
  reading, never read a whole log: send it to a file and look for the failing lines.
- Do not invent a behavior, a public API or a dependency. Ask when a point is undefined; when nobody can answer, take
  the choice that is easy to undo and state it in the report.
- A defect fix comes with the test that failed before it.
- A build that compiles is not a proof that it works. Never use a skip flag to make a change pass.
- A document states the present, without a date or an account of what was done: git keeps the history. Documents that
  disagree, with each other or with a tested behavior, are a defect: fix it in the same pull request or report it.
- When branches of several sessions target `main` at once, they land one at a time: a finished branch says that it is
  ready, names the shared files it touches and holds its pull request until the coordinator (the owner, or the session
  that started the others) gives it the turn. It then merges `main` in once, runs the checks once, lands and says so.
  A job without a runner does not hold the queue: another branch goes first.
