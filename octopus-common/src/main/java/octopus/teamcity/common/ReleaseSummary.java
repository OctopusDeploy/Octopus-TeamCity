package octopus.teamcity.common;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Optional;
import java.util.Properties;

import org.jetbrains.annotations.Nullable;

/**
 * What a step records about the release it created, so the build overview can link to it after the
 * build is over. It travels as a hidden build artifact, which means it is served by TeamCity's own
 * artifact machinery and is cleaned up along with the build that produced it.
 */
public final class ReleaseSummary {
  public static final String ARTIFACT_DIRECTORY = ".teamcity/octopus";

  private static final String ARTIFACT_PREFIX = "release-";
  private static final String ARTIFACT_SUFFIX = ".properties";

  private static final String URL_KEY = "url";
  private static final String VERSION_KEY = "version";
  private static final String PROJECT_KEY = "project";

  private final String url;
  @Nullable private final String version;
  @Nullable private final String project;

  /**
   * One file per step, so a build that creates several releases records all of them rather than
   * having each step overwrite the last.
   */
  public static String artifactNameFor(final String stepId) {
    return ARTIFACT_PREFIX + stepId.replaceAll("[^A-Za-z0-9_.-]", "_") + ARTIFACT_SUFFIX;
  }

  public static boolean isSummary(final String artifactName) {
    return artifactName.startsWith(ARTIFACT_PREFIX) && artifactName.endsWith(ARTIFACT_SUFFIX);
  }

  /** Summaries recorded by older plugins have no project. */
  public ReleaseSummary(
      final String url, @Nullable final String version, @Nullable final String project) {
    this.url = url;
    this.version = version;
    this.project = project;
  }

  public String getUrl() {
    return url;
  }

  @Nullable
  public String getVersion() {
    return version;
  }

  /** The name of the Octopus project the release belongs to. */
  @Nullable
  public String getProject() {
    return project;
  }

  public void writeTo(final OutputStream destination) throws IOException {
    final Properties properties = new Properties();
    properties.setProperty(URL_KEY, url);
    if (version != null) {
      properties.setProperty(VERSION_KEY, version);
    }
    if (project != null) {
      properties.setProperty(PROJECT_KEY, project);
    }
    properties.store(destination, "The Octopus Deploy release this build created");
  }

  /** Empty for anything that does not name a release, so a stale or truncated file is ignored. */
  public static Optional<ReleaseSummary> readFrom(final InputStream source) throws IOException {
    final Properties properties = new Properties();
    properties.load(source);

    final String url = properties.getProperty(URL_KEY);
    if (url == null || url.trim().isEmpty()) {
      return Optional.empty();
    }

    return Optional.of(
        new ReleaseSummary(
            url, properties.getProperty(VERSION_KEY), properties.getProperty(PROJECT_KEY)));
  }
}
