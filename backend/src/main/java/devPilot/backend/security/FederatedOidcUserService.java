package devPilot.backend.security;

import java.util.Locale;

import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;

import devPilot.backend.entity.User;
import devPilot.backend.services.UserService;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class FederatedOidcUserService implements OAuth2UserService<OidcUserRequest, OidcUser> {
    private final UserService userService;
    private final OidcUserService delegate = new OidcUserService();

    @Override
    public OidcUser loadUser(OidcUserRequest request) throws OAuth2AuthenticationException {
        OidcUser oidcUser = delegate.loadUser(request);
        String email = oidcUser.getEmail();
        Object verifiedClaim = oidcUser.getClaim("email_verified");
        boolean emailVerified = Boolean.TRUE.equals(verifiedClaim)
                || "true".equalsIgnoreCase(String.valueOf(verifiedClaim));
        if (email == null || email.isBlank() || !emailVerified) {
            throw new OAuth2AuthenticationException(
                    new OAuth2Error("unverified_email"),
                    "The provider must return a verified email address.");
        }

        String provider = request.getClientRegistration().getRegistrationId().toLowerCase(Locale.ROOT);
        String avatar = oidcUser.getPicture();
        User user = userService.upsertFromFederatedLogin(
                provider,
                oidcUser.getSubject(),
                email,
                oidcUser.getFullName(),
                avatar);
        return new AppOidcUser(user, oidcUser);
    }
}
