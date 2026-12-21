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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.servlet.http.HttpServletRequest;

import jetbrains.buildServer.serverSide.ProjectManager;
import jetbrains.buildServer.serverSide.SBuildFeatureDescriptor;
import jetbrains.buildServer.serverSide.SBuildType;
import jetbrains.buildServer.serverSide.SProject;
import jetbrains.buildServer.serverSide.oauth.OAuthConnectionDescriptor;
import jetbrains.buildServer.users.SUser;
import jetbrains.buildServer.web.openapi.PluginDescriptor;
import jetbrains.buildServer.web.util.SessionUser;
import octopus.teamcity.common.connection.ConnectionPropertyNames;
import org.jetbrains.annotations.NotNull;

/**
 * Exposes the available Octopus connections to the step edit JSPs via a static accessor.
 *
 * <p>TeamCity renders a runner's parameter form by server-side including the JSP returned from
 * {@code getEditRunnerParamsJspFilePath()}. A controller registered at that path is not reliably
 * invoked for that include, so — like the teamcity-oidc-plugin — the JSP itself pulls the data it
 * needs through this static accessor. A Spring bean of this type captures the collaborators into
 * static fields at startup so the JSP (which has no Spring context) can reach them.
 */
public class OctopusConnectionUiData {
  private static final ConnectionPropertyNames CONNECTION_KEYS = new ConnectionPropertyNames();

  private static volatile OctopusConnectionsManager connectionsManager;
  private static volatile ProjectManager projectManager;
  private static volatile PluginDescriptor pluginDescriptor;

  @SuppressWarnings(
      "StaticAssignmentInConstructor") // JSPs have no Spring context; capture statically.
  public OctopusConnectionUiData(
      final OctopusConnectionsManager connectionsManager,
      final ProjectManager projectManager,
      final PluginDescriptor pluginDescriptor) {
    OctopusConnectionUiData.connectionsManager = connectionsManager;
    OctopusConnectionUiData.projectManager = projectManager;
    OctopusConnectionUiData.pluginDescriptor = pluginDescriptor;
  }

  /**
   * Connections available to the current user ({@code id}, {@code displayName}, {@code url}, {@code
   * space}) for the JSP. API key is deliberately not included.
   */
  @NotNull
  public static List<Map<String, String>> availableConnections(final HttpServletRequest request) {
    return availableConnections(SessionUser.getUser(request), currentBuildType(request));
  }

  /** As {@link #availableConnections(HttpServletRequest)} but for an already-resolved user. */
  static List<Map<String, String>> availableConnections(final SUser user) {
    return availableConnections(user, null);
  }

  static List<Map<String, String>> availableConnections(
      final SUser user, final SBuildType buildType) {
    final List<Map<String, String>> result = new ArrayList<>();
    if (user == null || connectionsManager == null) {
      return result;
    }

    final SProject project = buildType == null ? null : buildType.getProject();

    for (final OAuthConnectionDescriptor descriptor :
        connectionsManager.listAvailableConnections(user)) {
      final Map<String, String> params = descriptor.getParameters();
      final Map<String, String> view = new HashMap<>();
      view.put("id", descriptor.getId());
      view.put("displayName", descriptor.getConnectionDisplayName());
      view.put("url", params.getOrDefault(CONNECTION_KEYS.getServerUrlPropertyName(), ""));
      view.put("space", params.getOrDefault(CONNECTION_KEYS.getSpaceNamePropertyName(), ""));
      view.put("spaceId", params.getOrDefault(CONNECTION_KEYS.getSpaceIdPropertyName(), ""));

      final String apiKeySource =
          params.getOrDefault(CONNECTION_KEYS.getApiKeySourcePropertyName(), "");
      final boolean isOidc = ConnectionPropertyNames.API_KEY_SOURCE_OIDC.equals(apiKeySource);
      String connectorTokenVariable = "";
      OidcFeatureWarningEvaluator.Warning warning = OidcFeatureWarningEvaluator.Warning.NONE;
      if (isOidc && buildType != null) {
        final String oidcConnectionId =
            params.getOrDefault(CONNECTION_KEYS.getOidcConnectionIdPropertyName(), "");
        connectorTokenVariable = connectorTokenVariable(project, oidcConnectionId);
        warning =
            OidcPluginsUiData.isOctopusOidcInstalled()
                ? OidcFeatureWarningEvaluator.evaluate(
                    apiKeySource,
                    oidcConnectionId,
                    connectorTokenVariable,
                    collectOidcFeatures(buildType))
                : OidcFeatureWarningEvaluator.Warning.PLUGIN_MISSING;
      }
      String warningValue = warning.attributeValue();
      String serviceAccountId = "";
      if (ConnectionPropertyNames.API_KEY_SOURCE_OIDC_JWT.equals(apiKeySource)) {
        serviceAccountId =
            params.getOrDefault(CONNECTION_KEYS.getOidcServiceAccountIdPropertyName(), "").trim();
        if (buildType != null) {
          warningValue = oidcJwtWarning(buildType, serviceAccountId);
        }
      }
      view.put("oidcWarning", warningValue);
      view.put("oidcServiceAccountId", serviceAccountId);
      view.put(
          "oidcExpectedTokenVariable",
          isOidc ? OidcFeatureWarningEvaluator.expectedTokenVariable(connectorTokenVariable) : "");
      result.add(view);
    }
    return result;
  }

  /**
   * The form reads feature parameters unresolved; an audience that is a parameter reference is only
   * known at build start, and gets no warning here.
   */
  private static String oidcJwtWarning(final SBuildType buildType, final String serviceAccountId) {
    if (!OidcPluginsUiData.isJetBrainsOidcJwtInstalled()) {
      return OidcJwtFeatureMatcher.Outcome.PLUGIN_MISSING.attributeValue();
    }
    final List<Map<String, String>> featureParameters = new ArrayList<>();
    for (final SBuildFeatureDescriptor descriptor :
        buildType.getBuildFeaturesOfType(ConnectionPropertyNames.OIDC_JWT_BUILD_FEATURE_TYPE)) {
      if (buildType.isEnabled(descriptor.getId())) {
        featureParameters.add(descriptor.getParameters());
      }
    }
    final OidcJwtFeatureMatcher.Outcome outcome =
        OidcJwtFeatureMatcher.match(serviceAccountId, featureParameters).getOutcome();
    if (outcome == OidcJwtFeatureMatcher.Outcome.AUDIENCE_MISMATCH
        && featureParameters.stream().anyMatch(OctopusConnectionUiData::hasReferencedAudience)) {
      return OidcJwtFeatureMatcher.Outcome.MATCHED.attributeValue();
    }
    return outcome.attributeValue();
  }

  private static boolean hasReferencedAudience(final Map<String, String> featureParameters) {
    final String audiences =
        featureParameters.get(ConnectionPropertyNames.OIDC_JWT_FEATURE_AUDIENCES_PARAM);
    return audiences != null && audiences.contains("%");
  }

  private static List<OidcFeatureWarningEvaluator.BuildFeature> collectOidcFeatures(
      final SBuildType buildType) {
    final List<OidcFeatureWarningEvaluator.BuildFeature> features = new ArrayList<>();
    for (final SBuildFeatureDescriptor descriptor :
        buildType.getBuildFeaturesOfType(ConnectionPropertyNames.OIDC_BUILD_FEATURE_TYPE)) {
      final Map<String, String> params = descriptor.getParameters();
      features.add(
          new OidcFeatureWarningEvaluator.BuildFeature(
              params.getOrDefault(
                  ConnectionPropertyNames.OIDC_BUILD_FEATURE_CONNECTION_ID_PARAM, ""),
              params.getOrDefault(ConnectionPropertyNames.OIDC_CONNECTOR_TOKEN_VARIABLE_NAME, "")));
    }
    return features;
  }

  private static String connectorTokenVariable(
      final SProject project, final String oidcConnectionId) {
    if (project == null) {
      return "";
    }
    return connectionsManager
        .resolve(project, oidcConnectionId)
        .map(
            connector ->
                connector
                    .getParameters()
                    .getOrDefault(ConnectionPropertyNames.OIDC_CONNECTOR_TOKEN_VARIABLE_NAME, ""))
        .orElse("");
  }

  /**
   * URL of the current project's Connections tab (where connections are added). Built relative to
   * the request's context path so the browser resolves it against the host it is actually viewing —
   * avoiding a stale/absolute server root URL (wrong port, {@code init=1}). Falls back to the
   * Connections tab without a project id if the current project cannot be resolved.
   */
  public static String editConnectionUrl(final HttpServletRequest request) {
    final String base = request.getContextPath() + "/admin/editProject.html";
    final String projectExternalId = currentProjectExternalId(request);
    return projectExternalId == null
        ? base + "?tab=oauthConnections"
        : base + "?projectId=" + projectExternalId + "&tab=oauthConnections";
  }

  /**
   * Context-relative URL of the current build configuration's Build Features tab, where the OIDC
   * Identity Token build feature is added. Empty when the build configuration cannot be resolved.
   */
  public static String buildFeaturesUrl(final HttpServletRequest request) {
    final SBuildType buildType = currentBuildType(request);
    if (buildType == null) {
      return "";
    }
    return request.getContextPath()
        + "/admin/editBuildFeatures.html?id=buildType:"
        + buildType.getExternalId();
  }

  /**
   * The project whose form is being edited, for the space picker's permission check.
   *
   * <p>A connection page carries {@code projectId} directly; a step page instead carries {@code
   * id=buildType:...}, so the project is derived from the build type.
   */
  @NotNull
  public static String spacePickerProjectId(final HttpServletRequest request) {
    final String projectId = request.getParameter("projectId");
    if (projectId != null && !projectId.trim().isEmpty()) {
      return projectId.trim();
    }
    final String fromBuildType = currentProjectExternalId(request);
    return fromBuildType == null ? "" : fromBuildType;
  }

  /**
   * The step form's build configuration, so the space picker can resolve credentials as a build of
   * it would. {@code ""} on the connection form and on templates, which have none.
   */
  @NotNull
  public static String spacePickerBuildTypeId(final HttpServletRequest request) {
    final SBuildType buildType = currentBuildType(request);
    return buildType == null ? "" : buildType.getExternalId();
  }

  /**
   * Context-relative URL of the space picker's script. The plugin version is appended so a browser
   * does not keep running a cached copy after the plugin is upgraded.
   */
  @NotNull
  public static String spacePickerScriptUrl(final HttpServletRequest request) {
    if (pluginDescriptor == null) {
      return "";
    }
    final String version = pluginDescriptor.getPluginVersion();
    return request.getContextPath()
        + pluginDescriptor.getPluginResourcesPath("js/spacePicker.js")
        + (version == null ? "" : "?v=" + version);
  }

  private static String currentProjectExternalId(final HttpServletRequest request) {
    final SBuildType buildType = currentBuildType(request);
    return buildType == null ? null : buildType.getProject().getExternalId();
  }

  private static SBuildType currentBuildType(final HttpServletRequest request) {
    if (projectManager == null) {
      return null;
    }
    final String idParam = request.getParameter("id");
    if (idParam == null || !idParam.startsWith("buildType:")) {
      return null;
    }
    return projectManager.findBuildTypeByExternalId(idParam.substring("buildType:".length()));
  }
}
