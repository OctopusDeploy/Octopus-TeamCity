package octopus.teamcity.e2e.dsl;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.function.Predicate;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Resolves a plugin zip that the e2e stack installs: a local file named by an environment variable,
 * or else a zip asset of a GitHub repository's latest release, downloaded on demand and cached by
 * release tag and asset name under the temp dir.
 */
final class GitHubReleaseZip {
  private static final String USER_AGENT = "octopus-teamcity-e2e";
  private static final int CONNECT_TIMEOUT_MILLIS = (int) Duration.ofSeconds(15).toMillis();
  private static final int READ_TIMEOUT_MILLIS = (int) Duration.ofMinutes(2).toMillis();

  private GitHubReleaseZip() {}

  /**
   * Returns the file named by {@code overrideEnvironmentVariable} when it is set, otherwise the
   * first asset of {@code repository}'s latest release whose name {@code assetName} accepts.
   */
  static Path resolve(
      final String overrideEnvironmentVariable,
      final String repository,
      final Predicate<String> assetName,
      final String cacheDirectoryName)
      throws IOException {
    final String override = System.getenv(overrideEnvironmentVariable);
    if (override != null && !override.isEmpty()) {
      final Path local = Paths.get(override);
      if (!Files.isRegularFile(local)) {
        throw new IllegalStateException(
            overrideEnvironmentVariable + " does not point at an existing file: " + override);
      }
      return local;
    }

    final Asset asset = latestAsset(repository, assetName);
    final Path cacheDir = Paths.get(System.getProperty("java.io.tmpdir"), cacheDirectoryName);
    Files.createDirectories(cacheDir);
    final Path cached = cacheFileFor(cacheDir, asset.tag + "-" + asset.name);
    if (Files.isRegularFile(cached) && Files.size(cached) > 0) {
      return cached;
    }
    download(asset.downloadUrl, cached);
    return cached;
  }

  /**
   * Resolves the cache file for a release asset, guarding against path traversal: the name comes
   * from a remote HTTP response, so only its final path segment is used, it must match a strict
   * zip-name whitelist, and the result must stay inside the cache directory.
   */
  private static Path cacheFileFor(final Path cacheDir, final String cacheName) {
    final String fileName = Paths.get(cacheName).getFileName().toString();
    if (!fileName.matches("[A-Za-z0-9._-]+\\.zip")) {
      throw new IllegalStateException("Unexpected release asset name: " + cacheName);
    }
    final Path resolved = cacheDir.resolve(fileName).normalize();
    if (!resolved.startsWith(cacheDir)) {
      throw new IllegalStateException("Refusing to cache outside " + cacheDir + ": " + resolved);
    }
    return resolved;
  }

  private static Asset latestAsset(final String repository, final Predicate<String> assetName)
      throws IOException {
    final String latestReleaseApi =
        "https://api.github.com/repos/" + repository + "/releases/latest";
    final HttpURLConnection connection = open(latestReleaseApi);
    connection.setRequestProperty("Accept", "application/vnd.github+json");
    final String token = System.getenv("GITHUB_TOKEN");
    if (token != null && !token.isEmpty()) {
      connection.setRequestProperty("Authorization", "Bearer " + token);
    }
    final int status = connection.getResponseCode();
    if (status != 200) {
      throw new IOException(
          "GitHub API " + latestReleaseApi + " returned " + status + ": " + errorBody(connection));
    }
    final String body = readUtf8(connection.getInputStream());
    final JsonObject release = JsonParser.parseString(body).getAsJsonObject();
    final String tag = release.get("tag_name").getAsString();
    final JsonArray assets = release.getAsJsonArray("assets");
    for (final JsonElement element : assets) {
      final JsonObject asset = element.getAsJsonObject();
      final String name = asset.get("name").getAsString();
      if (assetName.test(name)) {
        return new Asset(tag, name, asset.get("browser_download_url").getAsString());
      }
    }
    throw new IllegalStateException(
        "No matching asset on the latest " + repository + " release (" + tag + ")");
  }

  private static void download(final String url, final Path destination) throws IOException {
    final HttpURLConnection connection = open(url);
    connection.setInstanceFollowRedirects(true); // release asset URLs 302 to a storage host
    final int status = connection.getResponseCode();
    if (status != 200) {
      throw new IOException("Downloading " + url + " returned " + status);
    }
    final Path partial = Files.createTempFile(destination.getParent(), "release-asset", ".part");
    try (InputStream in = connection.getInputStream()) {
      Files.copy(in, partial, StandardCopyOption.REPLACE_EXISTING);
    }
    Files.move(partial, destination, StandardCopyOption.REPLACE_EXISTING);
  }

  private static HttpURLConnection open(final String url) throws IOException {
    final HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
    connection.setRequestProperty("User-Agent", USER_AGENT);
    connection.setConnectTimeout(CONNECT_TIMEOUT_MILLIS);
    connection.setReadTimeout(READ_TIMEOUT_MILLIS);
    return connection;
  }

  private static String readUtf8(final InputStream in) throws IOException {
    try (InputStream stream = in) {
      final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
      final byte[] chunk = new byte[8192];
      int read;
      while ((read = stream.read(chunk)) != -1) {
        buffer.write(chunk, 0, read);
      }
      return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
    }
  }

  private static String errorBody(final HttpURLConnection connection) {
    try (InputStream error = connection.getErrorStream()) {
      return error == null ? "(no body)" : readUtf8(error);
    } catch (final IOException readFailure) {
      return "(unreadable error body: " + readFailure.getMessage() + ")";
    }
  }

  private static final class Asset {
    private final String tag;
    private final String name;
    private final String downloadUrl;

    private Asset(final String tag, final String name, final String downloadUrl) {
      this.tag = tag;
      this.name = name;
      this.downloadUrl = downloadUrl;
    }
  }
}
