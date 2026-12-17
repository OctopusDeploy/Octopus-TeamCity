package octopus.teamcity.server.connection;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import jetbrains.buildServer.serverSide.InvalidProperty;
import octopus.teamcity.common.connection.ConnectionPropertyNames;
import org.junit.jupiter.api.Test;

class OctopusConnectionPropertiesProcessorTest {
  private final OctopusConnectionPropertiesProcessor processor =
      new OctopusConnectionPropertiesProcessor();

  private Map<String, String> validProps() {
    final Map<String, String> properties = new HashMap<>();
    properties.put(ConnectionPropertyNames.SERVER_URL, "https://octopus.example.com");
    properties.put(ConnectionPropertyNames.API_KEY, "API-XXXXXXXXXXXXXXXXXXXXXXXX");
    return properties;
  }

  private List<String> invalidKeys(final Map<String, String> properties) {
    return processor.process(properties).stream()
        .map(InvalidProperty::getPropertyName)
        .collect(Collectors.toList());
  }

  @Test
  void validPropertiesProduceNoErrors() {
    assertThat(processor.process(validProps())).isEmpty();
  }

  @Test
  void versionStoredByAnOlderPluginIsAccepted() {
    final Map<String, String> properties = validProps();
    properties.put("octopus_version", "banana");
    assertThat(processor.process(properties)).isEmpty();
  }

  @Test
  void missingServerUrlIsInvalid() {
    final Map<String, String> properties = validProps();
    properties.remove(ConnectionPropertyNames.SERVER_URL);
    assertThat(invalidKeys(properties)).contains(ConnectionPropertyNames.SERVER_URL);
  }

  @Test
  void nonHttpServerUrlIsInvalid() {
    final Map<String, String> properties = validProps();
    properties.put(ConnectionPropertyNames.SERVER_URL, "ftp://octopus.example.com");
    assertThat(invalidKeys(properties)).contains(ConnectionPropertyNames.SERVER_URL);
  }

  @Test
  void malformedServerUrlIsInvalid() {
    final Map<String, String> properties = validProps();
    properties.put(ConnectionPropertyNames.SERVER_URL, "not a url");
    assertThat(invalidKeys(properties)).contains(ConnectionPropertyNames.SERVER_URL);
  }

  @Test
  void missingApiKeyIsInvalid() {
    final Map<String, String> properties = validProps();
    properties.remove(ConnectionPropertyNames.API_KEY);
    assertThat(invalidKeys(properties)).contains(ConnectionPropertyNames.API_KEY);
  }

  @Test
  void httpServerUrlIsValid() {
    final Map<String, String> properties = validProps();
    properties.put(ConnectionPropertyNames.SERVER_URL, "http://octopus.example.com");
    assertThat(invalidKeys(properties)).doesNotContain(ConnectionPropertyNames.SERVER_URL);
  }

  @Test
  void whitespaceApiKeyIsInvalid() {
    final Map<String, String> properties = validProps();
    properties.put(ConnectionPropertyNames.API_KEY, "   ");
    assertThat(invalidKeys(properties)).contains(ConnectionPropertyNames.API_KEY);
  }

  @Test
  void parameterSourceRequiresAReference() {
    final Map<String, String> properties = validProps();
    properties.remove(ConnectionPropertyNames.API_KEY);
    properties.put(
        ConnectionPropertyNames.API_KEY_SOURCE, ConnectionPropertyNames.API_KEY_SOURCE_PARAMETER);
    assertThat(invalidKeys(properties)).contains(ConnectionPropertyNames.API_KEY_PARAMETER);
  }

  @Test
  void parameterSourceRejectsNonReferenceValue() {
    final Map<String, String> properties = validProps();
    properties.remove(ConnectionPropertyNames.API_KEY);
    properties.put(
        ConnectionPropertyNames.API_KEY_SOURCE, ConnectionPropertyNames.API_KEY_SOURCE_PARAMETER);
    properties.put(ConnectionPropertyNames.API_KEY_PARAMETER, "API-NOT-A-REFERENCE");
    assertThat(invalidKeys(properties)).contains(ConnectionPropertyNames.API_KEY_PARAMETER);
  }

  @Test
  void parameterSourceAcceptsASingleReference() {
    final Map<String, String> properties = validProps();
    properties.remove(ConnectionPropertyNames.API_KEY);
    properties.put(
        ConnectionPropertyNames.API_KEY_SOURCE, ConnectionPropertyNames.API_KEY_SOURCE_PARAMETER);
    properties.put(ConnectionPropertyNames.API_KEY_PARAMETER, "%octopus.apikey%");
    assertThat(invalidKeys(properties)).doesNotContain(ConnectionPropertyNames.API_KEY_PARAMETER);
  }

  @Test
  void oidcSourceRequiresAConnector() {
    final Map<String, String> properties = validProps();
    properties.remove(ConnectionPropertyNames.API_KEY);
    properties.put(
        ConnectionPropertyNames.API_KEY_SOURCE, ConnectionPropertyNames.API_KEY_SOURCE_OIDC);
    assertThat(invalidKeys(properties)).contains(ConnectionPropertyNames.OIDC_CONNECTION_ID);
  }

  @Test
  void oidcSourceWithConnectorIsValid() {
    final Map<String, String> properties = validProps();
    properties.remove(ConnectionPropertyNames.API_KEY);
    properties.put(
        ConnectionPropertyNames.API_KEY_SOURCE, ConnectionPropertyNames.API_KEY_SOURCE_OIDC);
    properties.put(ConnectionPropertyNames.OIDC_CONNECTION_ID, "PROJECT_EXT_oidc1");
    assertThat(invalidKeys(properties)).doesNotContain(ConnectionPropertyNames.OIDC_CONNECTION_ID);
  }

  @Test
  void keySourceStillRequiresApiKey() {
    final Map<String, String> properties = validProps();
    properties.put(
        ConnectionPropertyNames.API_KEY_SOURCE, ConnectionPropertyNames.API_KEY_SOURCE_KEY);
    properties.remove(ConnectionPropertyNames.API_KEY);
    assertThat(invalidKeys(properties)).contains(ConnectionPropertyNames.API_KEY);
  }

  @Test
  void unknownSourceFallsBackToRequiringApiKey() {
    final Map<String, String> properties = validProps();
    properties.put(ConnectionPropertyNames.API_KEY_SOURCE, "banana");
    properties.remove(ConnectionPropertyNames.API_KEY);
    assertThat(invalidKeys(properties)).contains(ConnectionPropertyNames.API_KEY);
  }

  @Test
  void parameterSourceRejectsConcatenatedReferences() {
    final Map<String, String> properties = validProps();
    properties.remove(ConnectionPropertyNames.API_KEY);
    properties.put(
        ConnectionPropertyNames.API_KEY_SOURCE, ConnectionPropertyNames.API_KEY_SOURCE_PARAMETER);
    properties.put(ConnectionPropertyNames.API_KEY_PARAMETER, "%first%%second%");
    assertThat(invalidKeys(properties)).contains(ConnectionPropertyNames.API_KEY_PARAMETER);
  }

  @Test
  void parameterSourceRejectsEmptyReferenceTokens() {
    final Map<String, String> properties = validProps();
    properties.remove(ConnectionPropertyNames.API_KEY);
    properties.put(
        ConnectionPropertyNames.API_KEY_SOURCE, ConnectionPropertyNames.API_KEY_SOURCE_PARAMETER);
    properties.put(ConnectionPropertyNames.API_KEY_PARAMETER, "%%");
    assertThat(invalidKeys(properties)).contains(ConnectionPropertyNames.API_KEY_PARAMETER);
  }

  private static final String SERVICE_ACCOUNT_ID = "b1a6f20f-0ec7-4e9a-938e-db800f945b37";
  private static final String SERVICE_ACCOUNT_ID_FORMAT_MESSAGE =
      "Service account id must be the id Octopus shows for the service account, e.g. "
          + SERVICE_ACCOUNT_ID;

  private Map<String, String> oidcJwtProps(final String serviceAccountId) {
    final Map<String, String> properties = validProps();
    properties.remove(ConnectionPropertyNames.API_KEY);
    properties.put(
        ConnectionPropertyNames.API_KEY_SOURCE, ConnectionPropertyNames.API_KEY_SOURCE_OIDC_JWT);
    if (serviceAccountId != null) {
      properties.put(ConnectionPropertyNames.OIDC_SERVICE_ACCOUNT_ID, serviceAccountId);
    }
    return properties;
  }

  private void assertRejectedAsMalformedServiceAccountId(final String serviceAccountId) {
    final List<InvalidProperty> errors = processor.process(oidcJwtProps(serviceAccountId));
    assertThat(errors).hasSize(1);
    assertThat(errors.get(0).getPropertyName())
        .isEqualTo(ConnectionPropertyNames.OIDC_SERVICE_ACCOUNT_ID);
    assertThat(errors.get(0).getInvalidReason()).isEqualTo(SERVICE_ACCOUNT_ID_FORMAT_MESSAGE);
  }

  @Test
  void oidcJwtSourceWithAServiceAccountIdIsValid() {
    assertThat(processor.process(oidcJwtProps(SERVICE_ACCOUNT_ID))).isEmpty();
  }

  @Test
  void oidcJwtSourceWithoutAServiceAccountIdIsInvalid() {
    final List<InvalidProperty> errors = processor.process(oidcJwtProps("   "));
    assertThat(errors).hasSize(1);
    assertThat(errors.get(0).getPropertyName())
        .isEqualTo(ConnectionPropertyNames.OIDC_SERVICE_ACCOUNT_ID);
    assertThat(errors.get(0).getInvalidReason()).isEqualTo("Service account id must be specified");
  }

  @Test
  void oidcJwtSourceWithAnAbsentServiceAccountIdIsInvalid() {
    assertThat(invalidKeys(oidcJwtProps(null)))
        .containsExactly(ConnectionPropertyNames.OIDC_SERVICE_ACCOUNT_ID);
  }

  @Test
  void oidcJwtSourceRejectsAnUppercaseServiceAccountId() {
    assertRejectedAsMalformedServiceAccountId(SERVICE_ACCOUNT_ID.toUpperCase());
  }

  @Test
  void oidcJwtSourceRejectsABraceWrappedServiceAccountId() {
    assertRejectedAsMalformedServiceAccountId("{" + SERVICE_ACCOUNT_ID + "}");
  }

  @Test
  void oidcJwtSourceRejectsAParameterReference() {
    assertRejectedAsMalformedServiceAccountId("%octopus.account%");
  }

  @Test
  void oidcJwtSourceAcceptsAServiceAccountIdWithSurroundingWhitespace() {
    assertThat(processor.process(oidcJwtProps("  " + SERVICE_ACCOUNT_ID + " "))).isEmpty();
  }

  @Test
  void oidcJwtSourceDoesNotRequireAnApiKeyOrConnector() {
    final Map<String, String> properties = oidcJwtProps(SERVICE_ACCOUNT_ID);
    assertThat(properties)
        .doesNotContainKeys(
            ConnectionPropertyNames.API_KEY, ConnectionPropertyNames.OIDC_CONNECTION_ID);
    assertThat(processor.process(properties)).isEmpty();
  }
}
