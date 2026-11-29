package com.agendaSa.auth.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;

import java.sql.SQLException;
import java.util.Set;

final class AuthFailureDiagnostics {
    private static final Logger LOG = LoggerFactory.getLogger(AuthFailureDiagnostics.class);
    private static final Set<String> OAUTH_CODES = Set.of(
            "authorization_request_not_found", "invalid_state_parameter", "access_denied",
            "invalid_grant", "invalid_client", "invalid_token_response", "invalid_id_token",
            "invalid_nonce", "invalid_user_info_response", "invalid_request",
            "server_error", "temporarily_unavailable");

    private AuthFailureDiagnostics() {}

    static void provider(AuthenticationException error, boolean invitationContext) {
        record("provider", oauthCode(error), invitationContext);
    }

    static void local(RuntimeException error, boolean invitationContext) {
        if (error instanceof DataAccessException) {
            String code = "database_error";
            Throwable cause = error;
            for (int depth = 0; cause != null && depth < 10; depth++, cause = cause.getCause()) {
                if (cause instanceof SQLException sql && sql.getSQLState() != null
                        && sql.getSQLState().matches("[0-9A-Z]{5}")) code = sql.getSQLState();
            }
            record("database", code, invitationContext);
        } else record("identity", oauthCode(error), invitationContext);
    }

    private static String oauthCode(Throwable error) {
        String code = "authentication_error";
        Throwable cause = error;
        for (int depth = 0; cause != null && depth < 10; depth++, cause = cause.getCause()) {
            if (cause instanceof OAuth2AuthenticationException oauth) {
                String candidate = oauth.getError().getErrorCode();
                if (OAUTH_CODES.contains(candidate)) code = candidate;
                else if (code.equals("authentication_error")) code = "other_oauth_error";
            }
        }
        return code;
    }

    private static void record(String stage, String code, boolean invitationContext) {
        // Never log exception messages, stack traces, state, cookies or identity claims.
        LOG.warn("oidc_login_failed stage={} code={} invitation_context={}",
                stage, code, invitationContext ? "present" : "absent");
    }
}
