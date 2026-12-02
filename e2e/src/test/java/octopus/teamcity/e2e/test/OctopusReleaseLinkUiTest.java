package octopus.teamcity.e2e.test;

import static org.assertj.core.api.Assertions.assertThat;

import com.octopus.sdk.api.ProjectApi;
import com.octopus.sdk.api.ReleaseApi;
import com.octopus.sdk.domain.Project;
import com.octopus.sdk.domain.Release;
import com.octopus.sdk.http.OctopusClient;
import com.octopus.sdk.model.space.SpaceHome;

import java.time.Duration;
import java.util.Collections;
import java.util.List;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.LoadState;
import octopus.teamcity.e2e.dsl.OctopusProvisioner;
import octopus.teamcity.e2e.dsl.OctopusTeamCityStack;
import octopus.teamcity.e2e.dsl.PlaywrightUi;
import octopus.teamcity.e2e.dsl.SharedStack;
import octopus.teamcity.e2e.dsl.TeamCityRest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * The server half of the release link: a build that created a release links to it. Only a browser
 * can prove this end of it — that the Overview and summary extensions are registered, their JSP
 * resolves, and they find the summary the agent published as a hidden artifact.
 *
 * <p>Both surfaces are checked: the Overview tab of the current UI, and the build summary of the
 * classic build page. A chain build that depends on the build that created the release links to it
 * too.
 */
class OctopusReleaseLinkUiTest {

  private static final String OCTOPUS_PROJECT = "ReleaseLinkIT";
  private static final String RELEASE_VERSION = "2.0.0";

  private OctopusProvisioner octopusProvisioner;
  private String projectId;

  @Test
  void buildOverviewLinksToTheReleaseTheBuildCreated() throws Exception {
    try (final OctopusTeamCityStack stack = SharedStack.full()) {
      final OctopusClient client = stack.octopusClient();
      final SpaceHome spaceHome = stack.spaceHome(client);

      octopusProvisioner =
          new OctopusProvisioner(
              client, spaceHome, stack.octopusUrlForHost(), stack.octopusApiKey());
      projectId =
          octopusProvisioner.ensureProjectWithServerScriptStep(
              OCTOPUS_PROJECT, Collections.emptyList());

      final TeamCityRest tc = stack.rest();
      tc.createProject("RelLinkUiIT", "Release link UI IT");
      final String connectionId =
          tc.createOctopusConnection(
              "RelLinkUiIT",
              "IT Octopus",
              stack.octopusUrlForContainers(),
              stack.octopusApiKey(),
              OctopusTeamCityStack.DEFAULT_SPACE_NAME);
      tc.createBuildType("RelLinkUiIT_Create", "Create release", "RelLinkUiIT");
      tc.addCreateReleaseStepUsingConnection(
          "RelLinkUiIT_Create", connectionId, OCTOPUS_PROJECT, RELEASE_VERSION);
      tc.createCompositeBuildType("RelLinkUiIT_Chain", "Chain", "RelLinkUiIT");
      tc.addSnapshotDependency("RelLinkUiIT_Chain", "RelLinkUiIT_Create");

      // Triggering the chain runs the Create release build as its dependency.
      final String chainBuildId = tc.triggerBuild("RelLinkUiIT_Chain");
      tc.waitForBuildFinished(chainBuildId, Duration.ofMinutes(5));
      final String buildId = tc.latestBuildId("RelLinkUiIT_Create");
      final String status = tc.waitForBuildFinished(buildId, Duration.ofMinutes(1));
      assertThat(status)
          .withFailMessage("Build did not succeed. Log:\n%s", tc.downloadBuildLog(buildId))
          .isEqualTo("SUCCESS");

      final Project project =
          ProjectApi.create(client, spaceHome)
              .getByName(OCTOPUS_PROJECT)
              .orElseThrow(() -> new AssertionError("Project " + OCTOPUS_PROJECT + " not found"));
      final List<Release> releases = ReleaseApi.create(client, spaceHome).getAll();
      final Release created =
          releases.stream()
              .filter(r -> project.getProperties().getId().equals(r.getProperties().getProjectId()))
              .filter(r -> RELEASE_VERSION.equals(r.getProperties().getVersion()))
              .findFirst()
              .orElseThrow(
                  () -> new AssertionError("Release " + RELEASE_VERSION + " not found in Octopus"));
      final String expectedLink =
          stack.octopusUrlForContainers() + created.getProperties().getWebLink();

      PlaywrightUi.withLoggedInPage(
          stack,
          page -> {
            page.navigate(
                stack.tcBaseUrl()
                    + "/buildConfiguration/RelLinkUiIT_Create/"
                    + buildId
                    + "?buildTab=overview");
            page.waitForLoadState(LoadState.NETWORKIDLE);

            assertThat(page.locator(".octopusRelease a").first().getAttribute("href"))
                .isEqualTo(expectedLink);
            assertLogoLoads(page);
            assertThat(page.locator(".octopusRelease").first().innerText())
                .contains(OCTOPUS_PROJECT + " release:");

            // The classic build page, where the same link also sits in the build's summary.
            page.navigate(
                stack.tcBaseUrl()
                    + "/viewLog.html?tab=buildResultsDiv&buildId="
                    + buildId
                    + "&buildTypeId=RelLinkUiIT_Create&fromSakuraUI=true");
            page.waitForLoadState(LoadState.NETWORKIDLE);

            assertThat(page.locator(".octopusRelease a").first().getAttribute("href"))
                .isEqualTo(expectedLink);
            assertLogoLoads(page);
            assertThat(page.locator(".octopusRelease").first().innerText())
                .contains(OCTOPUS_PROJECT);

            page.navigate(
                stack.tcBaseUrl()
                    + "/buildConfiguration/RelLinkUiIT_Chain/"
                    + chainBuildId
                    + "?buildTab=overview");
            page.waitForLoadState(LoadState.NETWORKIDLE);

            assertThat(page.locator(".octopusRelease a").first().getAttribute("href"))
                .isEqualTo(expectedLink);
          });
    }
  }

  private static void assertLogoLoads(final Page page) {
    final Object width =
        page.locator(".octopusRelease img")
            .first()
            .evaluate(
                "img => img.complete ? img.naturalWidth : new Promise(resolve => {"
                    + " img.onload = () => resolve(img.naturalWidth);"
                    + " img.onerror = () => resolve(0); })");
    assertThat(((Number) width).intValue())
        .withFailMessage("The Octopus logo beside the release did not load")
        .isPositive();
  }

  @AfterEach
  void deleteOctopusProject() throws Exception {
    if (projectId != null) {
      octopusProvisioner.deleteProject(projectId);
    }
  }
}
