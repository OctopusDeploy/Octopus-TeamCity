/*
 * Copyright (c) Octopus Deploy and contributors. All rights reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use
 *  these files except in compliance with the License. You may obtain a copy of the
 * License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed
 * under the License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR
 * CONDITIONS OF ANY KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations under the License.
 */

package octopus.teamcity.server.connection;

import static octopus.teamcity.server.connection.OidcPluginInstallation.extensionHolderWith;
import static org.assertj.core.api.Assertions.assertThat;

import jetbrains.buildServer.ExtensionHolder;
import octopus.teamcity.common.connection.ConnectionPropertyNames;
import org.junit.jupiter.api.Test;

class OidcPluginsTest {

  @Test
  void eachPluginIsDetectedByItsOwnBuildFeature() {
    final ExtensionHolder octopusOnly =
        extensionHolderWith("other", ConnectionPropertyNames.OIDC_BUILD_FEATURE_TYPE);
    final ExtensionHolder jetBrainsOnly =
        extensionHolderWith("other", ConnectionPropertyNames.OIDC_JWT_BUILD_FEATURE_TYPE);

    assertThat(OidcPlugins.isOctopusOidcInstalled(octopusOnly)).isTrue();
    assertThat(OidcPlugins.isJetBrainsOidcJwtInstalled(octopusOnly)).isFalse();
    assertThat(OidcPlugins.isOctopusOidcInstalled(jetBrainsOnly)).isFalse();
    assertThat(OidcPlugins.isJetBrainsOidcJwtInstalled(jetBrainsOnly)).isTrue();
  }

  @Test
  void neitherIsInstalledWhenNoBuildFeaturesAreRegistered() {
    final ExtensionHolder empty = extensionHolderWith();

    assertThat(OidcPlugins.isOctopusOidcInstalled(empty)).isFalse();
    assertThat(OidcPlugins.isJetBrainsOidcJwtInstalled(empty)).isFalse();
  }

  @Test
  void neitherIsInstalledWithoutAnExtensionHolder() {
    assertThat(OidcPlugins.isOctopusOidcInstalled(null)).isFalse();
    assertThat(OidcPlugins.isJetBrainsOidcJwtInstalled(null)).isFalse();
  }
}
