<%@ include file="/include-internal.jsp"%>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>

<%-- Overview sections have no margins of their own; 32px matches the space between the ones above. --%>
<c:if test="${not empty octopusReleases}">
  <div style="margin-bottom: 32px;">
    <c:forEach var="release" items="${octopusReleases}">
      <div class="octopusRelease">
        <img src="<c:url value='${octopusLogoPath}'/>" alt="" width="16" height="16" style="vertical-align: text-bottom;"/>
        <c:out value="${empty release.project ? 'Octopus Deploy' : release.project}"/> release:
        <a href="<c:out value='${release.url}'/>" target="_blank" rel="noreferrer noopener">
          <c:out value="${empty release.version ? release.url : release.version}"/>
        </a>
      </div>
    </c:forEach>
  </div>
</c:if>
