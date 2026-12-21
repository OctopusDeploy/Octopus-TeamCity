<%@ include file="/include-internal.jsp" %>
<%@ taglib prefix="props" tagdir="/WEB-INF/tags/props" %>
<%@ taglib prefix="l" tagdir="/WEB-INF/tags/layout" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%@ page import="octopus.teamcity.server.connection.OctopusOidcConnectorsUiData" %>
<%@ page import="octopus.teamcity.server.connection.OidcPluginsUiData" %>

<%--
  ~ Copyright (c) Octopus Deploy and contributors. All rights reserved.
  ~
  ~ Licensed under the Apache License, Version 2.0 (the "License"); you may not use
  ~  these files except in compliance with the License. You may obtain a copy of the
  ~ License at
  ~
  ~ http://www.apache.org/licenses/LICENSE-2.0
  ~
  ~ Unless required by applicable law or agreed to in writing, software distributed
  ~ under the License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR
  ~ CONDITIONS OF ANY KIND, either express or implied. See the License for the
  ~ specific language governing permissions and limitations under the License.
  --%>
<jsp:useBean id="keys" class="octopus.teamcity.common.connection.ConnectionPropertyNames"/>
<jsp:useBean id="propertiesBean" scope="request" type="jetbrains.buildServer.controllers.BasePropertiesBean"/>
<c:set var="selectedApiKeySource" value="${empty propertiesBean.properties[keys.apiKeySourcePropertyName] ? 'key' : propertiesBean.properties[keys.apiKeySourcePropertyName]}"/>
<%
  pageContext.setAttribute("oidcConnectors", OctopusOidcConnectorsUiData.availableConnectors(request));
  pageContext.setAttribute("oidcInstalled", OidcPluginsUiData.isOctopusOidcInstalled());
  pageContext.setAttribute("oidcJwtInstalled", OidcPluginsUiData.isJetBrainsOidcJwtInstalled());
%>

<tr>
  <th>Connection Name:</th>
  <td>
    <props:textProperty name="${keys.displayName}" className="longField"/>
    <span class="error" id="error_${keys.displayName}"></span>
    <span class="smallNote">A uniquely distinguishable name for this connection.</span>
  </td>
</tr>
<tr class="octopusConnectionSetting octopusConnectionServer">
  <th>Octopus URL:<l:star/></th>
  <td>
    <props:textProperty name="${keys.serverUrlPropertyName}" className="longField"/>
    <span class="error" id="error_${keys.serverUrlPropertyName}"></span>
    <span class="smallNote">Specify the Octopus server URL (e.g. http(s)://{hostname}:{port}).</span>
  </td>
</tr>
<tr class="octopusConnectionSetting">
  <th>API key source:</th>
  <td>
    <props:selectProperty name="${keys.apiKeySourcePropertyName}" id="octopusApiKeySource" className="longField">
      <props:option value="key" selected="${selectedApiKeySource == 'key'}">Enter an API key</props:option>
      <props:option value="parameter" selected="${selectedApiKeySource == 'parameter'}">Reference a parameter</props:option>
      <c:if test="${not empty oidcConnectors and (oidcInstalled or selectedApiKeySource == 'oidc')}">
        <props:option value="oidc" selected="${selectedApiKeySource == 'oidc'}">Use an OIDC token</props:option>
      </c:if>
      <c:if test="${oidcJwtInstalled or selectedApiKeySource == 'oidc-jwt'}">
        <props:option value="oidc-jwt" selected="${selectedApiKeySource == 'oidc-jwt'}">Use a TeamCity OIDC token (JetBrains OIDC JWT plugin)</props:option>
      </c:if>
    </props:selectProperty>
    <span class="smallNote">How this connection supplies credentials to Octopus.</span>
  </td>
</tr>
<tr class="octopusApiKeyField octopusApiKeySource-key octopusConnectionSetting">
  <th>API key:<l:star/></th>
  <td>
    <props:passwordProperty name="${keys.apiKeyPropertyName}" className="longField"/>
    <span class="error" id="error_${keys.apiKeyPropertyName}"></span>
    <span class="smallNote">
      Create a <a href="https://oc.to/service-accounts">service account</a> in the
      Octopus web portal.
    </span>
  </td>
</tr>
<tr class="octopusApiKeyField octopusApiKeySource-parameter octopusConnectionSetting">
  <th>API key parameter:<l:star/></th>
  <td>
    <props:textProperty name="${keys.apiKeyParameterPropertyName}" className="longField"/>
    <span class="error" id="error_${keys.apiKeyParameterPropertyName}"></span>
    <span class="smallNote">A single parameter reference, e.g. <code>%octopus.apikey%</code>. Keep the secret in that parameter.</span>
  </td>
</tr>
<c:if test="${not empty oidcConnectors}">
  <tr class="octopusApiKeyField octopusApiKeySource-oidc octopusConnectionSetting">
    <th>OIDC connector:<l:star/></th>
    <td>
      <props:selectProperty name="${keys.oidcConnectionIdPropertyName}" className="longField">
        <props:option value="">-- Select an OIDC connector --</props:option>
        <c:forEach var="connector" items="${oidcConnectors}">
          <props:option value="${connector.id}"><c:out value="${connector.displayName}"/></props:option>
        </c:forEach>
      </props:selectProperty>
      <span class="error" id="error_${keys.oidcConnectionIdPropertyName}"></span>
      <span class="smallNote">
        An OIDC Identity Token connection.
      </span>
    </td>
  </tr>
</c:if>
<tr class="octopusApiKeyField octopusApiKeySource-oidc-jwt octopusConnectionSetting">
  <th>Service account id:<l:star/></th>
  <td>
    <props:textProperty name="${keys.oidcServiceAccountIdPropertyName}" className="longField"/>
    <span class="error" id="error_${keys.oidcServiceAccountIdPropertyName}"></span>
    <span class="smallNote">
      The id of the Octopus service account. Each build configuration needs an "OIDC Token (in build
      parameters)" build feature with this id as its only audience. Requires TeamCity 2025.11.1 or
      later. Spaces cannot be listed for this source; enter the space name.
    </span>
  </td>
</tr>
<jsp:include page="spacePicker.jsp">
  <jsp:param name="note" value="Space name - optional. If not provided, individual build steps can specify."/>
  <jsp:param name="octopusConnectionId" value="${requestScope.oauthConnectionBean.connectionId}"/>
</jsp:include>

<script type="text/javascript">
  (function () {
    function toggleApiKeySourceFields() {
      var select = document.getElementById("octopusApiKeySource");
      if (!select) return;
      var source = select.value;
      var rows = document.querySelectorAll("tr.octopusApiKeyField");
      for (var i = 0; i < rows.length; i++) {
        var matches = rows[i].classList.contains("octopusApiKeySource-" + source);
        rows[i].style.display = matches ? "table-row" : "none";
      }
    }

    $j(document).ready(function () {
      var select = document.getElementById("octopusApiKeySource");
      if (select) {
        select.addEventListener("change", toggleApiKeySourceFields);
        toggleApiKeySourceFields();
      }
    });
  })();
</script>
