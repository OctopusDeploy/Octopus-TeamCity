package octopus.teamcity.e2e.test;

import static org.assertj.core.api.Assertions.assertThat;

import com.octopus.sdk.api.PackageApi;
import com.octopus.sdk.http.OctopusClient;
import com.octopus.sdk.model.packages.PackageResource;
import com.octopus.sdk.model.space.SpaceHome;

import java.time.Duration;
import java.util.List;

import octopus.teamcity.e2e.dsl.OctopusProvisioner;
import octopus.teamcity.e2e.dsl.OctopusTeamCityStack;
import octopus.teamcity.e2e.dsl.SharedStack;
import octopus.teamcity.e2e.dsl.TeamCityRest;
import org.junit.jupiter.api.Test;

/**
 * The JetBrains {@code oidc-jwt} credential source end to end: the connection stores only the
 * Octopus service account id, and the build authenticates with the token of the "OIDC Token (in
 * build parameters)" build feature whose sole audience is that id.
 */
class OctopusJetBrainsOidcPushE2ETest {

  private static final String PACKAGE_ID = "jetbrainsoidc.example";
  private static final String PACKAGE_VERSION = "1.0.0";
  private static final String TOKEN_PARAMETER = "octopus.oidc.token";
  private static final String ISSUER = OctopusTeamCityStack.ROOT_URL + "/app/oidc-jwt";
  // Any well-formed id: these builds fail at build start, before Octopus is contacted.
  private static final String UNUSED_SERVICE_ACCOUNT_ID = "b1a6f20f-0ec7-4e9a-938e-db800f945b37";

  @Test
  void connectionAuthenticatesWithTheMatchingFeaturesToken() throws Exception {
    try (final OctopusTeamCityStack stack = SharedStack.jetBrainsOidc()) {
      final OctopusClient client = stack.octopusClient();
      final TeamCityRest rest = stack.rest();
      rest.createProject("JbOidcPushIT", "JetBrains OIDC Push IT");
      final String serviceAccountId =
          OctopusProvisioner.createOidcServiceAccount(
              stack.octopusUrlForHost(),
              stack.octopusApiKey(),
              "jetbrains-oidc-push-it",
              ISSUER,
              "*:" + rest.projectInternalId("JbOidcPushIT") + ":*");
      final String connectionId =
          rest.createOctopusConnectionWithOidcJwt(
              "JbOidcPushIT",
              "IT JetBrains OIDC Octopus",
              stack.octopusUrlForContainers(),
              serviceAccountId,
              OctopusTeamCityStack.DEFAULT_SPACE_NAME);
      rest.createBuildType("JbOidcPushIT_Push", "Pack and push via JetBrains OIDC", "JbOidcPushIT");
      rest.addJetBrainsOidcFeature("JbOidcPushIT_Push", serviceAccountId, TOKEN_PARAMETER);
      rest.addCommandLineStep(
          "JbOidcPushIT_Push",
          "Create source",
          "mkdir -p topack && printf 'hi' > topack/readme.txt");
      rest.addPackStep("JbOidcPushIT_Push", PACKAGE_ID, "zip", PACKAGE_VERSION, "topack", "packed");
      rest.addPushStepUsingConnection(
          "JbOidcPushIT_Push",
          connectionId,
          "packed/" + PACKAGE_ID + "." + PACKAGE_VERSION + ".zip");

      final String buildId = rest.triggerBuild("JbOidcPushIT_Push");
      final String status = rest.waitForBuildFinished(buildId, Duration.ofMinutes(6));
      final String log = rest.downloadBuildLog(buildId);

      assertThat(status)
          .withFailMessage("Build did not succeed. Log:\n%s", log)
          .isEqualTo("SUCCESS");

      final SpaceHome spaceHome = stack.spaceHome(client);
      final List<PackageResource> packages = PackageApi.create(client, spaceHome).getAll();
      assertThat(packages)
          .withFailMessage(
              "Package %s %s not found in the built-in feed", PACKAGE_ID, PACKAGE_VERSION)
          .anyMatch(
              resource ->
                  PACKAGE_ID.equals(resource.getPackageId())
                      && PACKAGE_VERSION.equals(resource.getVersion()));

      // Every JWT starts with "eyJ", the base64 of its header's opening '{"'.
      assertThat(log).contains("--id-token SECRET").doesNotContain("eyJ");
    }
  }

  @Test
  void buildWithoutAMatchingFeatureFailsAtStart() throws Exception {
    try (final OctopusTeamCityStack stack = SharedStack.jetBrainsOidc()) {
      final TeamCityRest rest = stack.rest();
      final String buildTypeId =
          createPushBuild(stack, "JbOidcMismatchIT", "JetBrains OIDC Mismatch IT");
      rest.addJetBrainsOidcFeature(buildTypeId, "https://other.example.com", TOKEN_PARAMETER);

      final String buildId = rest.triggerBuild(buildTypeId);

      assertThat(rest.waitForBuildFinished(buildId, Duration.ofMinutes(6))).isEqualTo("FAILURE");
      assertThat(rest.buildProblemDetails(buildId))
          .anyMatch(
              details ->
                  details.contains(
                      "no \"OIDC Token (in build parameters)\" build feature has the service"
                          + " account id"));
    }
  }

  @Test
  void buildWhoseMatchingFeatureIsDisabledFailsAtStart() throws Exception {
    try (final OctopusTeamCityStack stack = SharedStack.jetBrainsOidc()) {
      final TeamCityRest rest = stack.rest();
      final String buildTypeId =
          createPushBuild(stack, "JbOidcDisabledIT", "JetBrains OIDC Disabled IT");
      final String featureId =
          rest.addJetBrainsOidcFeature(buildTypeId, UNUSED_SERVICE_ACCOUNT_ID, TOKEN_PARAMETER);
      rest.disableBuildFeature(buildTypeId, featureId);

      final String buildId = rest.triggerBuild(buildTypeId);

      assertThat(rest.waitForBuildFinished(buildId, Duration.ofMinutes(6))).isEqualTo("FAILURE");
      assertThat(rest.buildProblemDetails(buildId))
          .anyMatch(
              details ->
                  details.contains(
                      "this build has no enabled \"OIDC Token (in build parameters)\" build"
                          + " feature"));
    }
  }

  /**
   * Creates a project with an {@code oidc-jwt} connection and a build configuration that pushes
   * through it; returns the build configuration's id.
   */
  private static String createPushBuild(
      final OctopusTeamCityStack stack, final String projectId, final String projectName)
      throws Exception {
    final TeamCityRest rest = stack.rest();
    rest.createProject(projectId, projectName);
    final String connectionId =
        rest.createOctopusConnectionWithOidcJwt(
            projectId,
            "IT JetBrains OIDC Octopus",
            stack.octopusUrlForContainers(),
            UNUSED_SERVICE_ACCOUNT_ID,
            OctopusTeamCityStack.DEFAULT_SPACE_NAME);
    final String buildTypeId = projectId + "_Push";
    rest.createBuildType(buildTypeId, "Push via JetBrains OIDC", projectId);
    rest.addPushStepUsingConnection(buildTypeId, connectionId, "packed/missing.zip");
    return buildTypeId;
  }
}
