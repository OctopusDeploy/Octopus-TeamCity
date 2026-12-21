package octopus.teamcity.e2e.test;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import octopus.teamcity.e2e.dsl.OctopusTeamCityStack;
import octopus.teamcity.e2e.dsl.SharedStack;
import octopus.teamcity.e2e.dsl.TeamCityRest;
import org.junit.jupiter.api.Test;

/**
 * Build start for a connection that authenticates through an OIDC Identity Token connector of the
 * teamcity-oidc-plugin: a build with no enabled build feature for that connector fails before any
 * step runs.
 */
class OctopusOidcConnectorBuildStartE2ETest {

  private static final String CONNECTOR_NAME = "IT OIDC Connector";
  private static final String FEATURE_MISSING =
      "has no enabled OIDC Identity Token build feature for its OIDC connector '"
          + CONNECTOR_NAME
          + "'";

  @Test
  void buildWithoutAnOidcIdentityTokenFeatureFailsAtStart() throws Exception {
    try (final OctopusTeamCityStack stack = SharedStack.full()) {
      final TeamCityRest rest = stack.rest();
      final PushBuild pushBuild = createPushBuild(stack, "OidcNoFeatureIT", "OIDC No Feature IT");

      final String buildId = rest.triggerBuild(pushBuild.buildTypeId);

      assertThat(rest.waitForBuildFinished(buildId, Duration.ofMinutes(6))).isEqualTo("FAILURE");
      assertThat(rest.buildProblemDetails(buildId))
          .anyMatch(details -> details.contains(FEATURE_MISSING));
    }
  }

  @Test
  void buildWhoseOidcIdentityTokenFeatureIsDisabledFailsAtStart() throws Exception {
    try (final OctopusTeamCityStack stack = SharedStack.full()) {
      final TeamCityRest rest = stack.rest();
      final PushBuild pushBuild =
          createPushBuild(stack, "OidcDisabledFeatureIT", "OIDC Disabled Feature IT");
      final String featureId =
          rest.addOidcIdentityTokenFeature(pushBuild.buildTypeId, pushBuild.oidcConnectorId);
      rest.disableBuildFeature(pushBuild.buildTypeId, featureId);

      final String buildId = rest.triggerBuild(pushBuild.buildTypeId);

      assertThat(rest.waitForBuildFinished(buildId, Duration.ofMinutes(6))).isEqualTo("FAILURE");
      assertThat(rest.buildProblemDetails(buildId))
          .anyMatch(details -> details.contains(FEATURE_MISSING));
    }
  }

  private static final class PushBuild {
    private final String buildTypeId;
    private final String oidcConnectorId;

    private PushBuild(final String buildTypeId, final String oidcConnectorId) {
      this.buildTypeId = buildTypeId;
      this.oidcConnectorId = oidcConnectorId;
    }
  }

  /**
   * Creates a project with an OIDC connector, an Octopus connection that uses it, and a build
   * configuration that pushes through that connection.
   */
  private static PushBuild createPushBuild(
      final OctopusTeamCityStack stack, final String projectId, final String projectName)
      throws Exception {
    final TeamCityRest rest = stack.rest();
    rest.createProject(projectId, projectName);
    final String oidcConnectorId =
        rest.createOidcConnector(projectId, CONNECTOR_NAME, "ServiceAccounts-123", "jwt.token");
    final String connectionId =
        rest.createOctopusConnectionWithOidc(
            projectId,
            "IT OIDC Octopus",
            stack.octopusUrlForContainers(),
            oidcConnectorId,
            OctopusTeamCityStack.DEFAULT_SPACE_NAME);
    final String buildTypeId = projectId + "_Push";
    rest.createBuildType(buildTypeId, "Push via OIDC", projectId);
    rest.addPushStepUsingConnection(buildTypeId, connectionId, "packed/missing.zip");
    return new PushBuild(buildTypeId, oidcConnectorId);
  }
}
