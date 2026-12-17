package octopus.teamcity.e2e.test;

import static org.assertj.core.api.Assertions.assertThat;

import octopus.teamcity.e2e.dsl.OctopusTeamCityStack;
import octopus.teamcity.e2e.dsl.SharedStack;
import octopus.teamcity.e2e.dsl.TeamCityRest;
import org.junit.jupiter.api.Test;

/** The JetBrains OIDC stack runs TeamCity 2025.11.1 with both OIDC plugins loaded beside ours. */
class JetBrainsOidcStackE2ETest {

  @Test
  void serverRunsTheJetBrainsOidcPluginBesideOurs() throws Exception {
    try (final OctopusTeamCityStack stack = SharedStack.jetBrainsOidc()) {
      final TeamCityRest rest = stack.rest();

      assertThat(rest.serverVersion()).startsWith("2025.11.1");
      assertThat(rest.listPluginNames())
          .contains("\"name\":\"oidc-jwt\"")
          .contains("\"name\":\"Octopus.TeamCity\"");
    }
  }
}
