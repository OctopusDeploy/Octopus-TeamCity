package octopus.teamcity.server;

import java.util.Collections;
import java.util.List;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import jetbrains.buildServer.controllers.BaseController;
import jetbrains.buildServer.serverSide.SBuild;
import jetbrains.buildServer.serverSide.SBuildServer;
import jetbrains.buildServer.web.openapi.PagePlaces;
import jetbrains.buildServer.web.openapi.PlaceId;
import jetbrains.buildServer.web.openapi.PluginDescriptor;
import jetbrains.buildServer.web.openapi.PluginUIContext;
import jetbrains.buildServer.web.openapi.SimplePageExtension;
import jetbrains.buildServer.web.openapi.WebControllerManager;
import octopus.teamcity.common.ReleaseSummary;
import org.jetbrains.annotations.NotNull;
import org.springframework.web.servlet.ModelAndView;

/**
 * Puts the releases a build created onto the Overview tab of the current TeamCity UI, from what its
 * steps recorded. The classic build page shows them through {@link OctopusReleaseLinkExtension}.
 *
 * <p>The current UI fetches the Overview fragment from this controller, and identifies the build
 * only through the {@link PluginUIContext} it attaches to the request. A request without that
 * context, or for a build that created no release, renders nothing.
 */
public class OctopusReleaseOverviewController extends BaseController {

  static final String PATH = "/octopus/releaseOverview.html";

  private static final PlaceId BUILD_OVERVIEW = new PlaceId("SAKURA_BUILD_OVERVIEW");

  private final SBuildServer server;
  private final PluginDescriptor pluginDescriptor;

  public OctopusReleaseOverviewController(
      final PagePlaces pagePlaces,
      final PluginDescriptor pluginDescriptor,
      final WebControllerManager controllerManager,
      final SBuildServer server) {
    this.server = server;
    this.pluginDescriptor = pluginDescriptor;

    final SimplePageExtension extension = new SimplePageExtension(pagePlaces);
    extension.setPluginName(pluginDescriptor.getPluginName());
    extension.setPlaceId(BUILD_OVERVIEW);
    extension.setIncludeUrl(PATH);
    extension.register();

    controllerManager.registerController(PATH, this);
  }

  @Override
  protected ModelAndView doHandle(
      @NotNull final HttpServletRequest request, @NotNull final HttpServletResponse response) {
    final ModelAndView view =
        new ModelAndView(pluginDescriptor.getPluginResourcesPath("octopusReleaseLink.jsp"));
    view.addObject("octopusReleases", releasesOf(request));
    view.addObject(
        "octopusLogoPath", pluginDescriptor.getPluginResourcesPath(ReleaseSummaries.LOGO));
    return view;
  }

  private List<ReleaseSummary> releasesOf(final HttpServletRequest request) {
    final Long buildId = PluginUIContext.getFromRequest(request).getBuildId();
    if (buildId == null) {
      return Collections.emptyList();
    }

    // A queued build has no build instance yet.
    final SBuild build = server.findBuildInstanceById(buildId);
    return ReleaseSummaries.forRequest(request, build);
  }
}
