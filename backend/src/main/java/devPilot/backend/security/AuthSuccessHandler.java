package devPilot.backend.security;

import java.io.IOException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Component;

import devPilot.backend.services.EmailCodeService;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class AuthSuccessHandler implements AuthenticationSuccessHandler {
    private final EmailCodeService emailCodeService;
    private final SecurityContextRepository securityContextRepository;

    @Value("${app.frontend-url}")
    private String frontendUrl;

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
            Authentication authentication) throws IOException, ServletException {
        if (authentication instanceof OAuth2AuthenticationToken oauth
                && ("google".equals(oauth.getAuthorizedClientRegistrationId())
                        || "apple".equals(oauth.getAuthorizedClientRegistrationId()))) {
            try {
                if (!(authentication.getPrincipal() instanceof AppOidcUser principal)) {
                    throw new IllegalStateException("Federated sign-in returned an unexpected principal.");
                }
                emailCodeService.issue(request, principal.getUser().getId(), principal.getUser().getEmail());

                SecurityContext emptyContext = SecurityContextHolder.createEmptyContext();
                SecurityContextHolder.setContext(emptyContext);
                securityContextRepository.saveContext(emptyContext, request, response);
                response.sendRedirect(frontendUrl + "/auth/verify-email");
                return;
            } catch (RuntimeException ex) {
                SecurityContext emptyContext = SecurityContextHolder.createEmptyContext();
                SecurityContextHolder.setContext(emptyContext);
                securityContextRepository.saveContext(emptyContext, request, response);
                response.sendRedirect(frontendUrl + "/login?error=email_code");
                return;
            }
        }

        response.sendRedirect(frontendUrl + "/auth/callback");
    }
}
