package com.hungthinh.hungthinh.models.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.util.UrlPathHelper;

public final class RequestPaths {
    private RequestPaths() {}
    /** Match the decoded application path even with a context path or a servlet path-prefix mapping. */
    public static String applicationPath(HttpServletRequest request) {
        return UrlPathHelper.defaultInstance.getPathWithinApplication(request);
    }
}
