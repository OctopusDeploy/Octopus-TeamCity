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
 * Detects the JetBrains OIDC JWT plugin by its {@value
 * ConnectionPropertyNames#OIDC_JWT_BUILD_FEATURE_TYPE} build feature among the registered
 * extensions. A plugin that is not installed, or is disabled, registers no such feature.
 */
final class OidcJwtPlugin {
  private OidcJwtPlugin() {}

  static boolean isInstalled(@Nullable final ExtensionHolder extensionHolder) {
    if (extensionHolder == null) {
      return false;
    }
    for (final BuildFeature feature : extensionHolder.getExtensions(BuildFeature.class)) {
      if (ConnectionPropertyNames.OIDC_JWT_BUILD_FEATURE_TYPE.equals(feature.getType())) {
        return true;
      }
    }
    return false;
  }
}
