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

import jetbrains.buildServer.ExtensionHolder;
import jetbrains.buildServer.serverSide.BuildFeature;
import octopus.teamcity.common.connection.ConnectionPropertyNames;
import org.jetbrains.annotations.Nullable;

/**
 * Detects the OIDC plugins that issue the tokens Octopus connections use, each by its build feature
 * among the registered extensions. A plugin that is not installed, or is disabled, registers no
 * build feature.
 */
final class OidcPlugins {
  private OidcPlugins() {}

  /** The Octopus teamcity-oidc-plugin, behind the {@code oidc} credential source. */
  static boolean isOctopusOidcInstalled(@Nullable final ExtensionHolder extensionHolder) {
    return hasBuildFeature(extensionHolder, ConnectionPropertyNames.OIDC_BUILD_FEATURE_TYPE);
  }

  /** The JetBrains OIDC JWT plugin, behind the {@code oidc-jwt} credential source. */
  static boolean isJetBrainsOidcJwtInstalled(@Nullable final ExtensionHolder extensionHolder) {
    return hasBuildFeature(extensionHolder, ConnectionPropertyNames.OIDC_JWT_BUILD_FEATURE_TYPE);
  }

  private static boolean hasBuildFeature(
      @Nullable final ExtensionHolder extensionHolder, final String featureType) {
    if (extensionHolder == null) {
      return false;
    }
    for (final BuildFeature feature : extensionHolder.getExtensions(BuildFeature.class)) {
      if (featureType.equals(feature.getType())) {
        return true;
      }
    }
    return false;
  }
}
