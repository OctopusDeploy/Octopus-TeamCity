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

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import jetbrains.buildServer.ExtensionHolder;
import jetbrains.buildServer.serverSide.BuildFeature;
import octopus.teamcity.common.connection.ConnectionPropertyNames;

/** Sets which OIDC plugins {@link OidcPluginsUiData} reports as installed. */
final class OidcPluginInstallation {
  private OidcPluginInstallation() {}

  /** Registers the build features of both the Octopus and the JetBrains OIDC plugins. */
  static void markInstalled() {
    markInstalled(
        ConnectionPropertyNames.OIDC_BUILD_FEATURE_TYPE,
        ConnectionPropertyNames.OIDC_JWT_BUILD_FEATURE_TYPE);
  }

  static void markInstalled(final String... buildFeatureTypes) {
    new OidcPluginsUiData(extensionHolderWith(buildFeatureTypes));
  }

  static ExtensionHolder extensionHolderWith(final String... buildFeatureTypes) {
    final List<BuildFeature> features = new ArrayList<>();
    for (final String featureType : buildFeatureTypes) {
      final BuildFeature feature = mock(BuildFeature.class, withSettings().lenient());
      when(feature.getType()).thenReturn(featureType);
      features.add(feature);
    }
    final ExtensionHolder extensionHolder = mock(ExtensionHolder.class, withSettings().lenient());
    when(extensionHolder.getExtensions(BuildFeature.class)).thenReturn(features);
    return extensionHolder;
  }

  static void forget() {
    try {
      final Field field = OidcPluginsUiData.class.getDeclaredField("extensionHolder");
      field.setAccessible(true);
      field.set(null, null);
    } catch (final ReflectiveOperationException exception) {
      throw new IllegalStateException(exception);
    }
  }
}
