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

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import octopus.teamcity.common.connection.ConnectionPropertyNames;
import octopus.teamcity.server.connection.OidcJwtFeatureMatcher.Match;
import octopus.teamcity.server.connection.OidcJwtFeatureMatcher.Outcome;
import org.junit.jupiter.api.Test;

class OidcJwtFeatureMatcherTest {
  private static final String ACCOUNT = "b1a6f20f-0ec7-4e9a-938e-db800f945b37";
  private static final String DEFAULT_PARAM = "env.TEAMCITY_BUILD_OIDC_TOKEN";

  private static Map<String, String> feature(final String audiences, final String buildParam) {
    final Map<String, String> parameters = new HashMap<>();
    parameters.put(ConnectionPropertyNames.OIDC_JWT_FEATURE_AUDIENCES_PARAM, audiences);
    if (buildParam != null) {
      parameters.put(ConnectionPropertyNames.OIDC_JWT_FEATURE_BUILD_PARAM, buildParam);
    }
    return parameters;
  }

  private static Match matchAgainst(final List<Map<String, String>> features) {
    return OidcJwtFeatureMatcher.match(ACCOUNT, features);
  }

  @Test
  void noFeaturesIsFeatureMissing() {
    final Match match = matchAgainst(Collections.emptyList());

    assertThat(match.getOutcome()).isEqualTo(Outcome.FEATURE_MISSING);
    assertThat(match.getTokenParameter()).isEmpty();
  }

  @Test
  void aFeatureWithOnlyTheAccountAudienceMatches() {
    final Match match = matchAgainst(Arrays.asList(feature(ACCOUNT, "env.MY_TOKEN")));

    assertThat(match.getOutcome()).isEqualTo(Outcome.MATCHED);
    assertThat(match.getTokenParameter()).isEqualTo("env.MY_TOKEN");
  }

  @Test
  void aBlankBuildParamUsesThePluginDefault() {
    assertThat(matchAgainst(Arrays.asList(feature(ACCOUNT, ""))).getTokenParameter())
        .isEqualTo(DEFAULT_PARAM);
    assertThat(matchAgainst(Arrays.asList(feature(ACCOUNT, null))).getTokenParameter())
        .isEqualTo(DEFAULT_PARAM);
  }

  @Test
  void theBuildParamIsTrimmed() {
    assertThat(
            matchAgainst(Arrays.asList(feature(ACCOUNT, "  env.MY_TOKEN  "))).getTokenParameter())
        .isEqualTo("env.MY_TOKEN");
  }

  @Test
  void aNullAudienceIsAMismatch() {
    assertThat(matchAgainst(Arrays.asList(feature(null, null))).getOutcome())
        .isEqualTo(Outcome.AUDIENCE_MISMATCH);
  }

  @Test
  void surroundingWhitespaceAndBlankLinesAreIgnored() {
    final Match match = matchAgainst(Arrays.asList(feature("\n  " + ACCOUNT + "  \n", null)));

    assertThat(match.getOutcome()).isEqualTo(Outcome.MATCHED);
  }

  @Test
  void anExtraAudienceIsAMismatch() {
    final Match match = matchAgainst(Arrays.asList(feature(ACCOUNT + "\nhttps://other", null)));

    assertThat(match.getOutcome()).isEqualTo(Outcome.AUDIENCE_MISMATCH);
    assertThat(match.getTokenParameter()).isEmpty();
  }

  @Test
  void aDifferentAudienceIsAMismatch() {
    assertThat(matchAgainst(Arrays.asList(feature("https://other", null))).getOutcome())
        .isEqualTo(Outcome.AUDIENCE_MISMATCH);
  }

  @Test
  void aBlankAudienceIsAMismatch() {
    assertThat(matchAgainst(Arrays.asList(feature("", null))).getOutcome())
        .isEqualTo(Outcome.AUDIENCE_MISMATCH);
  }

  @Test
  void audienceComparisonIsCaseSensitive() {
    assertThat(matchAgainst(Arrays.asList(feature(ACCOUNT.toUpperCase(), null))).getOutcome())
        .isEqualTo(Outcome.AUDIENCE_MISMATCH);
  }

  @Test
  void theFirstOfTwoMatchingFeaturesIsUsed() {
    final Match match =
        matchAgainst(Arrays.asList(feature(ACCOUNT, "env.FIRST"), feature(ACCOUNT, "env.SECOND")));

    assertThat(match.getTokenParameter()).isEqualTo("env.FIRST");
  }

  @Test
  void aMatchingFeatureAfterAMismatchedOneMatches() {
    final Match match =
        matchAgainst(Arrays.asList(feature("https://other", null), feature(ACCOUNT, null)));

    assertThat(match.getOutcome()).isEqualTo(Outcome.MATCHED);
  }

  @Test
  void attributeValuesAreTheDomForms() {
    assertThat(Outcome.MATCHED.attributeValue()).isEqualTo("none");
    assertThat(Outcome.PLUGIN_MISSING.attributeValue()).isEqualTo("jwt-plugin-missing");
    assertThat(Outcome.FEATURE_MISSING.attributeValue()).isEqualTo("jwt-feature-missing");
    assertThat(Outcome.AUDIENCE_MISMATCH.attributeValue()).isEqualTo("jwt-audience-mismatch");
  }
}
