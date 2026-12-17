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
import java.util.Collections;

import jetbrains.buildServer.ExtensionHolder;
import jetbrains.buildServer.serverSide.BuildFeature;
import octopus.teamcity.common.connection.ConnectionPropertyNames;

/** Sets whether {@link OidcJwtPluginUiData#isInstalled()} reports the JetBrains plugin. */
final class OidcJwtPluginInstallation {
  private OidcJwtPluginInstallation() {}

  static void markInstalled() {
    final BuildFeature feature = mock(BuildFeature.class, withSettings().lenient());
    when(feature.getType()).thenReturn(ConnectionPropertyNames.OIDC_JWT_BUILD_FEATURE_TYPE);
    final ExtensionHolder extensionHolder = mock(ExtensionHolder.class, withSettings().lenient());
    when(extensionHolder.getExtensions(BuildFeature.class))
        .thenReturn(Collections.singletonList(feature));
    new OidcJwtPluginUiData(extensionHolder);
  }

  static void forget() {
    try {
      final Field field = OidcJwtPluginUiData.class.getDeclaredField("extensionHolder");
      field.setAccessible(true);
      field.set(null, null);
    } catch (final ReflectiveOperationException exception) {
      throw new IllegalStateException(exception);
    }
  }
}
