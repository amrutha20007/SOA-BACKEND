package com.bibliotech.rental.config;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;

import java.io.IOException;

/** Returns 401 when there is no valid token and 403 when the role is not allowed. */
final class SecurityErrorHandlers {

    private SecurityErrorHandlers() {}

    static AuthenticationEntryPoint unauthorized() {
        return (request, response, ex) -> {
            Object reason = request.getAttribute("jwtError");
            write(response, 401, "Unauthorized",
                    reason != null ? reason.toString() : "Authorization token is missing or invalid");
        };
    }

    static AccessDeniedHandler forbidden() {
        return (request, response, ex) ->
                write(response, 403, "Forbidden", "You do not have permission to perform this action");
    }

    private static void write(HttpServletResponse response, int status, String error, String message)
            throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.getWriter().write("{\"status\":" + status + ",\"error\":\"" + error
                + "\",\"message\":\"" + message + "\"}");
    }
}
