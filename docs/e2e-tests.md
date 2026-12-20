# End-to-end tests

The e2e suite drives the **real plugin** through real containers with
[Testcontainers](https://testcontainers.com). A stack is a TeamCity server (booted from a prepared
data directory with the built plugin pre-installed), a TeamCity agent, an **unlicensed** Octopus
Deploy, and its MSSQL database. The suite has two shared stacks (see `SharedStack`): most tests use
one on TeamCity `2025.03.3`, and the JetBrains OIDC plugin tests use one on TeamCity `2025.11.1`
(see [JetBrains OIDC plugin stack](#jetbrains-oidc-plugin-stack)). Each stack starts on first use,
**once** for the whole suite, and is reaped at JVM exit. Each test provisions its own Octopus
project via the `OctopusProvisioner` DSL, creates a TeamCity project/build with the relevant
Octopus step over the REST client (`TeamCityRest`), triggers the build, and asserts on what appears
in Octopus (via the Octopus Java SDK). The `*UiTest` classes additionally drive the connection edit
forms in a browser with Playwright.

Octopus runs unlicensed, which is its Community Edition, so **no licence is required**. That
edition's limits, as the running container reports them, are 5 projects, 5 targets, 5 tenants and 1
space. (Octopus's advertised free tier is more generous, 10 projects, but it needs a licence key
the suite deliberately doesn't use.)

## Prerequisites

- **Docker must be reachable.** Testcontainers launches the containers against the daemon at
  `DOCKER_HOST`; if yours isn't the default socket, export it (e.g.
  `export DOCKER_HOST=unix:///var/run/docker.sock`).
- **JDK 8 or 11** (same as the main build — see "Building" in the README).
- For the Playwright UI tests, fetch the browser first with `./gradlew :e2e:playwrightInstall`
  (downloads Chromium; on Linux also `apt-get`s the system libs it links against).

## Running on the host Docker daemon

```sh
./gradlew :e2e:playwrightInstall            # once — only needed for the *UiTest classes
./gradlew :e2e:e2eTest                       # run the whole suite
./gradlew :e2e:e2eTest --tests "*OctopusCreateReleaseE2ETest"   # a single test
```

`e2eTest` builds the plugin zip itself (it `dependsOn` the root `distZip`) and hands it to the
containers via the `TEAMCITY_PLUGIN_DIST` env var. To test a **prebuilt** zip instead of rebuilding
(this is what CI does — the `build` job's artifact), point that var at it:

```sh
TEAMCITY_PLUGIN_DIST=build/distributions/Octopus.TeamCity.<X.Y.Z>.zip ./gradlew :e2e:e2eTest
```

The `e2e` module's plain `test` task is disabled; everything runs under `e2eTest`, single-threaded
(`maxParallelForks = 1`), since the tests share one server.

## Running inside a Linux container (recommended on macOS/Windows)

The Playwright UI tests need Chromium's Linux system libraries, which `playwrightInstall
--with-deps` can only install on Linux. `e2e/docker-compose.yml` runs the suite in an Ubuntu
container that talks to the **host** Docker daemon via the mounted socket (so the TeamCity/Octopus
images aren't re-pulled), launching the test containers as siblings on the host. Run from the repo
root:

```sh
# default: just the Playwright UI test
docker compose -f e2e/docker-compose.yml up --abort-on-container-exit --exit-code-from e2e

# override GRADLE_TESTS to pick what runs, e.g. the full (non-UI) suite:
GRADLE_TESTS="--tests octopus.teamcity.e2e.test.*" \
  docker compose -f e2e/docker-compose.yml up --abort-on-container-exit --exit-code-from e2e
```

## Adding a new test

Tests build everything programmatically — there's no project export to maintain. To add one:

1. Grab the shared stack: `try (OctopusTeamCityStack stack = SharedStack.full()) { ... }`.
2. Provision any Octopus prerequisites with `OctopusProvisioner` (e.g. a project with a deployment
   process so `octopus release create` has a viable plan).
3. Create the TeamCity project/build and add the Octopus step over `TeamCityRest`, then trigger the
   build.
4. Assert on the outcome in Octopus via the SDK client from `stack.octopusClient()`.

Use **unique** TeamCity ids and Octopus project/environment names per test — the stack is shared, so
clashing names will collide.

The Octopus in the stack runs unlicensed, which caps how many projects may exist at once at **five**
— `GET /api/licenses/licenses-current-status` on the running container reports that alongside 5
targets, 5 tenants and 1 space. The suite is already close to the project cap, so creating one
project per test fails the *next* test to provision with `This would exceed the limits of your
current license`. A test that just needs somewhere to make a release should therefore share a
project with `OctopusProvisioning.ensureProjectWithServerScriptStep` (whichever test runs first
creates it) and keep its own release **version** unique, rather than spending a project slot.

## OIDC plugin dependency

The OIDC api-key source depends on the separate **teamcity-oidc-plugin** (it provides the
`oidc-identity-token` connection type our connection form lists). The stack installs that plugin
alongside ours: `OidcPluginFixture` downloads the **latest public release** on demand and caches it
by version under the temp dir, so the tests always run against the current plugin without vendoring a
binary in the repo.

For offline runs, or to pin a specific version, point `OIDC_PLUGIN_ZIP` at a local zip to skip the
download:

```bash
OIDC_PLUGIN_ZIP=/path/to/Octopus.TeamCity.OIDC.<ver>.zip ./gradlew :e2e:e2eTest
```

(Set the `GITHUB_TOKEN` environment variable if you hit the unauthenticated GitHub API rate limit when 
its restoring packages)

`OctopusConnectionOidcSourceUiTest` checks the cross-plugin discovery (the connector appears in our
form); `OctopusParameterSourcePushE2ETest` covers the `%param%` api-key source end to end.

## JetBrains OIDC plugin stack

The suite has two shared stacks of the same shape:

- `SharedStack.full()` runs TeamCity `2025.03.3`. Every test except the JetBrains OIDC plugin tests
  uses it, which shows the Octopus plugin still works on TeamCity versions older than `2025.11.1`.
- `SharedStack.jetBrainsOidc()` runs TeamCity `2025.11.1`, the minimum version of JetBrains'
  [`oidc-jwt`](https://github.com/JetBrains/teamcity-oidc-jwt) plugin, and installs that plugin
  beside ours and the teamcity-oidc-plugin. Only the tests of the JetBrains OIDC credential source
  use it. It starts on first use, so a run that includes none of those tests does not start it.

The prepared data directory was created on an older TeamCity, so `2025.11.1` stops at its licence
agreement page before upgrading the data directory. Starting the newer stack therefore **accepts the
TeamCity licence agreement automatically**: it signs in to the maintenance page with the super-user
token and accepts the agreement, and fails to start if either call is refused.

The newer stack also sets Octopus's server URI to the address the containers use. Octopus advertises
its OIDC token endpoint at that URI, and the Octopus CLI on the agent posts the build's token there.

`JetBrainsOidcPluginFixture` downloads the `oidc-jwt.zip` asset of the latest release on demand and
caches it by version under the temp dir. For offline runs, or to pin a specific version, point
`JB_OIDC_PLUGIN_ZIP` at a local zip:

```bash
JB_OIDC_PLUGIN_ZIP=/path/to/oidc-jwt.zip ./gradlew :e2e:e2eTest
```

## Interactive manual testing

To bring the same stack up and click around by hand (rather than asserting in code), use
`docker-compose.manual.yml` — see the header of that file for the `cp .env.example .env`, build, and
`docker compose up` steps.
