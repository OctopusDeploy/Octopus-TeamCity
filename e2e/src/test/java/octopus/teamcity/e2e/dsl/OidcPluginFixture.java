package octopus.teamcity.e2e.dsl;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Resolves the teamcity-oidc-plugin zip the e2e stack installs alongside our plugin.
 *
 * <p>By default it downloads the <em>latest</em> public release from GitHub on demand, caching it
 * by version under the temp dir so repeated runs reuse it. Set the {@code OIDC_PLUGIN_ZIP}
 * environment variable to a local zip to skip the download (offline runs, or to pin a specific
 * version).
 */
public final class OidcPluginFixture {

  private OidcPluginFixture() {}

  /** Local path to the OIDC plugin zip, downloading the latest release on demand if needed. */
  public static Path resolve() throws IOException {
    return GitHubReleaseZip.resolve(
        "OIDC_PLUGIN_ZIP",
        "OctopusDeploy/teamcity-oidc-plugin",
        name -> name.endsWith(".zip"),
        "octopus-tc-oidc-plugin");
  }
}
