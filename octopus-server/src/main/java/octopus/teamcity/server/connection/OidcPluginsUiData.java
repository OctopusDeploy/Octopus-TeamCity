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

/**
 * Tells the JSPs which OIDC plugins are installed. Follows the {@link OctopusConnectionUiData}
 * static-accessor pattern.
 */
public class OidcPluginsUiData {
  private static volatile ExtensionHolder extensionHolder;

  @SuppressWarnings(
      "StaticAssignmentInConstructor") // JSPs have no Spring context; capture statically.
  public OidcPluginsUiData(final ExtensionHolder extensionHolder) {
    OidcPluginsUiData.extensionHolder = extensionHolder;
  }

  public static boolean isOctopusOidcInstalled() {
    return OidcPlugins.isOctopusOidcInstalled(extensionHolder);
  }

  public static boolean isJetBrainsOidcJwtInstalled() {
    return OidcPlugins.isJetBrainsOidcJwtInstalled(extensionHolder);
  }
}
