package com.iflytek.skillhub.auth.policy;

import java.util.List;
import java.util.Set;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;

/**
 * Authoritative route-policy catalog shared by web security configuration,
 * API-token scope checks, and request-context projection.
 */
@Component
public class RouteSecurityPolicyRegistry {

    private static final List<RouteAuthorizationPolicy> AUTHORIZATION_POLICIES = List.of(
            RouteAuthorizationPolicy.permitAll(null, "/api/v1/health"),
            RouteAuthorizationPolicy.permitAll(null, "/api/v1/auth/providers"),
            RouteAuthorizationPolicy.permitAll(null, "/api/v1/auth/methods"),
            RouteAuthorizationPolicy.permitAll(null, "/api/v1/auth/me"),
            RouteAuthorizationPolicy.permitAll(null, "/api/v1/auth/session/bootstrap"),
            RouteAuthorizationPolicy.permitAll(null, "/api/v1/auth/direct/login"),
            RouteAuthorizationPolicy.permitAll(null, "/oauth2/authorization/**"),
            RouteAuthorizationPolicy.permitAll(null, "/login/oauth2/**"),
            RouteAuthorizationPolicy.permitAll(null, "/api/v1/auth/local/**"),
            RouteAuthorizationPolicy.permitAll(null, "/actuator/health"),
            RouteAuthorizationPolicy.permitAll(null, "/v3/api-docs/**"),
            RouteAuthorizationPolicy.permitAll(null, "/swagger-ui/**"),
            RouteAuthorizationPolicy.roles(null, "/actuator/prometheus", "SUPER_ADMIN", "AUDITOR"),
            RouteAuthorizationPolicy.authenticated(HttpMethod.GET, "/api/v1/skills/*/star"),
            RouteAuthorizationPolicy.authenticated(HttpMethod.GET, "/api/v1/skills/*/subscription"),
            RouteAuthorizationPolicy.authenticated(HttpMethod.PUT, "/api/v1/skills/*/star"),
            RouteAuthorizationPolicy.authenticated(HttpMethod.DELETE, "/api/v1/skills/*/star"),
            RouteAuthorizationPolicy.authenticated(HttpMethod.GET, "/api/web/skills/*/star"),
            RouteAuthorizationPolicy.authenticated(HttpMethod.GET, "/api/web/skills/*/subscription"),
            RouteAuthorizationPolicy.authenticated(HttpMethod.PUT, "/api/web/skills/*/star"),
            RouteAuthorizationPolicy.authenticated(HttpMethod.DELETE, "/api/web/skills/*/star"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/v1/skills/*/*"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/v1/skills/*/*/versions"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/v1/skills/*/*/versions/*"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/v1/skills/*/*/download"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/v1/skills/*/*/versions/*/download"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/v1/skills/*/*/versions/*/files"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/v1/skills/*/*/versions/*/file"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/v1/skills/*/*/resolve"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/v1/skills/*/*/tags"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/v1/skills/*/*/labels"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/v1/skills/*/*/tags/*/download"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/v1/skills/*/*/tags/*/files"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/v1/skills/*/*/tags/*/file"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/v1/labels"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/web/skills"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/web/skills/*/*"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/web/skills/*/*/versions"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/web/skills/*/*/versions/*"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/web/skills/*/*/download"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/web/skills/*/*/versions/*/download"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/web/skills/*/*/versions/*/files"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/web/skills/*/*/versions/*/file"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/web/skills/*/*/resolve"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/web/skills/*/*/tags"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/web/skills/*/*/labels"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/web/skills/*/*/tags/*/download"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/web/skills/*/*/tags/*/files"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/web/skills/*/*/tags/*/file"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/web/labels"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/web/knowledge-shares/**"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/web/skill-shares/*"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/web/skill-shares/*/documentation"),
            RouteAuthorizationPolicy.permitAll(HttpMethod.GET, "/api/web/skill-shares/*/download"),
            RouteAuthorizationPolicy.authenticated(HttpMethod.GET, "/api/web/skill-shares/settings/*"),
            RouteAuthorizationPolicy.authenticated(HttpMethod.PUT, "/api/web/skill-shares/settings/*"),
            // Team resource reads require an authenticated member.
            RouteAuthorizationPolicy.authenticated(HttpMethod.GET, "/api/web/knowledge/**"),
            RouteAuthorizationPolicy.roles(HttpMethod.DELETE, "/api/v1/skills/id/*", "SUPER_ADMIN"),
            RouteAuthorizationPolicy.roles(HttpMethod.DELETE, "/api/v1/skills/*/*", "SUPER_ADMIN"),
            RouteAuthorizationPolicy.authenticated(HttpMethod.DELETE, "/api/web/skills/id/*"),
            RouteAuthorizationPolicy.authenticated(HttpMethod.DELETE, "/api/web/skills/*/*"),
            RouteAuthorizationPolicy.authenticated(HttpMethod.GET, "/api/v1/namespaces"),
            RouteAuthorizationPolicy.authenticated(HttpMethod.GET, "/api/v1/namespaces/*"),
            RouteAuthorizationPolicy.authenticated(HttpMethod.GET, "/api/web/namespaces"),
            RouteAuthorizationPolicy.authenticated(HttpMethod.GET, "/api/web/namespaces/*"),
            RouteAuthorizationPolicy.authenticated(null, "/api/v1/admin/**")
    );

    private static final List<ApiTokenPolicy> API_TOKEN_POLICIES = List.of(
            // The MCP service checks a read-only token and the scope of each selected tool.
            ApiTokenPolicy.allow(HttpMethod.POST, "/api/v1/mcp"),
            ApiTokenPolicy.allow(HttpMethod.GET, "/api/v1/mcp"),
            ApiTokenPolicy.allow(HttpMethod.DELETE, "/api/v1/mcp"),
            ApiTokenPolicy.allow(null, "/api/v1/health"),
            ApiTokenPolicy.allow(null, "/api/v1/auth/providers"),
            ApiTokenPolicy.allow(null, "/api/v1/auth/methods"),
            ApiTokenPolicy.allow(null, "/api/v1/auth/me"),
            // Skill and knowledge are separate token domains: skill routes need skill:read and
            // knowledge routes need knowledge:read, so a token granted one cannot reach the other.
            ApiTokenPolicy.require(HttpMethod.GET, "/api/v1/skills/**", "skill:read"),
            ApiTokenPolicy.require(HttpMethod.GET, "/api/web/skills", "skill:read"),
            ApiTokenPolicy.require(HttpMethod.GET, "/api/web/skills/**", "skill:read"),
            ApiTokenPolicy.allow(HttpMethod.GET, "/api/v1/labels"),
            ApiTokenPolicy.allow(HttpMethod.GET, "/api/web/labels"),
            ApiTokenPolicy.require(HttpMethod.PUT, "/api/v1/skills/*/star", "skill:read"),
            ApiTokenPolicy.require(HttpMethod.DELETE, "/api/v1/skills/*/star", "skill:read"),
            ApiTokenPolicy.require(HttpMethod.PUT, "/api/web/skills/*/star", "skill:read"),
            ApiTokenPolicy.require(HttpMethod.DELETE, "/api/web/skills/*/star", "skill:read"),
            ApiTokenPolicy.allow(HttpMethod.GET, "/api/v1/namespaces"),
            ApiTokenPolicy.allow(HttpMethod.GET, "/api/v1/namespaces/*"),
            ApiTokenPolicy.allow(HttpMethod.GET, "/api/web/namespaces"),
            ApiTokenPolicy.allow(HttpMethod.GET, "/api/web/namespaces/*"),
            // A team guide is readable with any token; membership and the token's namespace scope apply.
            ApiTokenPolicy.allow(HttpMethod.GET, "/api/v1/namespaces/*/guide"),
            // Read-only personal and knowledge surfaces for API tokens (e.g. MCP clients). Only
            // the versioned /api/v1 routes are opened, GET only; /api/web stays session-only and
            // every knowledge or /me write still has no token policy. Knowledge needs the opt-in
            // knowledge:read scope, which default tokens do not carry. Membership, visibility and
            // the download capability are enforced by the same services web sessions use.
            ApiTokenPolicy.require(HttpMethod.GET, "/api/v1/me/skills", "skill:read"),
            ApiTokenPolicy.require(HttpMethod.GET, "/api/v1/me/stars", "skill:read"),
            ApiTokenPolicy.require(HttpMethod.GET, "/api/v1/me/subscriptions", "skill:read"),
            ApiTokenPolicy.allow(HttpMethod.GET, "/api/v1/me/namespaces"),
            ApiTokenPolicy.allow(HttpMethod.GET, "/api/v1/me/namespaces/page"),
            // Read-only storage usage, so CLI/MCP clients can check room before uploading.
            ApiTokenPolicy.allow(HttpMethod.GET, "/api/v1/me/storage-quota"),
            ApiTokenPolicy.require(HttpMethod.GET, "/api/v1/knowledge/bases", "knowledge:read"),
            ApiTokenPolicy.require(HttpMethod.GET, "/api/v1/knowledge/bases/*/*", "knowledge:read"),
            ApiTokenPolicy.require(HttpMethod.GET, "/api/v1/knowledge/bases/*/*/folders", "knowledge:read"),
            ApiTokenPolicy.require(HttpMethod.GET, "/api/v1/knowledge/bases/*/*/documents", "knowledge:read"),
            ApiTokenPolicy.require(HttpMethod.GET, "/api/v1/knowledge/bases/*/*/download-manifest", "knowledge:read"),
            ApiTokenPolicy.require(HttpMethod.GET, "/api/v1/knowledge/documents/search", "knowledge:read"),
            ApiTokenPolicy.require(HttpMethod.GET, "/api/v1/knowledge/documents/*", "knowledge:read"),
            ApiTokenPolicy.require(HttpMethod.GET, "/api/v1/knowledge/documents/*/versions", "knowledge:read"),
            ApiTokenPolicy.require(HttpMethod.GET, "/api/v1/knowledge/documents/*/content", "knowledge:read"),
            ApiTokenPolicy.require(HttpMethod.GET, "/api/v1/knowledge/documents/*/text", "knowledge:read"),
            ApiTokenPolicy.require(HttpMethod.GET, "/api/v1/knowledge/documents/*/images", "knowledge:read"),
            ApiTokenPolicy.require(HttpMethod.GET, "/api/v1/knowledge/documents/*/images/*/content", "knowledge:read"),
            ApiTokenPolicy.allow(null, "/actuator/health"),
            ApiTokenPolicy.allow(null, "/v3/api-docs/**"),
            ApiTokenPolicy.allow(null, "/swagger-ui/**"),
            ApiTokenPolicy.require(null, "/api/v1/tokens", "token:manage"),
            ApiTokenPolicy.require(null, "/api/v1/tokens/**", "token:manage"),
            ApiTokenPolicy.require(HttpMethod.DELETE, "/api/v1/skills/id/*", "skill:delete"),
            ApiTokenPolicy.require(HttpMethod.DELETE, "/api/v1/skills/*/*", "skill:delete"),
            ApiTokenPolicy.require(HttpMethod.DELETE, "/api/v1/skills/*/*/versions/*", "skill:delete"),
            ApiTokenPolicy.require(HttpMethod.DELETE, "/api/web/skills/*/*/versions/*", "skill:delete"),
            ApiTokenPolicy.require(HttpMethod.POST, "/api/v1/skills/*/*/archive", "skill:publish"),
            ApiTokenPolicy.require(HttpMethod.POST, "/api/v1/skills/*/*/unarchive", "skill:publish"),
            ApiTokenPolicy.require(HttpMethod.POST, "/api/web/skills/*/*/archive", "skill:publish"),
            ApiTokenPolicy.require(HttpMethod.POST, "/api/web/skills/*/*/unarchive", "skill:publish"),
            ApiTokenPolicy.require(HttpMethod.POST, "/api/v1/skills/*/*/versions/*/withdraw-review", "skill:publish"),
            ApiTokenPolicy.require(HttpMethod.POST, "/api/web/skills/*/*/versions/*/withdraw-review", "skill:publish"),
            ApiTokenPolicy.require(HttpMethod.POST, "/api/v1/skills/*/*/versions/*/rerelease", "skill:publish"),
            ApiTokenPolicy.require(HttpMethod.POST, "/api/web/skills/*/*/versions/*/rerelease", "skill:publish"),
            ApiTokenPolicy.require(HttpMethod.POST, "/api/v1/skills/*/*/submit-review", "skill:publish"),
            ApiTokenPolicy.require(HttpMethod.POST, "/api/web/skills/*/*/submit-review", "skill:publish"),
            ApiTokenPolicy.require(HttpMethod.POST, "/api/v1/skills/*/*/confirm-publish", "skill:publish"),
            ApiTokenPolicy.require(HttpMethod.POST, "/api/web/skills/*/*/confirm-publish", "skill:publish"),
            ApiTokenPolicy.require(HttpMethod.POST, "/api/v1/skills/*/*/versions/*/yank", "skill:publish"),
            ApiTokenPolicy.require(HttpMethod.POST, "/api/web/skills/*/*/versions/*/yank", "skill:publish"),
            ApiTokenPolicy.require(HttpMethod.POST, "/api/v1/skills/*/publish", "skill:publish"),
            ApiTokenPolicy.require(HttpMethod.POST, "/api/v1/skills/*/versions/*/security-audit/retry", "skill:publish"),
            ApiTokenPolicy.require(HttpMethod.POST, "/api/web/skills/*/publish", "skill:publish")
    );

    /**
     * Authorization routes that intentionally have no API-token counterpart, keyed as
     * {@code "<METHOD|ANY> <pattern>"} to match {@link #routeKey(HttpMethod, String)}.
     *
     * <p>These are browser surfaces: visitor shares, interactive login flows, the admin console,
     * and skill deletion through the web surface, which goes through {@code /api/v1} with the
     * {@code skill:delete} scope instead. Bearer tokens are
     * deliberately rejected on exactly these routes and nowhere else &mdash; anything else the
     * authorization list opens must also be reachable with a token holding the required scope.</p>
     */
    private static final Set<String> SESSION_ONLY_ROUTES = Set.of(
            "GET /api/web/knowledge/**",
            "GET /api/web/knowledge-shares/**",
            "GET /api/web/skill-shares/*",
            "GET /api/web/skill-shares/*/documentation",
            "GET /api/web/skill-shares/*/download",
            "GET /api/web/skill-shares/settings/*",
            "PUT /api/web/skill-shares/settings/*",
            "ANY /api/v1/auth/session/bootstrap",
            "ANY /api/v1/auth/direct/login",
            "ANY /api/v1/auth/local/**",
            "ANY /api/v1/admin/**",
            "DELETE /api/web/skills/id/*",
            "DELETE /api/web/skills/*/*"
    );

    private final AntPathMatcher pathMatcher = new AntPathMatcher();

    public List<RouteAuthorizationPolicy> authorizationPolicies() {
        return AUTHORIZATION_POLICIES;
    }

    /**
     * Resolves the first matching authorization policy for a request. Routes not
     * listed in the catalog follow Spring Security's authenticated fallback.
     */
    public AccessLevel accessLevel(String method, String path) {
        if (path == null) {
            return AccessLevel.AUTHENTICATED;
        }
        return AUTHORIZATION_POLICIES.stream()
                .filter(policy -> policy.matches(method, path, pathMatcher))
                .map(RouteAuthorizationPolicy::accessLevel)
                .findFirst()
                .orElse(AccessLevel.AUTHENTICATED);
    }

    /**
     * Authorization routes that are deliberately unreachable with an API token.
     */
    public Set<String> sessionOnlyRoutes() {
        return SESSION_ONLY_ROUTES;
    }

    /**
     * Stable key for a route in the authorization list, used to pair it with
     * {@link #sessionOnlyRoutes()}.
     */
    public static String routeKey(HttpMethod method, String pattern) {
        return (method == null ? "ANY" : method.name()) + " " + pattern;
    }

    /**
     * Returns the application-relative request path used by security policies.
     *
     * <p>When a reverse proxy supplies {@code X-Forwarded-Prefix}, Spring exposes
     * that external prefix through {@code getRequestURI()} while keeping the
     * application route in {@code getServletPath()}. Security filters must match
     * the latter or bearer authentication is skipped for sub-path deployments.</p>
     */
    public static String requestPath(HttpServletRequest request) {
        String servletPath = request.getServletPath();
        if (servletPath != null && !servletPath.isBlank()) {
            return servletPath;
        }
        return request.getRequestURI();
    }

    public ApiTokenAuthorizationDecision authorizeApiToken(String method, String path, Set<String> tokenScopes) {
        if (!isApiPath(path)) {
            return ApiTokenAuthorizationDecision.allow();
        }

        for (ApiTokenPolicy policy : API_TOKEN_POLICIES) {
            if (!policy.matches(method, path, pathMatcher)) {
                continue;
            }
            if (policy.requiredScope() == null || tokenScopes.contains(policy.requiredScope())) {
                return ApiTokenAuthorizationDecision.allow();
            }
            return ApiTokenAuthorizationDecision.missingScope(policy.requiredScope());
        }

        return ApiTokenAuthorizationDecision.unsupported(path);
    }

    public boolean shouldIgnoreCsrf(String method, String path, String authorizationHeader) {
        return shouldIgnoreCsrf(method, path, authorizationHeader, false);
    }

    public boolean shouldIgnoreCsrf(String method, String path, String authorizationHeader, boolean hasSessionCookie) {
        return !hasSessionCookie && authorizationHeader != null && authorizationHeader.startsWith("Bearer ");
    }

    public boolean shouldProjectRequestContext(String path) {
        return path != null && path.startsWith("/api/");
    }

    private boolean isApiPath(String path) {
        return shouldProjectRequestContext(path);
    }

    public record ApiTokenAuthorizationDecision(boolean allowed, String requiredScope, String message) {
        public static ApiTokenAuthorizationDecision allow() {
            return new ApiTokenAuthorizationDecision(true, null, null);
        }

        public static ApiTokenAuthorizationDecision missingScope(String requiredScope) {
            return new ApiTokenAuthorizationDecision(false, requiredScope, "Missing API token scope: " + requiredScope);
        }

        public static ApiTokenAuthorizationDecision unsupported(String path) {
            return new ApiTokenAuthorizationDecision(false, null, "API token cannot access endpoint: " + path);
        }
    }

    public enum AccessLevel {
        PERMIT_ALL,
        AUTHENTICATED,
        ROLE_PROTECTED
    }

    public record RouteAuthorizationPolicy(HttpMethod method, String pattern, AccessLevel accessLevel, String[] roles) {
        public static RouteAuthorizationPolicy permitAll(HttpMethod method, String pattern) {
            return new RouteAuthorizationPolicy(method, pattern, AccessLevel.PERMIT_ALL, new String[0]);
        }

        public static RouteAuthorizationPolicy authenticated(HttpMethod method, String pattern) {
            return new RouteAuthorizationPolicy(method, pattern, AccessLevel.AUTHENTICATED, new String[0]);
        }

        public static RouteAuthorizationPolicy roles(HttpMethod method, String pattern, String... roles) {
            return new RouteAuthorizationPolicy(method, pattern, AccessLevel.ROLE_PROTECTED, roles);
        }

        public RequestMatcher toRequestMatcher() {
            return method == null
                    ? new AntPathRequestMatcher(pattern)
                    : new AntPathRequestMatcher(pattern, method.name());
        }

        boolean matches(String requestMethod, String requestPath, AntPathMatcher matcher) {
            if (method != null && (requestMethod == null || !method.name().equalsIgnoreCase(requestMethod))) {
                return false;
            }
            return matcher.match(pattern, requestPath);
        }
    }

    private record ApiTokenPolicy(HttpMethod method, String pattern, String requiredScope) {
        static ApiTokenPolicy allow(HttpMethod method, String pattern) {
            return new ApiTokenPolicy(method, pattern, null);
        }

        static ApiTokenPolicy require(HttpMethod method, String pattern, String requiredScope) {
            return new ApiTokenPolicy(method, pattern, requiredScope);
        }

        boolean matches(String requestMethod, String requestPath, AntPathMatcher matcher) {
            if (method != null && (requestMethod == null || !method.name().equalsIgnoreCase(requestMethod))) {
                return false;
            }
            return matcher.match(pattern, requestPath);
        }
    }
}
