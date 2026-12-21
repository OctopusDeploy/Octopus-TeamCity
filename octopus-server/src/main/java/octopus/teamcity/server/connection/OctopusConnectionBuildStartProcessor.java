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

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import com.intellij.openapi.diagnostic.Logger;
import jetbrains.buildServer.BuildProblemData;
import jetbrains.buildServer.ExtensionHolder;
import jetbrains.buildServer.log.Loggers;
import jetbrains.buildServer.serverSide.BuildStartContext;
import jetbrains.buildServer.serverSide.BuildStartContextProcessor;
import jetbrains.buildServer.serverSide.SBuildFeatureDescriptor;
import jetbrains.buildServer.serverSide.SBuildType;
import jetbrains.buildServer.serverSide.SProject;
import jetbrains.buildServer.serverSide.SRunnerContext;
import jetbrains.buildServer.serverSide.SRunningBuild;
import jetbrains.buildServer.serverSide.oauth.OAuthConnectionDescriptor;
import jetbrains.buildServer.util.StringUtil;
import octopus.teamcity.common.OctopusConstants;
import octopus.teamcity.common.connection.ConnectionPropertyNames;

public class OctopusConnectionBuildStartProcessor implements BuildStartContextProcessor {
  private static final OctopusConstants CONSTANTS = new OctopusConstants();
  private static final ConnectionPropertyNames CONNECTION_KEYS = new ConnectionPropertyNames();
  // Runner types that carry Octopus server credentials and therefore support connections.
  // Deliberately excludes PACK_PACKAGE (local packaging only, no server connection) and
  // GENERIC (isn't a registered run type for some reason?).
  private static final Set<String> OCTOPUS_RUNNER_TYPES =
      new HashSet<>(
          Arrays.asList(
              OctopusConstants.CREATE_RELEASE_RUNNER_TYPE,
              OctopusConstants.DEPLOY_RELEASE_RUNNER_TYPE,
              OctopusConstants.PROMOTE_RELEASE_RUNNER_TYPE,
              OctopusConstants.RUN_RUNBOOK_RUNNER_TYPE,
              OctopusConstants.PUSH_PACKAGE_RUNNER_TYPE,
              OctopusConstants.METADATA_RUNNER_TYPE));

  private final Logger logger = Loggers.SERVER;
  private final ExtensionHolder extensionHolder;
  private final OctopusConnectionsManager connectionsManager;

  public OctopusConnectionBuildStartProcessor(
      final ExtensionHolder extensionHolder, final OctopusConnectionsManager connectionsManager) {
    this.extensionHolder = extensionHolder;
    this.connectionsManager = connectionsManager;
    extensionHolder.registerExtension(
        BuildStartContextProcessor.class, this.getClass().getName(), this);
  }

  @Override
  public void updateParameters(final BuildStartContext buildStartContext) {
    final SBuildType buildType = buildStartContext.getBuild().getBuildType();
    final SProject project = buildType == null ? null : buildType.getProject();
    if (project == null) {
      return;
    }

    for (final SRunnerContext runner : buildStartContext.getRunnerContexts()) {
      if (!OCTOPUS_RUNNER_TYPES.contains(runner.getType())) {
        continue;
      }
      final Map<String, String> stepParams = runner.getParameters();
      final String connectionId = stepParams.get(CONSTANTS.getConnectionIdKey());
      if (StringUtil.isEmptyOrSpaces(connectionId)) {
        continue;
      }

      final Optional<OAuthConnectionDescriptor> resolved =
          connectionsManager.resolve(project, connectionId);
      if (!resolved.isPresent()) {
        failBuild(
            buildStartContext.getBuild(),
            "octopusConnectionUnresolved",
            "Octopus connection '"
                + connectionId
                + "' referenced by build step could not be resolved.");
        continue;
      }

      final Map<String, String> connParams = resolved.get().getParameters();
      setIfPresent(
          runner,
          CONSTANTS.getServerKey(),
          connParams.get(CONNECTION_KEYS.getServerUrlPropertyName()));

      final String source =
          connParams.getOrDefault(
              CONNECTION_KEYS.getApiKeySourcePropertyName(),
              ConnectionPropertyNames.API_KEY_SOURCE_KEY);
      if (ConnectionPropertyNames.API_KEY_SOURCE_PARAMETER.equals(source)) {
        final String reference = connParams.get(CONNECTION_KEYS.getApiKeyParameterPropertyName());
        setIfPresent(runner, CONSTANTS.getApiKey(), reference == null ? null : reference.trim());
      } else if (ConnectionPropertyNames.API_KEY_SOURCE_OIDC.equals(source)) {
        injectOidcCredentials(
            buildStartContext.getBuild(),
            runner,
            project,
            resolved.get().getConnectionDisplayName(),
            connParams);
      } else if (ConnectionPropertyNames.API_KEY_SOURCE_OIDC_JWT.equals(source)) {
        injectOidcJwtCredentials(
            buildStartContext.getBuild(),
            runner,
            resolved.get().getConnectionDisplayName(),
            connParams);
      } else {
        // either it's blank (legacy) or API_KEY_SOURCE_KEY
        setIfPresent(
            runner, CONSTANTS.getApiKey(), connParams.get(CONNECTION_KEYS.getApiKeyPropertyName()));
      }

      // Space precedence: a step that identified a space - by id or by name - keeps its own
      // selection. The id and name move together as one unit, because inheriting the connection's
      // id alongside a name the step set deliberately would silently retarget the step.
      final boolean stepChoseSpace =
          !StringUtil.isEmptyOrSpaces(stepParams.get(CONSTANTS.getSpaceId()))
              || !StringUtil.isEmptyOrSpaces(stepParams.get(CONSTANTS.getSpaceName()));
      if (!stepChoseSpace) {
        setIfPresent(
            runner,
            CONSTANTS.getSpaceId(),
            connParams.get(CONNECTION_KEYS.getSpaceIdPropertyName()));
        setIfPresent(
            runner,
            CONSTANTS.getSpaceName(),
            connParams.get(CONNECTION_KEYS.getSpaceNamePropertyName()));
      }
    }
  }

  private void injectOidcCredentials(
      final SRunningBuild build,
      final SRunnerContext runner,
      final SProject project,
      final String connectionName,
      final Map<String, String> connParams) {
    // TeamCity still resolves the connector without its plugin, but nothing then issues the token.
    if (!OidcPlugins.isOctopusOidcInstalled(extensionHolder)) {
      failBuild(
          build,
          "octopusOidcPluginMissing",
          "Octopus connection '"
              + connectionName
              + "' uses an OIDC token, but the teamcity-oidc-plugin is not installed or is disabled"
              + " on this TeamCity server.");
      return;
    }
    final String oidcConnectionId =
        connParams.get(CONNECTION_KEYS.getOidcConnectionIdPropertyName());
    final Optional<OAuthConnectionDescriptor> oidcConnector =
        connectionsManager.resolve(project, oidcConnectionId);
    if (!oidcConnector.isPresent()) {
      failBuild(
          build,
          "octopusOidcConnectorUnresolved",
          "Octopus connection uses OIDC but its OIDC connector '"
              + oidcConnectionId
              + "' could not be resolved.");
      return;
    }
    final Map<String, String> oidcParams = oidcConnector.get().getParameters();
    final String audience = oidcParams.get(ConnectionPropertyNames.OIDC_CONNECTOR_AUDIENCE);
    if (StringUtil.isEmptyOrSpaces(audience)) {
      failBuild(
          build,
          "octopusOidcConnectorNoAudience",
          "OIDC connector '"
              + oidcConnectionId
              + "' has no audience (Octopus service account id).");
      return;
    }
    String tokenVariable =
        oidcParams.get(ConnectionPropertyNames.OIDC_CONNECTOR_TOKEN_VARIABLE_NAME);
    if (StringUtil.isEmptyOrSpaces(tokenVariable)) {
      tokenVariable = ConnectionPropertyNames.OIDC_DEFAULT_TOKEN_VARIABLE;
    }
    final List<OidcFeatureWarningEvaluator.BuildFeature> oidcFeatures =
        build.getBuildFeaturesOfType(ConnectionPropertyNames.OIDC_BUILD_FEATURE_TYPE).stream()
            .map(
                descriptor ->
                    OidcFeatureWarningEvaluator.BuildFeature.fromParameters(
                        descriptor.getParameters()))
            .collect(Collectors.toList());
    if (OidcFeatureWarningEvaluator.noFeatureCanIssueToken(oidcConnectionId, oidcFeatures)) {
      failBuild(
          build,
          "octopusOidcFeatureMissing",
          "Octopus connection '"
              + connectionName
              + "' uses an OIDC token, but this build has no enabled OIDC Identity Token build"
              + " feature for its OIDC connector '"
              + oidcConnector.get().getConnectionDisplayName()
              + "'.");
      return;
    }
    runner.addRunnerParameter(
        CONSTANTS.getApiKeySourceKey(), ConnectionPropertyNames.API_KEY_SOURCE_OIDC);
    runner.addRunnerParameter(CONSTANTS.getOidcServiceAccountIdKey(), audience.trim());
    runner.addRunnerParameter(CONSTANTS.getOidcIdTokenKey(), "%" + tokenVariable + "%");
  }

  /**
   * Points the step at the token that the JetBrains {@code oidcTokenInParams} build feature puts in
   * a build parameter. Only the parameter reference is injected; TeamCity substitutes the token
   * when the agent receives the build.
   */
  private void injectOidcJwtCredentials(
      final SRunningBuild build,
      final SRunnerContext runner,
      final String connectionName,
      final Map<String, String> connParams) {
    final String storedServiceAccountId =
        connParams.get(CONNECTION_KEYS.getOidcServiceAccountIdPropertyName());
    final String serviceAccountId =
        storedServiceAccountId == null ? "" : storedServiceAccountId.trim();
    final String connectionDescription =
        "Octopus connection '" + connectionName + "' uses a TeamCity OIDC token, but ";
    // Without the plugin nothing supplies the token parameter, even if feature descriptors remain.
    if (!OidcPlugins.isJetBrainsOidcJwtInstalled(extensionHolder)) {
      failBuild(
          build,
          "octopusOidcJwtPluginMissing",
          connectionDescription
              + "the JetBrains OIDC JWT plugin is not installed or is disabled on this TeamCity"
              + " server.");
      return;
    }
    final List<Map<String, String>> featureParameters =
        build.getBuildFeaturesOfType(ConnectionPropertyNames.OIDC_JWT_BUILD_FEATURE_TYPE).stream()
            .map(SBuildFeatureDescriptor::getParameters)
            .collect(Collectors.toList());
    final OidcJwtFeatureMatcher.Match match =
        OidcJwtFeatureMatcher.match(serviceAccountId, featureParameters);

    switch (match.getOutcome()) {
      case FEATURE_MISSING:
        failBuild(
            build,
            "octopusOidcJwtFeatureMissing",
            connectionDescription
                + "this build has no enabled \"OIDC Token (in build parameters)\" build feature.");
        return;
      case AUDIENCE_MISMATCH:
        failBuild(
            build,
            "octopusOidcJwtAudienceMismatch",
            connectionDescription
                + "no \"OIDC Token (in build parameters)\" build feature has the service account id '"
                + serviceAccountId
                + "' as its only audience.");
        return;
      case MATCHED:
        runner.addRunnerParameter(
            CONSTANTS.getApiKeySourceKey(), ConnectionPropertyNames.API_KEY_SOURCE_OIDC);
        runner.addRunnerParameter(CONSTANTS.getOidcServiceAccountIdKey(), serviceAccountId);
        runner.addRunnerParameter(
            CONSTANTS.getOidcIdTokenKey(), "%" + match.getTokenParameter() + "%");
        return;
      default:
        throw new IllegalStateException("Unexpected match outcome " + match.getOutcome());
    }
  }

  private void setIfPresent(final SRunnerContext runner, final String key, final String value) {
    if (value != null) {
      runner.addRunnerParameter(key, value);
    }
  }

  /** Fails the build with a visible build problem rather than running it without credentials. */
  private void failBuild(
      final SRunningBuild build, final String identity, final String description) {
    logger.warn(description);
    build.addBuildProblem(
        BuildProblemData.createBuildProblem(identity, "OctopusConnection", description));
  }
}
