package octopus.teamcity.e2e.dsl;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

/**
 * Minimal TeamCity REST client for the integration tests. Stateless (no cookies) + Basic auth via
 * the super-user token, which is sufficient for the REST API and needs no CSRF token.
 */
public final class TeamCityRest {

  private final String baseUrl;
  private final String authHeader;

  public TeamCityRest(final String baseUrl, final String authHeader) {
    this.baseUrl = baseUrl;
    this.authHeader = authHeader;
  }

  // --- low-level ----------------------------------------------------------

  /** Authenticated request to an absolute URL; {@code accept} sets the Accept header. */
  private Http.Response request(
      final String method,
      final String url,
      final String contentType,
      final String accept,
      final String body)
      throws IOException {
    final Map<String, String> headers = new LinkedHashMap<>();
    headers.put("Authorization", authHeader);
    headers.put("Accept", accept);
    return Http.send(method, url, headers, contentType, body);
  }

  private Http.Response send(
      final String method, final String path, final String contentType, final String body)
      throws Exception {
    final Http.Response resp =
        request(method, baseUrl + path, contentType, "application/json", body);
    if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
      throw new IllegalStateException(
          method + " " + path + " -> " + resp.statusCode() + ": " + resp.body());
    }
    return resp;
  }

  private static String jsonField(final String json, final String field) {
    final Matcher m = Pattern.compile("\"" + field + "\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
    if (!m.find()) {
      throw new IllegalStateException("field '" + field + "' not found in: " + json);
    }
    return m.group(1);
  }

  /**
   * Polls the authenticated REST {@code /server} endpoint until it returns 200. The super-user
   * token is logged a moment before REST is actually serving requests (startup briefly
   * 302-redirects authenticated calls), so callers must wait for a real 200 before provisioning.
   */
  public void waitUntilReady(final Duration timeout) throws Exception {
    final long deadline = System.currentTimeMillis() + timeout.toMillis();
    int lastStatus = -1;
    while (System.currentTimeMillis() < deadline) {
      final Http.Response resp =
          request("GET", baseUrl + "/httpAuth/app/rest/server", null, "application/json", null);
      lastStatus = resp.statusCode();
      if (lastStatus == 200) {
        return;
      }
      TimeUnit.SECONDS.sleep(3);
    }
    throw new IllegalStateException(
        "TeamCity REST API did not become ready within "
            + timeout
            + " (last status "
            + lastStatus
            + ")");
  }

  /** The server's version, e.g. {@code 2025.11.1 (build 197398)}. */
  public String serverVersion() throws Exception {
    return jsonField(
        send("GET", "/httpAuth/app/rest/server?fields=version", null, null).body(), "version");
  }

  /** The names of the server's plugins. */
  public List<String> listPluginNames() throws Exception {
    final String body =
        send("GET", "/httpAuth/app/rest/server/plugins?fields=plugin(name)", null, null).body();
    final List<String> names = new ArrayList<>();
    final Matcher nameMatcher = Pattern.compile("\"name\"\\s*:\\s*\"([^\"]+)\"").matcher(body);
    while (nameMatcher.find()) {
      names.add(nameMatcher.group(1));
    }
    return names;
  }

  // --- provisioning -------------------------------------------------------

  public void createProject(final String id, final String name) throws Exception {
    createProject(id, name, "_Root");
  }

  /** Creates a project under an explicit parent (for inheritance tests). */
  public void createProject(final String id, final String name, final String parentId)
      throws Exception {
    send(
        "POST",
        "/httpAuth/app/rest/projects",
        "application/json",
        "{\"id\":\""
            + id
            + "\",\"name\":\""
            + name
            + "\",\"parentProject\":{\"id\":\""
            + parentId
            + "\"}}");
  }

  /**
   * Creates an OctopusConnection OAuth connection as a projectFeature; returns the generated
   * connection id (PROJECT_EXT_*).
   */
  public String createOctopusConnection(
      final String projectId,
      final String displayName,
      final String octopusUrl,
      final String apiKey,
      final String space)
      throws Exception {
    final String json =
        createOauthProviderJson(
            createProp("providerType", "OctopusConnection"),
            createProp("displayName", displayName),
            createProp("octopus_host", octopusUrl),
            createProp("secure:octopus_apikey", apiKey),
            createProp("octopus_space_name", space));
    final Http.Response resp =
        send(
            "POST",
            "/httpAuth/app/rest/projects/" + projectId + "/projectFeatures",
            "application/json",
            json);
    return jsonField(resp.body(), "id");
  }

  /**
   * Creates an OctopusConnection whose API key source is a build-parameter reference (e.g. {@code
   * %octopus.apikey%}) instead of a stored secret. Returns the generated connection id.
   */
  public String createOctopusConnectionWithApiKeyParameter(
      final String projectId,
      final String displayName,
      final String octopusUrl,
      final String apiKeyParameterRef,
      final String space)
      throws Exception {
    final String json =
        createOauthProviderJson(
            createProp("providerType", "OctopusConnection"),
            createProp("displayName", displayName),
            createProp("octopus_host", octopusUrl),
            createProp("octopus_apikey_source", "parameter"),
            createProp("octopus_apikey_parameter", apiKeyParameterRef),
            createProp("octopus_space_name", space));
    final Http.Response resp =
        send(
            "POST",
            "/httpAuth/app/rest/projects/" + projectId + "/projectFeatures",
            "application/json",
            json);
    return jsonField(resp.body(), "id");
  }

  /** Creates an Octopus connection that authenticates through the given OIDC connector. */
  public String createOctopusConnectionWithOidc(
      final String projectId,
      final String displayName,
      final String octopusUrl,
      final String oidcConnectorId,
      final String space)
      throws Exception {
    final String json =
        createOauthProviderJson(
            createProp("providerType", "OctopusConnection"),
            createProp("displayName", displayName),
            createProp("octopus_host", octopusUrl),
            createProp("octopus_apikey_source", "oidc"),
            createProp("octopus_oidc_connection_id", oidcConnectorId),
            createProp("octopus_space_name", space));
    final Http.Response resp =
        send(
            "POST",
            "/httpAuth/app/rest/projects/" + projectId + "/projectFeatures",
            "application/json",
            json);
    return jsonField(resp.body(), "id");
  }

  /**
   * Creates an Octopus connection that authenticates with the token of the JetBrains {@code
   * oidc-jwt} plugin's build feature whose audience is {@code serviceAccountId}.
   */
  public String createOctopusConnectionWithOidcJwt(
      final String projectId,
      final String displayName,
      final String octopusUrl,
      final String serviceAccountId,
      final String space)
      throws Exception {
    final String json =
        createOauthProviderJson(
            createProp("providerType", "OctopusConnection"),
            createProp("displayName", displayName),
            createProp("octopus_host", octopusUrl),
            createProp("octopus_apikey_source", "oidc-jwt"),
            createProp("octopus_oidc_service_account_id", serviceAccountId),
            createProp("octopus_space_name", space));
    final Http.Response resp =
        send(
            "POST",
            "/httpAuth/app/rest/projects/" + projectId + "/projectFeatures",
            "application/json",
            json);
    return jsonField(resp.body(), "id");
  }

  /**
   * Adds the JetBrains {@code oidc-jwt} plugin's "OIDC Token (in build parameters)" build feature;
   * returns the generated feature id.
   */
  public String addJetBrainsOidcFeature(
      final String buildTypeId, final String audiences, final String buildParam) throws Exception {
    final String json =
        "{\"type\":\"oidcTokenInParams\",\"properties\":{\"property\":["
            + createProp("audiences", audiences)
            + ","
            + createProp("buildParam", buildParam)
            + "]}}";
    final Http.Response resp =
        send(
            "POST",
            "/httpAuth/app/rest/buildTypes/" + buildTypeId + "/features",
            "application/json",
            json);
    return jsonField(resp.body(), "id");
  }

  /**
   * Adds the teamcity-oidc-plugin's OIDC Identity Token build feature, referencing the given OIDC
   * connector; returns the generated feature id.
   */
  public String addOidcIdentityTokenFeature(final String buildTypeId, final String oidcConnectorId)
      throws Exception {
    final String json =
        "{\"type\":\"oidc-plugin\",\"properties\":{\"property\":["
            + createProp("connection_id", oidcConnectorId)
            + "]}}";
    final Http.Response resp =
        send(
            "POST",
            "/httpAuth/app/rest/buildTypes/" + buildTypeId + "/features",
            "application/json",
            json);
    return jsonField(resp.body(), "id");
  }

  /** Disables a build feature, as unticking it on the Build Features page would. */
  public void disableBuildFeature(final String buildTypeId, final String featureId)
      throws Exception {
    final String path =
        "/httpAuth/app/rest/buildTypes/" + buildTypeId + "/features/" + featureId + "/disabled";
    // This endpoint answers in plain text, so it refuses the JSON Accept header send() uses.
    final Http.Response resp = request("PUT", baseUrl + path, "text/plain", "text/plain", "true");
    if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
      throw new IllegalStateException(
          "PUT " + path + " -> " + resp.statusCode() + ": " + resp.body());
    }
  }

  /** The project's internal id, which tokens use in their subject. */
  public String projectInternalId(final String projectId) throws Exception {
    return jsonField(
        send(
                "GET",
                "/httpAuth/app/rest/projects/id:" + projectId + "?fields=internalId",
                null,
                null)
            .body(),
        "internalId");
  }

  /**
   * Creates an OIDC Identity Token connection (the teamcity-oidc-plugin's {@code
   * oidc-identity-token} provider). Our Octopus connection form lists these as OIDC connectors.
   * Returns the generated connection id.
   */
  public String createOidcConnector(
      final String projectId,
      final String displayName,
      final String audience,
      final String tokenVariableName)
      throws Exception {
    final String json =
        createOauthProviderJson(
            createProp("providerType", "oidc-identity-token"),
            createProp("displayName", displayName),
            createProp("audience", audience),
            createProp("token_variable_name", tokenVariableName),
            createProp("ttl_minutes", "10"),
            createProp("algorithm", "RS256"));
    final Http.Response resp =
        send(
            "POST",
            "/httpAuth/app/rest/projects/" + projectId + "/projectFeatures",
            "application/json",
            json);
    return jsonField(resp.body(), "id");
  }

  /**
   * The subject the OIDC plugin puts in tokens issued for a build configuration, with its default
   * subject settings.
   */
  public String oidcSubject(final String projectId, final String buildTypeId) throws Exception {
    final String projectInternalId = projectInternalId(projectId);
    final String buildTypeInternalId =
        jsonField(
            send(
                    "GET",
                    "/httpAuth/app/rest/buildTypes/id:" + buildTypeId + "?fields=internalId",
                    null,
                    null)
                .body(),
            "internalId");
    return "project:" + projectInternalId + ":build_type:" + buildTypeInternalId;
  }

  /** Sets a plain build parameter on a build configuration. */
  public void setParameter(final String buildTypeId, final String name, final String value)
      throws Exception {
    send(
        "POST",
        "/httpAuth/app/rest/buildTypes/" + buildTypeId + "/parameters",
        "application/json",
        createProp(name, value));
  }

  /**
   * Sets a password (secret) configuration parameter on a build type. A {@code %name%} reference
   * resolves at build time, and the value is masked in the build log.
   */
  public void setPasswordParameter(final String buildTypeId, final String name, final String value)
      throws Exception {
    final String json =
        "{\"name\":\""
            + name
            + "\",\"value\":\""
            + value.replace("\"", "\\\"")
            + "\",\"type\":{\"rawValue\":\"password display='hidden' checkScope='true'\"}}";
    send(
        "POST",
        "/httpAuth/app/rest/buildTypes/" + buildTypeId + "/parameters",
        "application/json",
        json);
  }

  private static String createProp(final String name, final String value) {
    return "{\"name\":\"" + name + "\",\"value\":\"" + escapeJson(value) + "\"}";
  }

  /**
   * Multi-line values (a script, say) are rejected by the REST API unless their breaks are escaped.
   */
  private static String escapeJson(final String value) {
    return value
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\r", "\\r")
        .replace("\n", "\\n");
  }

  /** Wraps name/value properties in an OAuthProvider projectFeature payload. */
  private static String createOauthProviderJson(final String... props) {
    return "{\"type\":\"OAuthProvider\",\"properties\":{\"property\":["
        + String.join(",", props)
        + "]}}";
  }

  /** Wraps name/value properties in a build-step payload of the given name and runner type. */
  private static String createStepFeatureJson(
      final String name, final String type, final String... props) {
    return "{\"name\":\""
        + name
        + "\",\"type\":\""
        + type
        + "\",\"properties\":{\"property\":["
        + String.join(",", props)
        + "]}}";
  }

  public void createBuildType(final String id, final String name, final String projectId)
      throws Exception {
    send(
        "POST",
        "/httpAuth/app/rest/buildTypes",
        "application/json",
        "{\"id\":\""
            + id
            + "\",\"name\":\""
            + name
            + "\",\"project\":{\"id\":\""
            + projectId
            + "\"}}");
  }

  /** Creates a composite build configuration: one that only aggregates its dependencies. */
  public void createCompositeBuildType(final String id, final String name, final String projectId)
      throws Exception {
    send(
        "POST",
        "/httpAuth/app/rest/buildTypes",
        "application/json",
        "{\"id\":\""
            + id
            + "\",\"name\":\""
            + name
            + "\",\"project\":{\"id\":\""
            + projectId
            + "\"},\"settings\":{\"property\":[{\"name\":\"buildConfigurationType\","
            + "\"value\":\"COMPOSITE\"}]}}");
  }

  /** Makes {@code buildTypeId} take a snapshot dependency on {@code dependencyBuildTypeId}. */
  public void addSnapshotDependency(final String buildTypeId, final String dependencyBuildTypeId)
      throws Exception {
    send(
        "POST",
        "/httpAuth/app/rest/buildTypes/id:" + buildTypeId + "/snapshot-dependencies",
        "application/json",
        "{\"type\":\"snapshot_dependency\",\"source-buildType\":{\"id\":\""
            + dependencyBuildTypeId
            + "\"}}");
  }

  /** Returns the id of the most recent build of a configuration. */
  public String latestBuildId(final String buildTypeId) throws Exception {
    final String body =
        send(
                "GET",
                "/httpAuth/app/rest/builds?locator=buildType:(id:"
                    + buildTypeId
                    + "),count:1&fields=build(id)",
                null,
                null)
            .body();
    final Matcher m = Pattern.compile("\"id\"\\s*:\\s*(\\d+)").matcher(body);
    if (!m.find()) {
      throw new IllegalStateException("no build of " + buildTypeId + " in: " + body);
    }
    return m.group(1);
  }

  /** Adds a Build Information (octopus.metadata) step referencing a connection. */
  public void addBuildInfoStepUsingConnection(
      final String buildTypeId,
      final String connectionId,
      final String packageId,
      final String packageVersion)
      throws Exception {
    final String json =
        createStepFeatureJson(
            "Publish build information",
            "octopus.metadata",
            createProp("octopus_connection_id", connectionId),
            createProp("octopus_packageid", packageId),
            createProp("octopus_packageversion", packageVersion));
    send(
        "POST",
        "/httpAuth/app/rest/buildTypes/" + buildTypeId + "/steps",
        "application/json",
        json);
  }

  /** Sets one property on an existing build step, as saving the step's form would. */
  public void setStepProperty(
      final String buildTypeId, final String stepId, final String name, final String value)
      throws Exception {
    final String path =
        "/httpAuth/app/rest/buildTypes/" + buildTypeId + "/steps/" + stepId + "/parameters/" + name;
    // This endpoint answers in plain text, so it refuses the JSON Accept header send() uses.
    final Http.Response resp = request("PUT", baseUrl + path, "text/plain", "text/plain", value);
    if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
      throw new IllegalStateException(
          "PUT " + path + " -> " + resp.statusCode() + ": " + resp.body());
    }
  }

  /**
   * Adds an empty Create release (octopus.create.release) step; enough for the edit page to render.
   * Returns the generated runner id (e.g. {@code RUNNER_1}).
   */
  public String addCreateReleaseStep(final String buildTypeId) throws Exception {
    final Http.Response resp =
        send(
            "POST",
            "/httpAuth/app/rest/buildTypes/" + buildTypeId + "/steps",
            "application/json",
            createStepFeatureJson("Create release", "octopus.create.release"));
    return jsonField(resp.body(), "id");
  }

  /** Adds an empty step of the given runner type; returns the generated runner id (RUNNER_n). */
  public String addEmptyStep(final String buildTypeId, final String type, final String name)
      throws Exception {
    final Http.Response resp =
        send(
            "POST",
            "/httpAuth/app/rest/buildTypes/" + buildTypeId + "/steps",
            "application/json",
            createStepFeatureJson(name, type));
    return jsonField(resp.body(), "id");
  }

  /** Adds a built-in command-line step that runs the given shell script. */
  public void addCommandLineStep(final String buildTypeId, final String name, final String script)
      throws Exception {
    final String json =
        createStepFeatureJson(
            name,
            "simpleRunner",
            createProp("use.custom.script", "true"),
            createProp("script.content", script));
    send(
        "POST",
        "/httpAuth/app/rest/buildTypes/" + buildTypeId + "/steps",
        "application/json",
        json);
  }

  /** Adds a Pack (octopus.pack.package) step. Pack is purely local — no Octopus server needed. */
  public void addPackStep(
      final String buildTypeId,
      final String packageId,
      final String packageFormat,
      final String packageVersion,
      final String sourcePath,
      final String outputPath)
      throws Exception {
    final String json =
        createStepFeatureJson(
            "Pack",
            "octopus.pack.package",
            createProp("octopus_packageid", packageId),
            createProp("octopus_packageformat", packageFormat),
            createProp("octopus_packageversion", packageVersion),
            createProp("octopus_packagesourcepath", sourcePath),
            createProp("octopus_packageoutputpath", outputPath),
            createProp("octopus_publishartifacts", "true"));
    send(
        "POST",
        "/httpAuth/app/rest/buildTypes/" + buildTypeId + "/steps",
        "application/json",
        json);
  }

  /** Adds a Push (octopus.push.package) step that references a connection. */
  public void addPushStepUsingConnection(
      final String buildTypeId, final String connectionId, final String packagePaths)
      throws Exception {
    final String json =
        createStepFeatureJson(
            "Push package",
            "octopus.push.package",
            createProp("octopus_connection_id", connectionId),
            createProp("octopus_packagepaths", packagePaths));
    send(
        "POST",
        "/httpAuth/app/rest/buildTypes/" + buildTypeId + "/steps",
        "application/json",
        json);
  }

  /**
   * Adds a Build Information (octopus.metadata) step with inline URL/API key (no connection) — the
   * backward-compatible manual configuration.
   */
  public void addBuildInfoStepInline(
      final String buildTypeId,
      final String octopusUrl,
      final String apiKey,
      final String packageId,
      final String packageVersion)
      throws Exception {
    final String json =
        createStepFeatureJson(
            "Publish build information",
            "octopus.metadata",
            createProp("octopus_host", octopusUrl),
            createProp("secure:octopus_apikey", apiKey),
            createProp("octopus_space_name", OctopusTeamCityStack.DEFAULT_SPACE_NAME),
            createProp("octopus_packageid", packageId),
            createProp("octopus_packageversion", packageVersion));
    send(
        "POST",
        "/httpAuth/app/rest/buildTypes/" + buildTypeId + "/steps",
        "application/json",
        json);
  }

  /**
   * Adds a Create release (octopus.create.release) step referencing a connection. Returns the
   * generated runner id (e.g. {@code RUNNER_1}).
   */
  public String addCreateReleaseStepUsingConnection(
      final String buildTypeId,
      final String connectionId,
      final String projectName,
      final String releaseNumber)
      throws Exception {
    final String json =
        createStepFeatureJson(
            "Create release",
            "octopus.create.release",
            createProp("octopus_connection_id", connectionId),
            createProp("octopus_project_name", projectName),
            createProp("octopus_releasenumber", releaseNumber));
    final Http.Response resp =
        send(
            "POST",
            "/httpAuth/app/rest/buildTypes/" + buildTypeId + "/steps",
            "application/json",
            json);
    return jsonField(resp.body(), "id");
  }

  /**
   * Adds a Deploy release (octopus.deploy.release) step referencing a connection. Waits for the
   * deployment so the build fails if the deployment fails.
   */
  public void addDeployReleaseStepUsingConnection(
      final String buildTypeId,
      final String connectionId,
      final String projectName,
      final String releaseNumber,
      final String deployTo)
      throws Exception {
    final String json =
        createStepFeatureJson(
            "Deploy release",
            "octopus.deploy.release",
            createProp("octopus_connection_id", connectionId),
            createProp("octopus_project_name", projectName),
            createProp("octopus_releasenumber", releaseNumber),
            createProp("octopus_deployto", deployTo),
            createProp("octopus_waitfordeployments", "true"));
    send(
        "POST",
        "/httpAuth/app/rest/buildTypes/" + buildTypeId + "/steps",
        "application/json",
        json);
  }

  /**
   * Adds a Promote release (octopus.promote.release) step referencing a connection. Waits for the
   * deployment so the build fails if the promotion fails.
   */
  public void addPromoteReleaseStepUsingConnection(
      final String buildTypeId,
      final String connectionId,
      final String projectName,
      final String promoteFrom,
      final String deployTo)
      throws Exception {
    final String json =
        createStepFeatureJson(
            "Promote release",
            "octopus.promote.release",
            createProp("octopus_connection_id", connectionId),
            createProp("octopus_project_name", projectName),
            createProp("octopus_promotefrom", promoteFrom),
            createProp("octopus_deployto", deployTo),
            createProp("octopus_waitfordeployments", "true"));
    send(
        "POST",
        "/httpAuth/app/rest/buildTypes/" + buildTypeId + "/steps",
        "application/json",
        json);
  }

  /**
   * Adds a Run runbook (octopus.run.runbook) step referencing a connection. Waits for the runbook
   * run so the build fails if the run fails.
   */
  public void addRunRunbookStepUsingConnection(
      final String buildTypeId,
      final String connectionId,
      final String projectName,
      final String runbookName,
      final String runIn)
      throws Exception {
    final String json =
        createStepFeatureJson(
            "Run runbook",
            "octopus.run.runbook",
            createProp("octopus_connection_id", connectionId),
            createProp("octopus_project_name", projectName),
            createProp("octopus_runbook_name", runbookName),
            createProp("octopus_deployto", runIn),
            createProp("octopus_waitfordeployments", "true"));
    send(
        "POST",
        "/httpAuth/app/rest/buildTypes/" + buildTypeId + "/steps",
        "application/json",
        json);
  }

  /** Lists the names of a finished build's artifacts (top-level children). */
  public String listBuildArtifacts(final String buildId) throws Exception {
    return send(
            "GET", "/httpAuth/app/rest/builds/id:" + buildId + "/artifacts/children", null, null)
        .body();
  }

  /** Queues a build; returns its id. */
  public String triggerBuild(final String buildTypeId) throws Exception {
    final Http.Response resp =
        send(
            "POST",
            "/httpAuth/app/rest/buildQueue",
            "application/json",
            "{\"buildType\":{\"id\":\"" + buildTypeId + "\"}}");
    final Matcher m = Pattern.compile("\"id\"\\s*:\\s*(\\d+)").matcher(resp.body());
    if (!m.find()) {
      throw new IllegalStateException("no build id in: " + resp.body());
    }
    return m.group(1);
  }

  /** Polls until the build is finished; returns its status (e.g. SUCCESS, FAILURE). */
  public String waitForBuildFinished(final String buildId, final Duration timeout)
      throws Exception {
    final long deadline = System.currentTimeMillis() + timeout.toMillis();
    String body = "";
    while (System.currentTimeMillis() < deadline) {
      body = send("GET", "/httpAuth/app/rest/builds/id:" + buildId, null, null).body();
      if (body.contains("\"state\":\"finished\"")) {
        final Matcher m = Pattern.compile("\"status\"\\s*:\\s*\"([A-Z]+)\"").matcher(body);
        return m.find() ? m.group(1) : "UNKNOWN";
      }
      TimeUnit.SECONDS.sleep(5);
    }
    throw new IllegalStateException(
        "Build " + buildId + " did not finish within " + timeout + ". Last state: " + body);
  }

  /** Lists a build's hidden artifacts (those under {@code .teamcity}) at the given path. */
  public String listHiddenBuildArtifacts(final String buildId, final String path) throws Exception {
    return send(
            "GET",
            "/httpAuth/app/rest/builds/id:"
                + buildId
                + "/artifacts/children/"
                + path
                + "?locator=hidden:true",
            null,
            null)
        .body();
  }

  /** The details of each problem a build reported. */
  public List<String> buildProblemDetails(final String buildId) throws Exception {
    final String body =
        send(
                "GET",
                "/httpAuth/app/rest/problemOccurrences?locator=build:(id:"
                    + buildId
                    + ")&fields=problemOccurrence(details)",
                null,
                null)
            .body();
    final List<String> details = new ArrayList<>();
    final JsonArray occurrences =
        JsonParser.parseString(body).getAsJsonObject().getAsJsonArray("problemOccurrence");
    if (occurrences != null) {
      for (final JsonElement occurrence : occurrences) {
        final JsonElement detail = occurrence.getAsJsonObject().get("details");
        details.add(detail == null || detail.isJsonNull() ? "" : detail.getAsString());
      }
    }
    return details;
  }

  public String downloadBuildLog(final String buildId) throws Exception {
    return send("GET", "/httpAuth/downloadBuildLog.html?buildId=" + buildId, null, null).body();
  }

  // --- agents -------------------------------------------------------------

  public void authorizeAllAgents() throws Exception {
    final long deadline = System.currentTimeMillis() + Duration.ofMinutes(3).toMillis();
    while (System.currentTimeMillis() < deadline) {
      final String body =
          send("GET", "/httpAuth/app/rest/agents?locator=authorized:false", null, null).body();
      final Matcher m = Pattern.compile("\"id\"\\s*:\\s*(\\d+)").matcher(body);
      if (m.find()) {
        final String agentId = m.group(1);
        // The /authorized field endpoint replies in text/plain, so we must accept text/plain —
        // asking for application/json gets a 406. Verify the status so a failed authorization
        // doesn't pass silently (otherwise the agent stays unauthorized and never goes idle).
        final Http.Response authorized =
            request(
                "PUT",
                baseUrl + "/httpAuth/app/rest/agents/id:" + agentId + "/authorized",
                "text/plain",
                "text/plain",
                "true");
        if (authorized.statusCode() < 200 || authorized.statusCode() >= 300) {
          throw new IllegalStateException(
              "Authorizing agent "
                  + agentId
                  + " failed: "
                  + authorized.statusCode()
                  + ": "
                  + authorized.body());
        }
        return;
      }
      TimeUnit.SECONDS.sleep(5);
    }
    throw new IllegalStateException("No unauthorized agent appeared");
  }

  public void waitForAgentIdle() throws Exception {
    final long deadline = System.currentTimeMillis() + Duration.ofMinutes(5).toMillis();
    while (System.currentTimeMillis() < deadline) {
      final String body =
          send(
                  "GET",
                  "/httpAuth/app/rest/agents?locator=authorized:true,connected:true,enabled:true",
                  null,
                  null)
              .body();
      if (body.contains("\"id\"")) {
        return;
      }
      TimeUnit.SECONDS.sleep(5);
    }
    throw new IllegalStateException("No idle agent appeared");
  }
}
