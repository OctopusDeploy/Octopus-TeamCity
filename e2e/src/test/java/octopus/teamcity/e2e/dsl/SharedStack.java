package octopus.teamcity.e2e.dsl;

/**
 * Provides the {@link OctopusTeamCityStack}s shared across the whole e2e suite so the expensive
 * TeamCity / agent / Octopus / MSSQL containers boot once instead of per test.
 *
 * <p>The stack (the full flavour, with an agent and Octopus) is started lazily on first use and
 * reaped by Testcontainers/Ryuk at JVM exit. It is marked shared, so the {@code try (... =
 * SharedStack.full())} blocks in the tests do not stop it on close. {@link #jetBrainsOidc()} is a
 * second stack of the same shape on the newer TeamCity that JetBrains' {@code oidc-jwt} plugin
 * needs; only the tests of that plugin use it.
 *
 * <p>Tests stay isolated by using unique TeamCity resource ids (project / build-type) and unique
 * Octopus project and environment names; the suite runs single-threaded ({@code maxParallelForks =
 * 1}), so there is no concurrent access to the shared server.
 */
public final class SharedStack {

  private static OctopusTeamCityStack full;
  private static OctopusTeamCityStack jetBrainsOidc;

  private SharedStack() {}

  /** Returns the suite-wide stack, starting it on first call. */
  public static synchronized OctopusTeamCityStack full() throws Exception {
    if (full == null) {
      final OctopusTeamCityStack started = OctopusTeamCityStack.startWithAgentAndOctopus();
      started.markShared();
      full = started;
    }
    return full;
  }

  /**
   * Returns the suite-wide stack on the newer TeamCity with JetBrains' {@code oidc-jwt} plugin
   * installed, starting it on first call.
   */
  public static synchronized OctopusTeamCityStack jetBrainsOidc() throws Exception {
    if (jetBrainsOidc == null) {
      final OctopusTeamCityStack started =
          OctopusTeamCityStack.startWithAgentAndOctopusForJetBrainsOidc();
      started.markShared();
      jetBrainsOidc = started;
    }
    return jetBrainsOidc;
  }
}
