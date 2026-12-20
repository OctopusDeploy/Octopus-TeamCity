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

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import octopus.teamcity.common.connection.ConnectionPropertyNames;

/**
 * Finds the JetBrains {@code oidcTokenInParams} build feature whose token Octopus will accept for a
 * service account, from plain data. Kept free of TeamCity types so the matching logic is
 * unit-tested in isolation.
 *
 * <p>Octopus rejects a token with more than one audience and compares the audience to the service
 * account id case-sensitively, so a feature matches only when its {@code audiences} value has
 * exactly one non-blank line and that line equals the service account id.
 */
public final class OidcJwtFeatureMatcher {

  /**
   * The result of matching; {@link #attributeValue()} is the DOM data-attribute form. {@link
   * #match} never returns {@code PLUGIN_MISSING}: callers report it when {@link OidcJwtPlugin}
   * finds no plugin, before matching.
   */
  public enum Outcome {
    MATCHED("none"),
    PLUGIN_MISSING("jwt-plugin-missing"),
    FEATURE_MISSING("jwt-feature-missing"),
    AUDIENCE_MISMATCH("jwt-audience-mismatch");

    private final String attributeValue;

    Outcome(final String attributeValue) {
      this.attributeValue = attributeValue;
    }

    public String attributeValue() {
      return attributeValue;
    }
  }

  public static final class Match {
    private final Outcome outcome;
    private final String tokenParameter;

    private Match(final Outcome outcome, final String tokenParameter) {
      this.outcome = outcome;
      this.tokenParameter = tokenParameter;
    }

    public Outcome getOutcome() {
      return outcome;
    }

    /** The build parameter name, without {@code %}; empty unless the outcome is MATCHED. */
    public String getTokenParameter() {
      return tokenParameter;
    }
  }

  private static final Pattern LINE_BREAK = Pattern.compile("\\r?\\n");

  private OidcJwtFeatureMatcher() {}

  /**
   * Matches the service account against each feature in order; the first match wins.
   *
   * @param featureParameters the parameters of each {@code oidcTokenInParams} feature on the build
   *     configuration
   */
  public static Match match(
      final String serviceAccountId, final List<Map<String, String>> featureParameters) {
    for (final Map<String, String> parameters : featureParameters) {
      final String audiences =
          parameters.get(ConnectionPropertyNames.OIDC_JWT_FEATURE_AUDIENCES_PARAM);
      if (isSoleAudience(serviceAccountId, audiences)) {
        final String buildParam =
            parameters.get(ConnectionPropertyNames.OIDC_JWT_FEATURE_BUILD_PARAM);
        return new Match(
            Outcome.MATCHED,
            isBlank(buildParam)
                ? ConnectionPropertyNames.OIDC_JWT_DEFAULT_BUILD_PARAM
                : buildParam.trim());
      }
    }
    return new Match(
        featureParameters.isEmpty() ? Outcome.FEATURE_MISSING : Outcome.AUDIENCE_MISMATCH, "");
  }

  private static boolean isSoleAudience(final String serviceAccountId, final String audiences) {
    if (audiences == null) {
      return false;
    }
    final List<String> nonBlankLines =
        LINE_BREAK
            .splitAsStream(audiences)
            .map(String::trim)
            .filter(line -> !line.isEmpty())
            .collect(Collectors.toList());
    return nonBlankLines.size() == 1 && nonBlankLines.get(0).equals(serviceAccountId);
  }

  private static boolean isBlank(final String value) {
    return value == null || value.trim().isEmpty();
  }
}
