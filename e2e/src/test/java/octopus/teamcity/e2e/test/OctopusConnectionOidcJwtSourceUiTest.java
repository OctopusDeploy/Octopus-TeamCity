package octopus.teamcity.e2e.test;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.LoadState;
import com.microsoft.playwright.options.SelectOption;
import com.microsoft.playwright.options.WaitForSelectorState;
import com.microsoft.playwright.options.WaitUntilState;
import octopus.teamcity.e2e.dsl.OctopusTeamCityStack;
import octopus.teamcity.e2e.dsl.PlaywrightUi;
import octopus.teamcity.e2e.dsl.SharedStack;
import octopus.teamcity.e2e.dsl.TeamCityRest;
import org.junit.jupiter.api.Test;

/**
 * The connection form and step form for the JetBrains {@code oidc-jwt} credential source, on a
 * TeamCity with that plugin installed.
 */
class OctopusConnectionOidcJwtSourceUiTest {

  private static final String SERVICE_ACCOUNT_ID = "b1a6f20f-0ec7-4e9a-938e-db800f945b37";

  @Test
  void connectionFormOffersTheJetBrainsOidcSourceAndValidatesTheServiceAccountId()
      throws Exception {
    try (final OctopusTeamCityStack stack = SharedStack.jetBrainsOidc()) {
      final TeamCityRest rest = stack.rest();
      rest.createProject("JbOidcUiIT", "JetBrains OIDC UI IT");
      // Makes the form offer the teamcity-oidc-plugin source too, to check the two do not mix.
      rest.createOidcConnector("JbOidcUiIT", "IT OIDC Connector", SERVICE_ACCOUNT_ID, "jwt.token");

      PlaywrightUi.withLoggedInPage(
          stack,
          page -> {
            page.navigate(
                stack.tcBaseUrl()
                    + "/admin/editProject.html?projectId=JbOidcUiIT&tab=oauthConnections");
            page.waitForLoadState(LoadState.NETWORKIDLE);
            page.click("a:has-text(\"Add Connection\")");
            page.locator("#typeSelector").waitFor(new Locator.WaitForOptions().setTimeout(30000));
            page.selectOption("#typeSelector", new SelectOption().setValue("OctopusConnection"));

            final Locator sourceSelect =
                page.locator("#OAuthConnectionDialog #octopusApiKeySource");
            sourceSelect.waitFor(new Locator.WaitForOptions().setTimeout(30000));
            assertThat(sourceSelect.locator("option[value='oidc-jwt']").count()).isEqualTo(1);

            final Locator serviceAccountId =
                page.locator("#OAuthConnectionDialog #octopus_oidc_service_account_id");
            final Locator oidcConnector =
                page.locator("#OAuthConnectionDialog #octopus_oidc_connection_id");
            final Locator apiKeyRow =
                page.locator("#OAuthConnectionDialog tr.octopusApiKeySource-key");

            selectSource(page, "key");
            assertThat(apiKeyRow.isVisible()).isTrue();

            selectSource(page, "oidc");
            assertThat(oidcConnector.isVisible()).isTrue();
            assertThat(serviceAccountId.isVisible()).isFalse();

            selectSource(page, "oidc-jwt");
            assertThat(serviceAccountId.isVisible()).isTrue();
            assertThat(apiKeyRow.isVisible()).isFalse();
            assertThat(oidcConnector.isVisible()).isFalse();

            page.fill("#OAuthConnectionDialog #octopus_host", "https://octopus.example.com");
            serviceAccountId.fill(SERVICE_ACCOUNT_ID.toUpperCase(Locale.ROOT));
            page.locator("#OAuthConnectionDialog input.submitButton").first().click();

            final Locator idError = page.locator("#error_octopus_oidc_service_account_id");
            idError.waitFor(new Locator.WaitForOptions().setTimeout(15000));
            assertThat(idError.textContent().trim())
                .contains(
                    "Service account id must be the id Octopus shows for the service account");
            assertThat(page.locator("#OAuthConnectionDialog").isVisible()).isTrue();
          });
    }
  }

  @Test
  void stepFormWarnsWhenTheBuildConfigurationHasNoMatchingFeature() throws Exception {
    try (final OctopusTeamCityStack stack = SharedStack.jetBrainsOidc()) {
      final TeamCityRest rest = stack.rest();
      rest.createProject("JbOidcStepIT", "JetBrains OIDC Step IT");
      final String connectionId =
          rest.createOctopusConnectionWithOidcJwt(
              "JbOidcStepIT",
              "IT JetBrains OIDC Octopus",
              stack.octopusUrlForContainers(),
              SERVICE_ACCOUNT_ID,
              OctopusTeamCityStack.DEFAULT_SPACE_NAME);
      rest.createBuildType("JbOidcStepIT_Release", "Release", "JbOidcStepIT");
      final String runnerId = rest.addCreateReleaseStep("JbOidcStepIT_Release");
      rest.setStepProperty("JbOidcStepIT_Release", runnerId, "octopus_connection_id", connectionId);

      PlaywrightUi.withLoggedInPage(
          stack,
          page -> {
            page.navigate(
                stack.tcBaseUrl()
                    + "/admin/editRunType.html?id=buildType:JbOidcStepIT_Release&runnerId="
                    + runnerId,
                new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED));
            page.waitForLoadState(LoadState.NETWORKIDLE);

            final Locator warning = page.locator(".octopusOidcJwtFeatureMissing").first();
            warning.waitFor(
                new Locator.WaitForOptions()
                    .setState(WaitForSelectorState.VISIBLE)
                    .setTimeout(15000));
            assertThat(warning.locator(".octopusServiceAccountId").innerText())
                .isEqualTo(SERVICE_ACCOUNT_ID);
          });
    }
  }

  private static void selectSource(final Page page, final String source) {
    page.selectOption(
        "#OAuthConnectionDialog #octopusApiKeySource", new SelectOption().setValue(source));
  }
}
