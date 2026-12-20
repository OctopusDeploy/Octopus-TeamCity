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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Arrays;

import jetbrains.buildServer.ExtensionHolder;
import jetbrains.buildServer.serverSide.BuildFeature;
import octopus.teamcity.common.connection.ConnectionPropertyNames;
import org.junit.jupiter.api.Test;

class OidcJwtPluginTest {

  private static BuildFeature featureOfType(final String type) {
    final BuildFeature feature = mock(BuildFeature.class);
    when(feature.getType()).thenReturn(type);
    return feature;
  }

  private static ExtensionHolder holderWith(final BuildFeature... features) {
    final ExtensionHolder extensionHolder = mock(ExtensionHolder.class);
    when(extensionHolder.getExtensions(BuildFeature.class)).thenReturn(Arrays.asList(features));
    return extensionHolder;
  }

  @Test
  void installedWhenTheBuildFeatureTypeIsRegistered() {
    final BuildFeature other = featureOfType("other");
    final BuildFeature jwt = featureOfType(ConnectionPropertyNames.OIDC_JWT_BUILD_FEATURE_TYPE);

    assertThat(OidcJwtPlugin.isInstalled(holderWith(other, jwt))).isTrue();
  }

  @Test
  void notInstalledWhenOnlyOtherBuildFeaturesAreRegistered() {
    final BuildFeature other = featureOfType("other");
    final BuildFeature oidcPlugin = featureOfType("oidc-plugin");

    assertThat(OidcJwtPlugin.isInstalled(holderWith(other, oidcPlugin))).isFalse();
  }

  @Test
  void notInstalledWhenNoBuildFeaturesAreRegistered() {
    assertThat(OidcJwtPlugin.isInstalled(holderWith())).isFalse();
  }

  @Test
  void notInstalledWithoutAnExtensionHolder() {
    assertThat(OidcJwtPlugin.isInstalled(null)).isFalse();
  }
}
