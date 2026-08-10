package com.digitalasset.demo.security;

import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

public class AuthUtils {
  private final AuthenticatedPartyProvider authenticatedPartyProvider;
  private final Auth auth;
  private static final Logger logger = LoggerFactory.getLogger(AuthUtils.class);

  AuthUtils(AuthenticatedPartyProvider authenticatedPartyProvider, Auth auth) {
    this.authenticatedPartyProvider = authenticatedPartyProvider;
    this.auth = auth;
  }

  /**
   * The authenticated party, provided it is an administrator of this backend.
   *
   * <p>Grounded on {@code ROLE_ADMIN} rather than on a particular party id. Before the split there
   * was one party the backend could act as and being it was the same thing as being the
   * administrator; now there are three, and any of them may be the one logged in. The role comes
   * from the tenant's {@code internal} flag in shared-secret mode and from holding a token issued
   * by the backend's own issuer in oauth2 mode.
   */
  public <T> CompletableFuture<ResponseEntity<T>> asAdminParty(
      Function<String, CompletableFuture<ResponseEntity<T>>> cf) {
    return asAuthenticatedParty(
        party -> {
          if (isAdmin()) {
            return cf.apply(party);
          } else {
            logger.error("Access denied: authenticated party '{}' is not an administrator.", party);
            return CompletableFuture.completedFuture(
                ResponseEntity.status(HttpStatus.FORBIDDEN).build());
          }
        });
  }

  private boolean isAdmin() {
    var authentication = SecurityContextHolder.getContext().getAuthentication();
    return authentication != null
        && authentication.getAuthorities().stream()
            .map(GrantedAuthority::getAuthority)
            .anyMatch("ROLE_ADMIN"::equals);
  }

  public <T> CompletableFuture<ResponseEntity<T>> asAuthenticatedParty(
      Function<String, CompletableFuture<ResponseEntity<T>>> cf) {
    return authenticatedPartyProvider
        .getParty()
        .map(cf)
        .orElseGet(
            () -> {
              logger.error(
                  "Authentication failed: no authenticated party present in the security context");
              return CompletableFuture.completedFuture(
                  ResponseEntity.status(HttpStatus.UNAUTHORIZED).build());
            });
  }

  public boolean isOAuth2Enabled() {
    return auth == Auth.OAUTH2;
  }

  public boolean isSharedSecretEnabled() {
    return auth == Auth.SHARED_SECRET;
  }
}
