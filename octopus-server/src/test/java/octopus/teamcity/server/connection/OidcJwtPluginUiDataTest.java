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

import java.lang.reflect.Field;
import java.util.Arrays;

import jetbrains.buildServer.ExtensionHolder;
import jetbrains.buildServer.serverSide.BuildFeature;
import octopus.teamcity.common.connection.ConnectionPropertyNames;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class OidcJwtPluginUiDataTest {

  @AfterEach
  void forgetTheBean() throws ReflectiveOperationException {
    final Field field = OidcJwtPluginUiData.class.getDeclaredField("extensionHolder");
    field.setAccessible(true);
    field.set(null, null);
  }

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
    new OidcJwtPluginUiData(holderWith(other, jwt));

    assertThat(OidcJwtPluginUiData.isInstalled()).isTrue();
  }

  @Test
  void notInstalledWhenOnlyOtherBuildFeaturesAreRegistered() {
    final BuildFeature other = featureOfType("other");
    final BuildFeature oidcPlugin = featureOfType("oidc-plugin");
    new OidcJwtPluginUiData(holderWith(other, oidcPlugin));

    assertThat(OidcJwtPluginUiData.isInstalled()).isFalse();
  }

  @Test
  void notInstalledWhenNoBuildFeaturesAreRegistered() {
    new OidcJwtPluginUiData(holderWith());

    assertThat(OidcJwtPluginUiData.isInstalled()).isFalse();
  }

  @Test
  void notInstalledBeforeTheBeanIsConstructed() {
    assertThat(OidcJwtPluginUiData.isInstalled()).isFalse();
  }
}
