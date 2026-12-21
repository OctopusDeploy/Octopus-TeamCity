<%@ include file="/include-internal.jsp" %>
<%@ taglib prefix="props" tagdir="/WEB-INF/tags/props" %>
<%@ taglib prefix="l" tagdir="/WEB-INF/tags/layout" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%@ page import="octopus.teamcity.server.connection.OctopusConnectionUiData" %>
<jsp:useBean id="keys" class="octopus.teamcity.common.OctopusConstants"/>

<%
  pageContext.setAttribute("octopusConnections", OctopusConnectionUiData.availableConnections(request));
  pageContext.setAttribute("editConnectionUrl", OctopusConnectionUiData.editConnectionUrl(request));
  pageContext.setAttribute("buildFeaturesUrl", OctopusConnectionUiData.buildFeaturesUrl(request));
%>

<tr>
  <th>Connection:</th>
  <td>
    <props:selectProperty name="${keys.connectionIdKey}" id="octopusConnectionId" className="longField">
      <props:option value="">(Specify connection details inline)</props:option>
      <c:forEach var="conn" items="${octopusConnections}">
        <props:option value="${conn.id}"><c:out value="${conn.displayName}"/></props:option>
      </c:forEach>
    </props:selectProperty>
    <%-- Connection metadata exposed as HTML-escaped data attributes. JS reads these from the
         DOM rather than from server-interpolated JS string literals, so admin-entered space
         names cannot break or inject script. --%>
    <span id="octopusConnectionMeta" style="display:none;">
      <c:forEach var="conn" items="${octopusConnections}">
        <span class="octopusConnMeta"
              data-conn-id="<c:out value='${conn.id}'/>"
              data-conn-space="<c:out value='${conn.space}'/>"
              data-conn-space-id="<c:out value='${conn.spaceId}'/>"
              data-conn-oidc-warning="<c:out value='${conn.oidcWarning}'/>"
              data-conn-oidc-expected-var="<c:out value='${conn.oidcExpectedTokenVariable}'/>"
              data-conn-oidc-service-account="<c:out value='${conn.oidcServiceAccountId}'/>"></span>
      </c:forEach>
    </span>
    <span class="smallNote">
      Reuse a connection defined under
      <a href="${editConnectionUrl}" target="_blank">Project Settings &raquo; Connections</a>.
    </span>
    <span class="octopusOidcWarning octopusOidcPluginMissing error smallNote" style="display:none;">
      This connection authenticates using OIDC, but the teamcity-oidc-plugin is not installed or is
      disabled on this TeamCity server. Builds that use this connection fail until the plugin is
      installed and enabled.
    </span>
    <span class="octopusOidcWarning octopusOidcFeatureMissing error smallNote" style="display:none;">
      This connection authenticates using OIDC, but this build configuration has no OIDC Identity
      Token build feature referencing its connector. Add one on the
      <c:choose>
        <c:when test="${not empty buildFeaturesUrl}"><a href="${buildFeaturesUrl}">Build Features</a></c:when>
        <c:otherwise>Build Features</c:otherwise>
      </c:choose>
      page, or the build will fail to authenticate.
    </span>
    <span class="octopusOidcWarning octopusOidcTokenMismatch error smallNote" style="display:none;">
      The OIDC Identity Token build feature for this connector publishes its token under a different
      variable name than this connection expects (<code class="octopusExpectedVar"></code>), so the
      build will not be able to find the token. Update the
        <c:choose>
          <c:when test="${not empty buildFeaturesUrl}"><a href="${buildFeaturesUrl}">feature's</a></c:when>
          <c:otherwise>feature's</c:otherwise>
        </c:choose>
      token variable name to <code class="octopusExpectedVar"></code>.
    </span>
    <span class="octopusOidcWarning octopusOidcJwtPluginMissing error smallNote" style="display:none;">
      This connection authenticates with a TeamCity OIDC token, but the JetBrains OIDC JWT plugin is
      not installed or is disabled on this TeamCity server. Builds that use this connection fail until
      the plugin is installed and enabled.
    </span>
    <span class="octopusOidcWarning octopusOidcJwtFeatureMissing error smallNote" style="display:none;">
      This connection authenticates with a TeamCity OIDC token, but this build configuration has no
      enabled "OIDC Token (in build parameters)" build feature. Add one on the
      <c:choose>
        <c:when test="${not empty buildFeaturesUrl}"><a href="${buildFeaturesUrl}">Build Features</a></c:when>
        <c:otherwise>Build Features</c:otherwise>
      </c:choose>
      page with the audience <code class="octopusServiceAccountId"></code>, or the build will fail to
      authenticate.
    </span>
    <span class="octopusOidcWarning octopusOidcJwtAudienceMismatch error smallNote" style="display:none;">
      This connection authenticates with a TeamCity OIDC token, but no "OIDC Token (in build
      parameters)" build feature has <code class="octopusServiceAccountId"></code> as its only
      audience. Octopus refuses a token with any other audience, or with more than one.
    </span>
  </td>
</tr>

<script type="text/javascript">
  (function () {
    function getOctopusConnectionMetadataFor(connId) {
      const nodes = document.querySelectorAll("#octopusConnectionMeta .octopusConnMeta");
      for (let i = 0; i < nodes.length; i++) {
        if (nodes[i].getAttribute("data-conn-id") === connId) {
          return nodes[i];
        }
      }
      return null;
    }

    function toggleOctopusInlineConnectionFields() {
      const select = document.getElementById("octopusConnectionId");
      if (!select) return;
      const usingConnection = select.value !== "";
      const rows = document.querySelectorAll("tr.octopusInlineConnectionField");
      for (let i = 0; i < rows.length; i++) {
        rows[i].style.display = usingConnection ? "none" : "table-row";
      }

      // The step's Space name field is hidden when the selected connection defines its own
      // space (the connection's space is then used), otherwise it stays visible so it can be set per step.
      const spaceField = document.getElementById("${keys.spaceName}");
      const spaceRow = spaceField ? spaceField.closest("tr") : null;
      if (spaceRow) {
        // A connection may identify its space by id, by name, or both.
        let connSpace = "";
        if (usingConnection) {
          const meta = getOctopusConnectionMetadataFor(select.value);
          connSpace = meta
            ? (meta.getAttribute("data-conn-space") || meta.getAttribute("data-conn-space-id"))
            : "";
        }
        spaceRow.style.display = connSpace ? "none" : "table-row";
      }
    }

    function updateOctopusOidcWarning() {
      const select = document.getElementById("octopusConnectionId");
      if (!select) return;
      const pluginMissingEl = document.querySelector(".octopusOidcPluginMissing");
      const missingEl = document.querySelector(".octopusOidcFeatureMissing");
      const mismatchEl = document.querySelector(".octopusOidcTokenMismatch");
      const jwtPluginMissingEl = document.querySelector(".octopusOidcJwtPluginMissing");
      const jwtMissingEl = document.querySelector(".octopusOidcJwtFeatureMissing");
      const jwtMismatchEl = document.querySelector(".octopusOidcJwtAudienceMismatch");
      let warning = "none";
      let expectedVar = "";
      let serviceAccountId = "";
      if (select.value !== "") {
        const meta = getOctopusConnectionMetadataFor(select.value);
        if (meta) {
          warning = meta.getAttribute("data-conn-oidc-warning") || "none";
          expectedVar = meta.getAttribute("data-conn-oidc-expected-var") || "";
          serviceAccountId = meta.getAttribute("data-conn-oidc-service-account") || "";
        }
      }
      if (pluginMissingEl) {
        pluginMissingEl.style.display = warning === "plugin-missing" ? "" : "none";
      }
      if (missingEl) {
        missingEl.style.display = warning === "feature-missing" ? "" : "none";
      }
      if (mismatchEl) {
        mismatchEl.style.display = warning === "token-mismatch" ? "" : "none";
        const varSpans = mismatchEl.querySelectorAll(".octopusExpectedVar");
        for (let i = 0; i < varSpans.length; i++) {
          varSpans[i].textContent = expectedVar;
        }
      }
      const jwtWarnings = [
        [jwtPluginMissingEl, "jwt-plugin-missing"],
        [jwtMissingEl, "jwt-feature-missing"],
        [jwtMismatchEl, "jwt-audience-mismatch"]
      ];
      jwtWarnings.forEach(function (jwtWarning) {
        const element = jwtWarning[0];
        if (!element) return;
        element.style.display = warning === jwtWarning[1] ? "" : "none";
        element.querySelectorAll(".octopusServiceAccountId").forEach(function (idSpan) {
          idSpan.textContent = serviceAccountId;
        });
      });
    }

    $j(document).ready(function () {
      const select = document.getElementById("octopusConnectionId");
      if (select) {
        select.addEventListener("change", toggleOctopusInlineConnectionFields);
        select.addEventListener("change", updateOctopusOidcWarning);
        toggleOctopusInlineConnectionFields();
        updateOctopusOidcWarning();
      }
    });
  })();
</script>
