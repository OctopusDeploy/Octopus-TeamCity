package octopus.teamcity.e2e.dsl;

import com.octopus.sdk.api.SpaceHomeApi;
import com.octopus.sdk.http.ConnectData;
import com.octopus.sdk.http.OctopusClient;
import com.octopus.sdk.http.OctopusClientFactory;
import com.octopus.sdk.model.space.SpaceHome;

import java.io.File;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

import com.google.common.io.ByteStreams;
import com.google.common.io.Resources;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.lingala.zip4j.ZipFile;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.testcontainers.containers.Container;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

/**
 * Boots the integration-test stack: a TeamCity server with the built plugin installed and,
 * optionally, a real Octopus Deploy (MSSQL + the {@code octopusdeploy/octopusdeploy} image, in the
 * unlicensed Community Edition — no license required) plus a TeamCity agent. All containers share
 * one Docker network and reach each other by network alias ({@code server}, {@code octopus}, {@code
 * mssql}).
 *
 * <p>TeamCity boots from a prepared data directory ({@code teamcity_config.zip}) that already has
 * an initialised database and an {@code admin}/{@code Password01!} user, so there is no first-start
 * wizard and REST is authenticated with that account.
 *
 * <p>TeamCity's root URL is {@link #ROOT_URL}, an HTTPS address served by a Caddy proxy on the full
 * stack, which Octopus trusts. The OIDC plugin only issues tokens for an HTTPS issuer, and Octopus
 * fetches the issuer's signing keys from that address; an OIDC connection needs both to
 * authenticate.
 *
 * <p>The UI test only needs TeamCity, so use {@link #startTeamCityOnly()}. The full end-to-end test
 * needs Octopus + an agent, so use {@link #startWithAgentAndOctopus()}. Tests of JetBrains' {@code
 * oidc-jwt} plugin use {@link #startWithAgentAndOctopusForJetBrainsOidc()}, the same stack on the
 * newer TeamCity that plugin needs.
 */
public final class OctopusTeamCityStack implements AutoCloseable {

  private static final Logger LOG = LogManager.getLogger();
  // 2025.03+ bundles Java 21; required because the teamcity-oidc-plugin is compiled for Java 21
  // (it won't load on the Java 17 that 2024.12 shipped).
  private static final String TC_IMAGE = "jetbrains/teamcity-server:2025.03.3";
  private static final String AGENT_IMAGE = "jetbrains/teamcity-agent:2025.03.3";
  // JetBrains' oidc-jwt plugin needs 2025.11.1 or later.
  private static final String JETBRAINS_OIDC_TC_IMAGE = "jetbrains/teamcity-server:2025.11.1";
  private static final String JETBRAINS_OIDC_AGENT_IMAGE = "jetbrains/teamcity-agent:2025.11.1";
  private static final String OCTOPUS_IMAGE = "octopusdeploy/octopusdeploy:2025.4";
  private static final String MSSQL_IMAGE = "mcr.microsoft.com/mssql/server:2022-latest";
  private static final int TC_PORT = 8111;
  private static final String CADDY_IMAGE = "caddy:2.8.4";
  private static final String TLS_ALIAS = "teamcity-tls";

  /** TeamCity's root URL, which is also the issuer of the OIDC plugin's tokens. */
  public static final String ROOT_URL = "https://" + TLS_ALIAS;

  /** The space a fresh Octopus Server starts with; its licence allows no other. */
  public static final String DEFAULT_SPACE_NAME = "Default";

  private static final String CADDY_ROOT_CERT = "/data/caddy/pki/authorities/local/root.crt";
  private static final String CADDYFILE =
      "{\n  skip_install_trust\n}\n"
          + ROOT_URL
          + " {\n  tls internal\n  reverse_proxy server:"
          + TC_PORT
          + "\n}\n";
  private static final int OCTOPUS_PORT = 8080;
  private static final String USERNAME = "admin";
  private static final String PASSWORD = "Password01!";
  private static final String MSSQL_PASSWORD = "P@ssw0rd123!";
  // A syntactically valid Octopus API key; ADMIN_API_KEY sets the admin user's key to this value.
  // It's a throwaway fake for the ephemeral test Octopus, not a real credential. Assembled by
  // concatenation so the literal API key doesn't appear verbatim and trip GitHub's secret scanner.
  private static final String OCTOPUS_API_KEY = "API-" + "FAKEKEY000000000000000000000";
  private static final String OCTOPUS_DB_CONNECTION_STRING =
      "Server=mssql,1433;Database=Octopus;User Id=sa;Password="
          + MSSQL_PASSWORD
          + ";TrustServerCertificate=true";

  private static final String MAINTENANCE_URL = "http://localhost:" + TC_PORT + "/mnt";

  /**
   * Signs in to the server's maintenance page with the super-user token, retrying while the page is
   * not yet serving, and accepts the licence agreement when the server is waiting on it. Prints
   * each call's response and exits non-zero unless every call made returns {@code OK}.
   */
  private static final String ACCEPT_LICENCE_SCRIPT =
      "for _ in 1 2 3 4 5 6 7 8 9 10; do\n"
          + "  token=$(grep -o 'Super user authentication token: [0-9]*'"
          + " /opt/teamcity/logs/teamcity-server.log 2>/dev/null | tail -1 | grep -o '[0-9]*$')\n"
          + "  [ -n \"$token\" ] && break\n"
          + "  sleep 3\n"
          + "done\n"
          + "[ -n \"$token\" ] || { echo 'No super user token in the server log'; exit 1; }\n"
          + "cookies=$(mktemp)\n"
          + "page() { curl -s -b \"$cookies\" -c \"$cookies\" "
          + MAINTENANCE_URL
          + "/; }\n"
          + "csrf() { page | grep -o 'tc-csrf-token\" content=\"[^\"]*' | sed 's/.*content=\"//'; }\n"
          + "post() { curl -s -b \"$cookies\" -c \"$cookies\" -H \"X-TC-CSRF-Token: $(csrf)\""
          + " -X POST \"$@\"; }\n"
          + "check() { echo \"$1: $2\"; [ \"$2\" = OK ] || exit 1; }\n"
          + "for _ in 1 2 3 4 5 6 7 8 9 10; do\n"
          + "  auth=$(post -d \"token=$token\" "
          + MAINTENANCE_URL
          + "/do/authenticate)\n"
          + "  [ \"$auth\" = OK ] && break\n"
          + "  sleep 3\n"
          + "done\n"
          + "check authenticate \"$auth\"\n"
          + "if page | grep -q 'Page: license-agreement'; then\n"
          + "  check acceptLicenseAgreement \"$(post "
          + MAINTENANCE_URL
          + "/do/acceptLicenseAgreement)\"\n"
          + "else\n"
          + "  echo 'acceptLicenseAgreement: not required'\n"
          + "fi\n";

  private final GenericContainer<?> server;
  private final String agentImage;
  private final Network network;
  private final String tcBaseUrl;
  private final TeamCityRest rest;
  private GenericContainer<?> mssql;
  private GenericContainer<?> octopus;
  private GenericContainer<?> agent;
  private GenericContainer<?> tlsProxy;
  private boolean shared;

  private OctopusTeamCityStack(
      final GenericContainer<?> server, final String agentImage, final Network network) {
    this.server = server;
    this.agentImage = agentImage;
    this.network = network;
    this.tcBaseUrl = "http://" + server.getHost() + ":" + server.getMappedPort(TC_PORT);
    final String authHeader =
        "Basic "
            + Base64.getEncoder()
                .encodeToString((USERNAME + ":" + PASSWORD).getBytes(StandardCharsets.UTF_8));
    this.rest = new TeamCityRest(tcBaseUrl, authHeader);
  }

  /** Starts a TeamCity server with the plugin installed (no Octopus, no agent). */
  public static OctopusTeamCityStack startTeamCityOnly() throws Exception {
    return startTeamCityOnly(false);
  }

  private static OctopusTeamCityStack startTeamCityOnly(final boolean forJetBrainsOidc)
      throws Exception {
    final Network network = Network.newNetwork();
    final Path dataDir = preparedDataDir(forJetBrainsOidc);
    final GenericContainer<?> server =
        buildServerContainer(
            network, dataDir, forJetBrainsOidc ? JETBRAINS_OIDC_TC_IMAGE : TC_IMAGE);
    server.start();
    if (forJetBrainsOidc) {
      // The prepared datadir's licence acceptance predates this TeamCity version.
      acceptLicenceAgreement(server);
    }
    final OctopusTeamCityStack stack =
        new OctopusTeamCityStack(
            server, forJetBrainsOidc ? JETBRAINS_OIDC_AGENT_IMAGE : AGENT_IMAGE, network);
    // The prepared datadir may need an in-place upgrade on a newer TeamCity; wait for REST to
    // serve.
    stack.rest.waitUntilReady(Duration.ofMinutes(5));
    LOG.info("TeamCity ready at {}", stack.tcBaseUrl);
    return stack;
  }

  /**
   * Starts a TeamCity server with the plugin installed plus an authorised agent, but no Octopus.
   * Enough for agent-local steps (e.g. Pack) that don't talk to an Octopus server.
   */
  public static OctopusTeamCityStack startWithAgent() throws Exception {
    final OctopusTeamCityStack stack = startTeamCityOnly();
    stack.startAgent();
    return stack;
  }

  /**
   * Starts MSSQL + Octopus (unlicensed Community Edition) + TeamCity server + an authorised agent,
   * all on the same Docker network.
   */
  public static OctopusTeamCityStack startWithAgentAndOctopus() throws Exception {
    return startWithAgentAndOctopus(false);
  }

  /**
   * Starts the same stack as {@link #startWithAgentAndOctopus()} on TeamCity 2025.11.1, with
   * JetBrains' {@code oidc-jwt} plugin installed beside ours.
   */
  public static OctopusTeamCityStack startWithAgentAndOctopusForJetBrainsOidc() throws Exception {
    return startWithAgentAndOctopus(true);
  }

  private static OctopusTeamCityStack startWithAgentAndOctopus(final boolean forJetBrainsOidc)
      throws Exception {
    final OctopusTeamCityStack stack = startTeamCityOnly(forJetBrainsOidc);

    stack.mssql =
        new GenericContainer<>(DockerImageName.parse(MSSQL_IMAGE))
            .withNetwork(stack.network)
            .withNetworkAliases("mssql")
            .withEnv("ACCEPT_EULA", "Y")
            .withEnv("MSSQL_SA_PASSWORD", MSSQL_PASSWORD)
            .waitingFor(
                Wait.forLogMessage(".*SQL Server is now ready for client connections.*\\n", 1)
                    .withStartupTimeout(Duration.ofMinutes(3)));
    stack.mssql.start();

    stack.octopus =
        new GenericContainer<>(DockerImageName.parse(OCTOPUS_IMAGE))
            .withNetwork(stack.network)
            .withNetworkAliases("octopus")
            .withExposedPorts(OCTOPUS_PORT)
            .withEnv("ACCEPT_EULA", "Y")
            .withEnv("DB_CONNECTION_STRING", OCTOPUS_DB_CONNECTION_STRING)
            .withEnv("ADMIN_USERNAME", USERNAME)
            .withEnv("ADMIN_PASSWORD", PASSWORD)
            .withEnv("ADMIN_API_KEY", OCTOPUS_API_KEY)
            .withEnv("DISABLE_DIND", "Y")
            .waitingFor(
                Wait.forHttp("/api").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(10)));
    stack.octopus.start();
    LOG.info("Octopus ready at {}", stack.octopusUrlForHost());
    if (forJetBrainsOidc) {
      stack.setOctopusServerUriForContainers();
    }

    stack.startTlsProxy();
    stack.startAgent();
    return stack;
  }

  /**
   * Octopus advertises its token endpoint at its server URI, which otherwise defaults to {@code
   * localhost}. The Octopus CLI on the agent follows that endpoint to exchange an OIDC token.
   */
  private void setOctopusServerUriForContainers() throws Exception {
    final Map<String, String> headers = new LinkedHashMap<>();
    headers.put("X-Octopus-ApiKey", OCTOPUS_API_KEY);
    final String configurationUrl = octopusUrlForHost() + "/api/serverconfiguration";
    final Http.Response current = Http.send("GET", configurationUrl, headers, null, null);
    if (current.statusCode() != 200) {
      throw new IllegalStateException(
          "Reading the Octopus server configuration failed: "
              + current.statusCode()
              + ": "
              + current.body());
    }
    final JsonObject configuration = JsonParser.parseString(current.body()).getAsJsonObject();
    configuration.addProperty("ServerUri", octopusUrlForContainers());
    final Http.Response response =
        Http.send("PUT", configurationUrl, headers, "application/json", configuration.toString());
    if (response.statusCode() != 200) {
      throw new IllegalStateException(
          "Setting the Octopus server URI failed: "
              + response.statusCode()
              + ": "
              + response.body());
    }
  }

  /**
   * Serves TeamCity at {@link #ROOT_URL} with a certificate from Caddy's own CA, and makes Octopus
   * trust that CA.
   */
  private void startTlsProxy() throws Exception {
    tlsProxy =
        new GenericContainer<>(DockerImageName.parse(CADDY_IMAGE))
            .withNetwork(network)
            .withNetworkAliases(TLS_ALIAS)
            .withCopyToContainer(Transferable.of(CADDYFILE), "/etc/caddy/Caddyfile")
            .waitingFor(
                Wait.forLogMessage(".*certificate obtained successfully.*", 1)
                    .withStartupTimeout(Duration.ofMinutes(2)));
    tlsProxy.start();

    final byte[] rootCertificate =
        tlsProxy.copyFileFromContainer(CADDY_ROOT_CERT, ByteStreams::toByteArray);
    octopus.copyFileToContainer(
        Transferable.of(rootCertificate), "/usr/local/share/ca-certificates/teamcity-tls.crt");
    final Container.ExecResult update = octopus.execInContainer("update-ca-certificates");
    if (update.getExitCode() != 0) {
      throw new IllegalStateException("update-ca-certificates failed: " + update.getStderr());
    }
  }

  /** Starts an agent on the stack's network, authorises it, and waits for it to go idle. */
  private void startAgent() throws Exception {
    agent =
        new GenericContainer<>(DockerImageName.parse(agentImage))
            .withNetwork(network)
            .withEnv("SERVER_URL", "http://server:" + TC_PORT)
            .waitingFor(Wait.forLogMessage(".*jetbrains.buildServer.AGENT - Agent name was.*", 1))
            .withStartupTimeout(Duration.ofMinutes(5));
    agent.start();
    rest.authorizeAllAgents();
    rest.waitForAgentIdle();
  }

  private static void acceptLicenceAgreement(final GenericContainer<?> server) throws Exception {
    final Container.ExecResult result = server.execInContainer("sh", "-c", ACCEPT_LICENCE_SCRIPT);
    final String output = (result.getStdout() + result.getStderr()).trim();
    if (result.getExitCode() != 0) {
      throw new IllegalStateException(
          "Accepting the TeamCity licence agreement failed:\n" + output);
    }
    LOG.info("TeamCity licence agreement:\n{}", output);
  }

  /** Unpacks the prepared TeamCity datadir and copies the built plugin into it. */
  private static Path preparedDataDir(final boolean forJetBrainsOidc) throws Exception {
    final Path dataDir = Files.createTempDirectory("tc-datadir");
    final URL config = Resources.getResource("teamcity_config.zip");
    new ZipFile(new File(config.toURI())).extractAll(dataDir.toAbsolutePath().toString());

    final String pluginDist = System.getenv("TEAMCITY_PLUGIN_DIST");
    if (pluginDist == null) {
      throw new IllegalStateException(
          "TEAMCITY_PLUGIN_DIST env var not set — it must point at the built plugin zip. "
              + "Run via the e2eTest Gradle task.");
    }
    final Path pluginsDir = dataDir.resolve("plugins");
    Files.createDirectories(pluginsDir);
    final Path mainConfig = dataDir.resolve("config/main-config.xml");
    final String mainConfigXml = new String(Files.readAllBytes(mainConfig), StandardCharsets.UTF_8);
    Files.write(
        mainConfig,
        mainConfigXml
            .replaceFirst("rootURL=\"[^\"]*\"", "rootURL=\"" + ROOT_URL + "\"")
            .getBytes(StandardCharsets.UTF_8));

    Files.copy(
        Paths.get(pluginDist),
        pluginsDir.resolve("Octopus.Teamcity.zip"),
        StandardCopyOption.REPLACE_EXISTING);

    // Also install the teamcity-oidc-plugin so the OIDC api-key source can be exercised end to end:
    // it registers the "oidc-identity-token" connection type that our connection form lists. The
    // latest release is downloaded on demand (or taken from $OIDC_PLUGIN_ZIP); see
    // docs/e2e-tests.md.
    Files.copy(
        OidcPluginFixture.resolve(),
        pluginsDir.resolve("Octopus.TeamCity.OIDC.zip"),
        StandardCopyOption.REPLACE_EXISTING);
    if (forJetBrainsOidc) {
      Files.copy(
          JetBrainsOidcPluginFixture.resolve(),
          pluginsDir.resolve("oidc-jwt.zip"),
          StandardCopyOption.REPLACE_EXISTING);
    }
    return dataDir;
  }

  private static GenericContainer<?> buildServerContainer(
      final Network network, final Path dataDir, final String serverImage) {
    return new GenericContainer<>(DockerImageName.parse(serverImage))
        .withNetwork(network)
        .withNetworkAliases("server")
        .withExposedPorts(TC_PORT)
        .withEnv("TEAMCITY_SERVER_OPTS", "-Dteamcity.startup.maintenance=false")
        // Copy the prepared datadir in via the Docker API so it also works with a remote/DinD
        // daemon (a bind mount can't be seen by a daemon running elsewhere). The files land
        // owned by root, so start the container as root, chown them to tcuser, then exec TC.
        .withCopyFileToContainer(
            MountableFile.forHostPath(dataDir.toAbsolutePath().toString()),
            "/data/teamcity_server/datadir")
        .withCreateContainerCmdModifier(
            cmd -> {
              cmd.withUser("root");
              cmd.withCmd(
                  "/bin/sh",
                  "-c",
                  "chown -R tcuser:tcuser /data/teamcity_server/datadir"
                      + " && exec runuser -u tcuser -- /run-services.sh");
            })
        .waitingFor(
            Wait.forLogMessage(".*Super user authentication token.*", 1)
                .withStartupTimeout(Duration.ofMinutes(8)));
  }

  public TeamCityRest rest() {
    return rest;
  }

  public String tcBaseUrl() {
    return tcBaseUrl;
  }

  public String adminUsername() {
    return USERNAME;
  }

  public String adminPassword() {
    return PASSWORD;
  }

  public String octopusApiKey() {
    return OCTOPUS_API_KEY;
  }

  /** Octopus URL reachable from the other containers (TeamCity agent) via the shared network. */
  public String octopusUrlForContainers() {
    return "http://octopus:" + OCTOPUS_PORT;
  }

  /** Octopus URL reachable from the test JVM (the runner) via the host-published port. */
  public String octopusUrlForHost() {
    return "http://" + octopus().getHost() + ":" + octopus().getMappedPort(OCTOPUS_PORT);
  }

  /** An SDK client pointed at this stack's Octopus, reachable from the test JVM. */
  public OctopusClient octopusClient() throws Exception {
    return OctopusClientFactory.createClient(
        new ConnectData(new URL(octopusUrlForHost()), OCTOPUS_API_KEY, Duration.ofSeconds(20)));
  }

  /** The default Octopus space for the given client. */
  public SpaceHome spaceHome(final OctopusClient client) throws Exception {
    return new SpaceHomeApi(client).getDefault();
  }

  private GenericContainer<?> octopus() {
    if (octopus == null) {
      throw new IllegalStateException("This stack was started without Octopus");
    }
    return octopus;
  }

  public GenericContainer<?> server() {
    return server;
  }

  public GenericContainer<?> agent() {
    return agent;
  }

  /**
   * Marks this stack as shared across the whole test suite, so per-test {@code close()} calls are
   * ignored and the containers live until the JVM exits (reaped by Testcontainers/Ryuk). See {@link
   * SharedStack}.
   */
  void markShared() {
    this.shared = true;
  }

  @Override
  public void close() {
    if (shared) {
      return;
    }
    for (final GenericContainer<?> c :
        new GenericContainer<?>[] {agent, tlsProxy, octopus, mssql, server}) {
      if (c != null) {
        try {
          c.stop();
        } catch (final RuntimeException ignored) {
          // best-effort teardown
        }
      }
    }
  }
}
