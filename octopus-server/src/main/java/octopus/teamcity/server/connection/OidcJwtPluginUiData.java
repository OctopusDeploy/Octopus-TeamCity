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

/**
 * Tells the connection edit form whether the JetBrains OIDC JWT plugin is installed, by looking for
 * its {@value ConnectionPropertyNames#OIDC_JWT_BUILD_FEATURE_TYPE} build feature among the
 * registered extensions. Follows the {@link OctopusConnectionUiData} static-accessor pattern.
 */
public class OidcJwtPluginUiData {
  private static volatile ExtensionHolder extensionHolder;

  @SuppressWarnings(
      "StaticAssignmentInConstructor") // JSPs have no Spring context; capture statically.
  public OidcJwtPluginUiData(final ExtensionHolder extensionHolder) {
    OidcJwtPluginUiData.extensionHolder = extensionHolder;
  }

  public static boolean isInstalled() {
    final ExtensionHolder holder = extensionHolder;
    if (holder == null) {
      return false;
    }
    for (final BuildFeature feature : holder.getExtensions(BuildFeature.class)) {
      if (ConnectionPropertyNames.OIDC_JWT_BUILD_FEATURE_TYPE.equals(feature.getType())) {
        return true;
      }
    }
    return false;
  }
}
