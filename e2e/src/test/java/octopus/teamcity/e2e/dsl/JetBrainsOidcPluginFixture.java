package octopus.teamcity.e2e.dsl;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Resolves JetBrains' {@code oidc-jwt} plugin zip, which the JetBrains OIDC e2e stack installs
 * alongside our plugin.
 *
 * <p>By default it downloads the {@code oidc-jwt.zip} asset of the <em>latest</em> release of
 * {@code JetBrains/teamcity-oidc-jwt} on demand, caching it by version under the temp dir. Set the
 * {@code JB_OIDC_PLUGIN_ZIP} environment variable to a local zip to skip the download.
 */
public final class JetBrainsOidcPluginFixture {

  private JetBrainsOidcPluginFixture() {}

  /** Local path to {@code oidc-jwt.zip}, downloading the latest release on demand if needed. */
  public static Path resolve() throws IOException {
    return GitHubReleaseZip.resolve(
        "JB_OIDC_PLUGIN_ZIP",
        "JetBrains/teamcity-oidc-jwt",
        "oidc-jwt.zip"::equals,
        "jetbrains-tc-oidc-jwt-plugin");
  }
}
