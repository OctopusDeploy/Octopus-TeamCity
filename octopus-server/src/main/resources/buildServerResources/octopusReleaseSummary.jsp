<%@ include file="/include-internal.jsp"%>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>

<table class="statusTable octopusRelease">
  <c:forEach var="release" items="${octopusReleases}">
    <tr>
      <td class="st labels">Octopus release:</td>
      <td class="st">
        <img src="<c:url value='${octopusLogoPath}'/>" alt="" width="16" height="16" style="vertical-align: text-bottom;"/>
        <a href="<c:out value='${release.url}'/>" target="_blank" rel="noreferrer noopener">
          <c:out value="${empty release.version ? release.url : release.version}"/>
        </a>
      </td>
    </tr>
  </c:forEach>
</table>
