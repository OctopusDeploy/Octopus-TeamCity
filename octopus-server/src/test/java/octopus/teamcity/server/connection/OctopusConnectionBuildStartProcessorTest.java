package octopus.teamcity.server.connection;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import jetbrains.buildServer.BuildProblemData;
import jetbrains.buildServer.serverSide.BuildStartContext;
import jetbrains.buildServer.serverSide.SBuildFeatureDescriptor;
import jetbrains.buildServer.serverSide.SBuildType;
import jetbrains.buildServer.serverSide.SProject;
import jetbrains.buildServer.serverSide.SRunnerContext;
import jetbrains.buildServer.serverSide.SRunningBuild;
import jetbrains.buildServer.serverSide.oauth.OAuthConnectionDescriptor;
import octopus.teamcity.common.OctopusConstants;
import octopus.teamcity.common.connection.ConnectionPropertyNames;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OctopusConnectionBuildStartProcessorTest {
  private static final OctopusConstants CONSTANTS = new OctopusConstants();

  @Mock private OctopusConnectionsManager connectionsManager;
  @Mock private BuildStartContext buildStartContext;
  @Mock private SRunnerContext runnerContext;
  @Mock private SRunningBuild build;
  @Mock private SBuildType buildType;
  @Mock private SProject project;

  private OctopusConnectionBuildStartProcessor processor;

  @BeforeEach
  void setUp() {
    processor =
        processorWithBuildFeatures(
            ConnectionPropertyNames.OIDC_BUILD_FEATURE_TYPE,
            ConnectionPropertyNames.OIDC_JWT_BUILD_FEATURE_TYPE);
    lenient().when(buildStartContext.getBuild()).thenReturn(build);
    lenient().when(build.getBuildType()).thenReturn(buildType);
    lenient().when(buildType.getProject()).thenReturn(project);
    // doReturn bypasses the wildcard Collection<? extends SRunnerContext> type mismatch
    doReturn(Collections.singleton(runnerContext)).when(buildStartContext).getRunnerContexts();
    lenient().when(runnerContext.getType()).thenReturn(OctopusConstants.CREATE_RELEASE_RUNNER_TYPE);
    givenEnabledOidcFeatures(oidcFeatureFor("OIDC_CONN_1"));
  }

  /** The enabled {@code oidc-plugin} features the build sees; TeamCity omits disabled ones. */
  private void givenEnabledOidcFeatures(final SBuildFeatureDescriptor... features) {
    lenient()
        .doReturn(Arrays.asList(features))
        .when(build)
        .getBuildFeaturesOfType(ConnectionPropertyNames.OIDC_BUILD_FEATURE_TYPE);
  }

  private SBuildFeatureDescriptor oidcFeatureFor(final String oidcConnectorId) {
    final SBuildFeatureDescriptor feature = mock(SBuildFeatureDescriptor.class);
    final Map<String, String> params = new HashMap<>();
    params.put(ConnectionPropertyNames.OIDC_BUILD_FEATURE_CONNECTION_ID_PARAM, oidcConnectorId);
    lenient().when(feature.getParameters()).thenReturn(params);
    return feature;
  }

  /** A processor on a server whose plugins register only these build feature types. */
  private OctopusConnectionBuildStartProcessor processorWithBuildFeatures(
      final String... buildFeatureTypes) {
    return new OctopusConnectionBuildStartProcessor(
        OidcPluginInstallation.extensionHolderWith(buildFeatureTypes), connectionsManager);
  }

  /**
   * Build a mock OAuthConnectionDescriptor outside any when() chain to avoid
   * UnfinishedStubbingException caused by nested when() calls.
   */
  private OAuthConnectionDescriptor connectionWith(
      final String url, final String key, final String space) {
    final OAuthConnectionDescriptor descriptor = mock(OAuthConnectionDescriptor.class);
    final Map<String, String> params = new HashMap<>();
    params.put(ConnectionPropertyNames.SERVER_URL, url);
    params.put(ConnectionPropertyNames.API_KEY, key);
    if (space != null) {
      params.put(ConnectionPropertyNames.SPACE_NAME, space);
    }
    when(descriptor.getParameters()).thenReturn(params);
    return descriptor;
  }

  /** As {@link #connectionWith} but also giving the connection a space id. */
  private OAuthConnectionDescriptor connectionWithSpace(
      final String spaceId, final String spaceName) {
    final OAuthConnectionDescriptor descriptor = mock(OAuthConnectionDescriptor.class);
    final Map<String, String> params = new HashMap<>();
    params.put(ConnectionPropertyNames.SERVER_URL, "https://octo");
    params.put(ConnectionPropertyNames.API_KEY, "API-KEY");
    if (spaceId != null) {
      params.put(ConnectionPropertyNames.SPACE_ID, spaceId);
    }
    if (spaceName != null) {
      params.put(ConnectionPropertyNames.SPACE_NAME, spaceName);
    }
    when(descriptor.getParameters()).thenReturn(params);
    return descriptor;
  }

  @Test
  void inheritsTheConnectionsSpaceIdAndNameTogether() {
    final Map<String, String> properties = new HashMap<>();
    properties.put(CONSTANTS.getConnectionIdKey(), "PROJECT_EXT_1");
    when(runnerContext.getParameters()).thenReturn(properties);

    final OAuthConnectionDescriptor descriptor = connectionWithSpace("Spaces-123", "Example Space");
    when(connectionsManager.resolve(project, "PROJECT_EXT_1")).thenReturn(Optional.of(descriptor));

    processor.updateParameters(buildStartContext);

    verify(runnerContext).addRunnerParameter(CONSTANTS.getSpaceId(), "Spaces-123");
    verify(runnerContext).addRunnerParameter(CONSTANTS.getSpaceName(), "Example Space");
  }

  @Test
  void aStepSpaceNameBlocksInheritingTheConnectionsSpaceId() {
    // The important case: were the id inherited alongside the step's own name, the id would win in
    // SpaceSelection and silently retarget the step at the connection's space.
    final Map<String, String> properties = new HashMap<>();
    properties.put(CONSTANTS.getConnectionIdKey(), "PROJECT_EXT_1");
    properties.put(CONSTANTS.getSpaceName(), "StepSpace");
    when(runnerContext.getParameters()).thenReturn(properties);

    final OAuthConnectionDescriptor descriptor = connectionWithSpace("Spaces-123", "Example Space");
    when(connectionsManager.resolve(project, "PROJECT_EXT_1")).thenReturn(Optional.of(descriptor));

    processor.updateParameters(buildStartContext);

    verify(runnerContext, never())
        .addRunnerParameter(
            org.mockito.ArgumentMatchers.eq(CONSTANTS.getSpaceId()),
            org.mockito.ArgumentMatchers.anyString());
    verify(runnerContext, never())
        .addRunnerParameter(
            org.mockito.ArgumentMatchers.eq(CONSTANTS.getSpaceName()),
            org.mockito.ArgumentMatchers.anyString());
  }

  @Test
  void aStepSpaceIdBlocksInheritingTheConnectionsSpace() {
    final Map<String, String> properties = new HashMap<>();
    properties.put(CONSTANTS.getConnectionIdKey(), "PROJECT_EXT_1");
    properties.put(CONSTANTS.getSpaceId(), "Spaces-42");
    when(runnerContext.getParameters()).thenReturn(properties);

    final OAuthConnectionDescriptor descriptor = connectionWithSpace("Spaces-123", "Example Space");
    when(connectionsManager.resolve(project, "PROJECT_EXT_1")).thenReturn(Optional.of(descriptor));

    processor.updateParameters(buildStartContext);

    verify(runnerContext, never())
        .addRunnerParameter(
            org.mockito.ArgumentMatchers.eq(CONSTANTS.getSpaceId()),
            org.mockito.ArgumentMatchers.anyString());
    verify(runnerContext, never())
        .addRunnerParameter(
            org.mockito.ArgumentMatchers.eq(CONSTANTS.getSpaceName()),
            org.mockito.ArgumentMatchers.anyString());
  }

  @Test
  void injectsConnectionValuesWhenConnectionSelected() {
    final Map<String, String> properties = new HashMap<>();
    properties.put(CONSTANTS.getConnectionIdKey(), "PROJECT_EXT_1");
    when(runnerContext.getParameters()).thenReturn(properties);

    final OAuthConnectionDescriptor descriptor =
        connectionWith("https://octo", "API-KEY", "Spaces-1");
    when(connectionsManager.resolve(project, "PROJECT_EXT_1")).thenReturn(Optional.of(descriptor));

    processor.updateParameters(buildStartContext);

    verify(runnerContext).addRunnerParameter(CONSTANTS.getServerKey(), "https://octo");
    verify(runnerContext).addRunnerParameter(CONSTANTS.getApiKey(), "API-KEY");
    verify(runnerContext).addRunnerParameter(CONSTANTS.getSpaceName(), "Spaces-1");
  }

  @Test
  void stepSpaceOverridesConnectionSpace() {
    final Map<String, String> properties = new HashMap<>();
    properties.put(CONSTANTS.getConnectionIdKey(), "PROJECT_EXT_1");
    properties.put(CONSTANTS.getSpaceName(), "StepSpace");
    when(runnerContext.getParameters()).thenReturn(properties);

    final OAuthConnectionDescriptor descriptor =
        connectionWith("https://octo", "API-KEY", "ConnSpace");
    when(connectionsManager.resolve(project, "PROJECT_EXT_1")).thenReturn(Optional.of(descriptor));

    processor.updateParameters(buildStartContext);

    // Step already supplied a space, so the processor must not touch the space param at all
    // (neither overwrite with the connection's value nor rewrite the step's own value).
    verify(runnerContext, never())
        .addRunnerParameter(
            org.mockito.ArgumentMatchers.eq(CONSTANTS.getSpaceName()),
            org.mockito.ArgumentMatchers.anyString());
  }

  @Test
  void noInjectionWhenNoConnectionId() {
    when(runnerContext.getParameters()).thenReturn(new HashMap<>());

    processor.updateParameters(buildStartContext);

    verify(runnerContext, never())
        .addRunnerParameter(
            org.mockito.ArgumentMatchers.eq(CONSTANTS.getServerKey()),
            org.mockito.ArgumentMatchers.anyString());
  }

  @Test
  void unresolvableConnectionFailsTheBuild() {
    final Map<String, String> properties = new HashMap<>();
    properties.put(CONSTANTS.getConnectionIdKey(), "PROJECT_EXT_MISSING");
    when(runnerContext.getParameters()).thenReturn(properties);
    when(connectionsManager.resolve(project, "PROJECT_EXT_MISSING")).thenReturn(Optional.empty());

    processor.updateParameters(buildStartContext);

    verify(build).addBuildProblem(any(BuildProblemData.class));
    verify(runnerContext, never()).addRunnerParameter(eq(CONSTANTS.getServerKey()), anyString());
  }

  @Test
  void ignoresNonOctopusRunners() {
    when(runnerContext.getType()).thenReturn("some.other.runner");
    // getParameters() is never called for non-Octopus runners — do not stub it.

    processor.updateParameters(buildStartContext);

    verify(connectionsManager, never())
        .resolve(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
  }

  private OAuthConnectionDescriptor parameterConnectionWith(final String reference) {
    final OAuthConnectionDescriptor descriptor = mock(OAuthConnectionDescriptor.class);
    final Map<String, String> params = new HashMap<>();
    params.put(ConnectionPropertyNames.SERVER_URL, "https://octo");
    params.put(
        ConnectionPropertyNames.API_KEY_SOURCE, ConnectionPropertyNames.API_KEY_SOURCE_PARAMETER);
    params.put(ConnectionPropertyNames.API_KEY_PARAMETER, reference);
    when(descriptor.getParameters()).thenReturn(params);
    return descriptor;
  }

  private OAuthConnectionDescriptor oidcOctopusConnectionWith(final String oidcConnectorId) {
    final OAuthConnectionDescriptor descriptor = mock(OAuthConnectionDescriptor.class);
    final Map<String, String> params = new HashMap<>();
    params.put(ConnectionPropertyNames.SERVER_URL, "https://octo");
    params.put(ConnectionPropertyNames.API_KEY_SOURCE, ConnectionPropertyNames.API_KEY_SOURCE_OIDC);
    params.put(ConnectionPropertyNames.OIDC_CONNECTION_ID, oidcConnectorId);
    when(descriptor.getParameters()).thenReturn(params);
    return descriptor;
  }

  private OAuthConnectionDescriptor oidcConnectorWith(
      final String audience, final String tokenVar) {
    final OAuthConnectionDescriptor descriptor = mock(OAuthConnectionDescriptor.class);
    final Map<String, String> params = new HashMap<>();
    if (audience != null) {
      params.put(ConnectionPropertyNames.OIDC_CONNECTOR_AUDIENCE, audience);
    }
    if (tokenVar != null) {
      params.put(ConnectionPropertyNames.OIDC_CONNECTOR_TOKEN_VARIABLE_NAME, tokenVar);
    }
    when(descriptor.getParameters()).thenReturn(params);
    return descriptor;
  }

  @Test
  void parameterSourceInjectsReferenceIntoApiKeySlot() {
    final Map<String, String> properties = new HashMap<>();
    properties.put(CONSTANTS.getConnectionIdKey(), "CONN_PARAM");
    when(runnerContext.getParameters()).thenReturn(properties);
    final OAuthConnectionDescriptor paramConn = parameterConnectionWith("%octopus.apikey%");
    when(connectionsManager.resolve(project, "CONN_PARAM")).thenReturn(Optional.of(paramConn));

    processor.updateParameters(buildStartContext);

    verify(runnerContext).addRunnerParameter(CONSTANTS.getApiKey(), "%octopus.apikey%");
  }

  @Test
  void parameterSourceInjectsTheReferenceWithoutSurroundingWhitespace() {
    final Map<String, String> properties = new HashMap<>();
    properties.put(CONSTANTS.getConnectionIdKey(), "CONN_PARAM");
    when(runnerContext.getParameters()).thenReturn(properties);
    final OAuthConnectionDescriptor paramConn = parameterConnectionWith(" %octopus.apikey% ");
    when(connectionsManager.resolve(project, "CONN_PARAM")).thenReturn(Optional.of(paramConn));

    processor.updateParameters(buildStartContext);

    verify(runnerContext).addRunnerParameter(CONSTANTS.getApiKey(), "%octopus.apikey%");
  }

  @Test
  void oidcSourceInjectsAudienceAndTokenReference() {
    final Map<String, String> properties = new HashMap<>();
    properties.put(CONSTANTS.getConnectionIdKey(), "CONN_OIDC");
    when(runnerContext.getParameters()).thenReturn(properties);
    final OAuthConnectionDescriptor oidcOctopusConn = oidcOctopusConnectionWith("OIDC_CONN_1");
    final OAuthConnectionDescriptor oidcConnector = oidcConnectorWith("Spaces-SA-123", "my.jwt");
    when(connectionsManager.resolve(project, "CONN_OIDC")).thenReturn(Optional.of(oidcOctopusConn));
    when(connectionsManager.resolve(project, "OIDC_CONN_1")).thenReturn(Optional.of(oidcConnector));

    processor.updateParameters(buildStartContext);

    verify(runnerContext)
        .addRunnerParameter(
            CONSTANTS.getApiKeySourceKey(), ConnectionPropertyNames.API_KEY_SOURCE_OIDC);
    verify(runnerContext)
        .addRunnerParameter(CONSTANTS.getOidcServiceAccountIdKey(), "Spaces-SA-123");
    verify(runnerContext).addRunnerParameter(CONSTANTS.getOidcIdTokenKey(), "%my.jwt%");
    verify(runnerContext, never()).addRunnerParameter(eq(CONSTANTS.getApiKey()), anyString());
  }

  @Test
  void oidcSourceInjectsTheAudienceWithoutSurroundingWhitespace() {
    final Map<String, String> properties = new HashMap<>();
    properties.put(CONSTANTS.getConnectionIdKey(), "CONN_OIDC");
    when(runnerContext.getParameters()).thenReturn(properties);
    final OAuthConnectionDescriptor oidcOctopusConn = oidcOctopusConnectionWith("OIDC_CONN_1");
    final OAuthConnectionDescriptor oidcConnector = oidcConnectorWith(" Spaces-SA-123 ", "my.jwt");
    when(connectionsManager.resolve(project, "CONN_OIDC")).thenReturn(Optional.of(oidcOctopusConn));
    when(connectionsManager.resolve(project, "OIDC_CONN_1")).thenReturn(Optional.of(oidcConnector));

    processor.updateParameters(buildStartContext);

    verify(runnerContext)
        .addRunnerParameter(CONSTANTS.getOidcServiceAccountIdKey(), "Spaces-SA-123");
  }

  @Test
  void oidcSourceDefaultsTokenVariableToJwtToken() {
    final Map<String, String> properties = new HashMap<>();
    properties.put(CONSTANTS.getConnectionIdKey(), "CONN_OIDC");
    when(runnerContext.getParameters()).thenReturn(properties);
    final OAuthConnectionDescriptor oidcOctopusConn = oidcOctopusConnectionWith("OIDC_CONN_1");
    final OAuthConnectionDescriptor oidcConnector = oidcConnectorWith("Spaces-SA-123", null);
    when(connectionsManager.resolve(project, "CONN_OIDC")).thenReturn(Optional.of(oidcOctopusConn));
    when(connectionsManager.resolve(project, "OIDC_CONN_1")).thenReturn(Optional.of(oidcConnector));

    processor.updateParameters(buildStartContext);

    verify(runnerContext)
        .addRunnerParameter(
            CONSTANTS.getApiKeySourceKey(), ConnectionPropertyNames.API_KEY_SOURCE_OIDC);
    verify(runnerContext).addRunnerParameter(CONSTANTS.getOidcIdTokenKey(), "%jwt.token%");
  }

  @Test
  void oidcSourceWithBlankAudienceFailsTheBuild() {
    final Map<String, String> properties = new HashMap<>();
    properties.put(CONSTANTS.getConnectionIdKey(), "CONN_OIDC");
    when(runnerContext.getParameters()).thenReturn(properties);
    final OAuthConnectionDescriptor oidcOctopusConn = oidcOctopusConnectionWith("OIDC_CONN_1");
    final OAuthConnectionDescriptor oidcConnector = oidcConnectorWith("", null);
    when(connectionsManager.resolve(project, "CONN_OIDC")).thenReturn(Optional.of(oidcOctopusConn));
    when(connectionsManager.resolve(project, "OIDC_CONN_1")).thenReturn(Optional.of(oidcConnector));

    processor.updateParameters(buildStartContext);

    verify(runnerContext, never())
        .addRunnerParameter(eq(CONSTANTS.getOidcServiceAccountIdKey()), anyString());
    verify(runnerContext, never())
        .addRunnerParameter(eq(CONSTANTS.getOidcIdTokenKey()), anyString());
    verify(runnerContext, never())
        .addRunnerParameter(eq(CONSTANTS.getApiKeySourceKey()), anyString());
    verify(build).addBuildProblem(any(BuildProblemData.class));
  }

  @Test
  void oidcSourceWithUnresolvableConnectorFailsTheBuild() {
    final Map<String, String> properties = new HashMap<>();
    properties.put(CONSTANTS.getConnectionIdKey(), "CONN_OIDC");
    when(runnerContext.getParameters()).thenReturn(properties);
    final OAuthConnectionDescriptor oidcOctopusConn = oidcOctopusConnectionWith("OIDC_CONN_1");
    when(connectionsManager.resolve(project, "CONN_OIDC")).thenReturn(Optional.of(oidcOctopusConn));
    when(connectionsManager.resolve(project, "OIDC_CONN_1")).thenReturn(Optional.empty());

    processor.updateParameters(buildStartContext);

    verify(runnerContext, never())
        .addRunnerParameter(eq(CONSTANTS.getOidcServiceAccountIdKey()), anyString());
    verify(runnerContext, never())
        .addRunnerParameter(eq(CONSTANTS.getApiKeySourceKey()), anyString());
    verify(build).addBuildProblem(any(BuildProblemData.class));
  }

  private void givenOidcConnectionThroughConnector(final String connectorName) {
    final Map<String, String> properties = new HashMap<>();
    properties.put(CONSTANTS.getConnectionIdKey(), "CONN_OIDC");
    when(runnerContext.getParameters()).thenReturn(properties);
    final OAuthConnectionDescriptor oidcOctopusConn = oidcOctopusConnectionWith("OIDC_CONN_1");
    lenient().when(oidcOctopusConn.getConnectionDisplayName()).thenReturn("Octopus Prod");
    final OAuthConnectionDescriptor oidcConnector = oidcConnectorWith("Spaces-SA-123", "my.jwt");
    lenient().when(oidcConnector.getConnectionDisplayName()).thenReturn(connectorName);
    when(connectionsManager.resolve(project, "CONN_OIDC")).thenReturn(Optional.of(oidcOctopusConn));
    when(connectionsManager.resolve(project, "OIDC_CONN_1")).thenReturn(Optional.of(oidcConnector));
  }

  private void verifyNoOidcCredentialsInjected() {
    verify(runnerContext, never())
        .addRunnerParameter(eq(CONSTANTS.getOidcIdTokenKey()), anyString());
    verify(runnerContext, never())
        .addRunnerParameter(eq(CONSTANTS.getApiKeySourceKey()), anyString());
  }

  @Test
  void oidcSourceWithNoFeatureFailsTheBuild() {
    givenOidcConnectionThroughConnector("Prod connector");
    givenEnabledOidcFeatures();

    processor.updateParameters(buildStartContext);

    verifyBuildProblem(
        "octopusOidcFeatureMissing",
        "Octopus connection 'Octopus Prod' uses an OIDC token, but this build has no enabled OIDC"
            + " Identity Token build feature for its OIDC connector 'Prod connector'.");
    verifyNoOidcCredentialsInjected();
  }

  @Test
  void oidcSourceWithOnlyAnotherConnectorsFeatureFailsTheBuild() {
    givenOidcConnectionThroughConnector("Prod connector");
    givenEnabledOidcFeatures(oidcFeatureFor("OTHER_CONNECTOR"));

    processor.updateParameters(buildStartContext);

    verify(build)
        .addBuildProblem(
            argThat(
                (BuildProblemData problem) ->
                    "octopusOidcFeatureMissing".equals(problem.getIdentity())));
    verifyNoOidcCredentialsInjected();
  }

  @Test
  void oidcSourceWithAnInlineFeatureInjectsTheTokenReference() {
    givenOidcConnectionThroughConnector("Prod connector");
    givenEnabledOidcFeatures(oidcFeatureFor(""));

    processor.updateParameters(buildStartContext);

    verify(runnerContext).addRunnerParameter(CONSTANTS.getOidcIdTokenKey(), "%my.jwt%");
    verify(build, never()).addBuildProblem(any(BuildProblemData.class));
  }

  @Test
  void oidcSourceFailsTheBuildAsPluginMissingWhenThePluginIsNotInstalled() {
    final Map<String, String> properties = new HashMap<>();
    properties.put(CONSTANTS.getConnectionIdKey(), "CONN_OIDC");
    when(runnerContext.getParameters()).thenReturn(properties);
    final OAuthConnectionDescriptor oidcOctopusConn = oidcOctopusConnectionWith("OIDC_CONN_1");
    when(oidcOctopusConn.getConnectionDisplayName()).thenReturn("Octopus Prod");
    when(connectionsManager.resolve(project, "CONN_OIDC")).thenReturn(Optional.of(oidcOctopusConn));
    processor = processorWithBuildFeatures(ConnectionPropertyNames.OIDC_JWT_BUILD_FEATURE_TYPE);

    processor.updateParameters(buildStartContext);

    verifyBuildProblem(
        "octopusOidcPluginMissing",
        "Octopus connection 'Octopus Prod' uses an OIDC token, but the teamcity-oidc-plugin is not"
            + " installed or is disabled on this TeamCity server.");
    verifyNoOidcCredentialsInjected();
  }

  private OAuthConnectionDescriptor oidcJwtConnectionWith(final String serviceAccountId) {
    final OAuthConnectionDescriptor descriptor = mock(OAuthConnectionDescriptor.class);
    final Map<String, String> params = new HashMap<>();
    params.put(ConnectionPropertyNames.SERVER_URL, "https://octo");
    params.put(
        ConnectionPropertyNames.API_KEY_SOURCE, ConnectionPropertyNames.API_KEY_SOURCE_OIDC_JWT);
    params.put(ConnectionPropertyNames.OIDC_SERVICE_ACCOUNT_ID, serviceAccountId);
    when(descriptor.getParameters()).thenReturn(params);
    when(descriptor.getConnectionDisplayName()).thenReturn("Octopus Prod");
    return descriptor;
  }

  private SBuildFeatureDescriptor oidcJwtFeatureWith(
      final String audiences, final String buildParam) {
    final SBuildFeatureDescriptor feature = mock(SBuildFeatureDescriptor.class);
    final Map<String, String> params = new HashMap<>();
    params.put(ConnectionPropertyNames.OIDC_JWT_FEATURE_AUDIENCES_PARAM, audiences);
    if (buildParam != null) {
      params.put(ConnectionPropertyNames.OIDC_JWT_FEATURE_BUILD_PARAM, buildParam);
    }
    lenient().when(feature.getParameters()).thenReturn(params);
    return feature;
  }

  private void givenOidcJwtConnection(
      final String serviceAccountId, final SBuildFeatureDescriptor... features) {
    final Map<String, String> properties = new HashMap<>();
    properties.put(CONSTANTS.getConnectionIdKey(), "CONN_JWT");
    when(runnerContext.getParameters()).thenReturn(properties);
    final OAuthConnectionDescriptor connection = oidcJwtConnectionWith(serviceAccountId);
    when(connectionsManager.resolve(project, "CONN_JWT")).thenReturn(Optional.of(connection));
    final List<SBuildFeatureDescriptor> enabledFeatures = Arrays.asList(features);
    lenient()
        .doReturn(enabledFeatures)
        .when(build)
        .getBuildFeaturesOfType(ConnectionPropertyNames.OIDC_JWT_BUILD_FEATURE_TYPE);
  }

  private void verifyBuildProblem(final String identity, final String description) {
    verify(build)
        .addBuildProblem(
            argThat(
                (BuildProblemData problem) ->
                    identity.equals(problem.getIdentity())
                        && "OctopusConnection".equals(problem.getType())
                        && description.equals(problem.getDescription())));
  }

  @Test
  void oidcJwtSourceInjectsTheServiceAccountAndTokenReference() {
    givenOidcJwtConnection("ACCOUNT", oidcJwtFeatureWith("ACCOUNT", "env.MY_TOKEN"));

    processor.updateParameters(buildStartContext);

    verify(runnerContext)
        .addRunnerParameter(
            CONSTANTS.getApiKeySourceKey(), ConnectionPropertyNames.API_KEY_SOURCE_OIDC);
    verify(runnerContext).addRunnerParameter(CONSTANTS.getOidcServiceAccountIdKey(), "ACCOUNT");
    verify(runnerContext).addRunnerParameter(CONSTANTS.getOidcIdTokenKey(), "%env.MY_TOKEN%");
  }

  @Test
  void oidcJwtSourceDefaultsTheTokenParameter() {
    givenOidcJwtConnection("ACCOUNT", oidcJwtFeatureWith("ACCOUNT", null));

    processor.updateParameters(buildStartContext);

    verify(runnerContext)
        .addRunnerParameter(CONSTANTS.getOidcIdTokenKey(), "%env.TEAMCITY_BUILD_OIDC_TOKEN%");
  }

  @Test
  void oidcJwtSourceTrimsTheServiceAccountIdBeforeMatchingAndInjecting() {
    givenOidcJwtConnection(" ACCOUNT ", oidcJwtFeatureWith("ACCOUNT", "env.MY_TOKEN"));

    processor.updateParameters(buildStartContext);

    verify(runnerContext).addRunnerParameter(CONSTANTS.getOidcServiceAccountIdKey(), "ACCOUNT");
    verify(runnerContext).addRunnerParameter(CONSTANTS.getOidcIdTokenKey(), "%env.MY_TOKEN%");
    verify(build, never()).addBuildProblem(any(BuildProblemData.class));
  }

  @Test
  void oidcJwtSourceWithNoFeatureFailsTheBuild() {
    givenOidcJwtConnection("ACCOUNT");

    processor.updateParameters(buildStartContext);

    verifyBuildProblem(
        "octopusOidcJwtFeatureMissing",
        "Octopus connection 'Octopus Prod' uses a TeamCity OIDC token, but this build has no"
            + " enabled \"OIDC Token (in build parameters)\" build feature.");
    verify(runnerContext, never())
        .addRunnerParameter(eq(CONSTANTS.getOidcIdTokenKey()), anyString());
    verify(runnerContext, never())
        .addRunnerParameter(eq(CONSTANTS.getApiKeySourceKey()), anyString());
  }

  @Test
  void oidcJwtSourceWithNoMatchingAudienceFailsTheBuild() {
    givenOidcJwtConnection("ACCOUNT", oidcJwtFeatureWith("ACCOUNT\nhttps://other", "env.MY_TOKEN"));

    processor.updateParameters(buildStartContext);

    verifyBuildProblem(
        "octopusOidcJwtAudienceMismatch",
        "Octopus connection 'Octopus Prod' uses a TeamCity OIDC token, but no \"OIDC Token (in"
            + " build parameters)\" build feature has the service account id 'ACCOUNT' as its only"
            + " audience.");
    verify(runnerContext, never())
        .addRunnerParameter(eq(CONSTANTS.getOidcIdTokenKey()), anyString());
    verify(runnerContext, never())
        .addRunnerParameter(eq(CONSTANTS.getApiKeySourceKey()), anyString());
  }

  @Test
  void oidcJwtSourceFailsTheBuildAsPluginMissingWhenThePluginIsNotInstalled() {
    givenOidcJwtConnection("ACCOUNT", oidcJwtFeatureWith("ACCOUNT", "env.MY_TOKEN"));
    processor = processorWithBuildFeatures(ConnectionPropertyNames.OIDC_BUILD_FEATURE_TYPE);

    processor.updateParameters(buildStartContext);

    verifyBuildProblem(
        "octopusOidcJwtPluginMissing",
        "Octopus connection 'Octopus Prod' uses a TeamCity OIDC token, but the JetBrains OIDC JWT"
            + " plugin is not installed or is disabled on this TeamCity server.");
    verify(runnerContext, never())
        .addRunnerParameter(eq(CONSTANTS.getOidcIdTokenKey()), anyString());
    verify(runnerContext, never())
        .addRunnerParameter(eq(CONSTANTS.getApiKeySourceKey()), anyString());
  }

  @Test
  void oidcJwtSourceDoesNotInjectAnApiKey() {
    givenOidcJwtConnection("ACCOUNT", oidcJwtFeatureWith("ACCOUNT", null));

    processor.updateParameters(buildStartContext);

    verify(runnerContext, never()).addRunnerParameter(eq(CONSTANTS.getApiKey()), anyString());
  }
}
