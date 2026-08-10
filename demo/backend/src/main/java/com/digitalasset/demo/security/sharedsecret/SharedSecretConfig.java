// Copyright (c) 2026, Digital Asset (Switzerland) GmbH and/or its affiliates. All rights reserved.
// SPDX-License-Identifier: 0BSD

package com.digitalasset.demo.security.sharedsecret;

import com.digitalasset.demo.config.SecurityConfig;
import com.digitalasset.demo.repository.TenantPropertiesRepository;
import com.digitalasset.demo.security.Auth;
import com.digitalasset.demo.security.AuthenticatedPartyProvider;
import com.digitalasset.demo.security.AuthenticatedUserProvider;
import com.digitalasset.demo.security.TokenProvider;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.provisioning.UserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
@Profile("shared-secret")
public class SharedSecretConfig {

  private final TenantPropertiesRepository tenantPropertiesRepository;
  private final SecurityConfig securityConfig;

  public SharedSecretConfig(
      TenantPropertiesRepository tenantPropertiesRepository, SecurityConfig securityConfig) {
    this.tenantPropertiesRepository = tenantPropertiesRepository;
    this.securityConfig = securityConfig;
  }

  @Bean
  public Auth auth() {
    return Auth.SHARED_SECRET;
  }

  @Bean
  public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
    http.csrf(csrf -> csrf.disable())
        .authorizeHttpRequests(
            authorize ->
                authorize
                    .dispatcherTypeMatchers(DispatcherType.ERROR)
                    .permitAll()
                    .requestMatchers(
                        HttpMethod.GET,
                        "/login",
                        "/user",
                        "/login-links",
                        "/feature-flags",
                        "/error",
                        "/oauth2/authorization/**")
                    .permitAll()
                    .requestMatchers(HttpMethod.POST, "/logout")
                    .permitAll()
                    .requestMatchers(HttpMethod.GET, "/actors")
                    .permitAll()
                    .requestMatchers("/admin/**")
                    .hasRole("ADMIN")
                    .anyRequest()
                    .authenticated())
        .exceptionHandling(
            exceptionHandling ->
                exceptionHandling.authenticationEntryPoint(
                    (request, response, authException) -> {
                      response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                      response
                          .getWriter()
                          .write(
                              "Unauthorized"
                                  + authException.getMessage()
                                  + " "
                                  + authException.getCause());
                    }))
        .formLogin(form -> form.loginPage("/login").permitAll())
        .logout(
            logout ->
                logout
                    .logoutUrl("/logout")
                    .invalidateHttpSession(true)
                    .clearAuthentication(true)
                    .deleteCookies("JSESSIONID")
                    .logoutSuccessHandler(
                        (request, response, authentication) -> {
                          response.sendRedirect("/");
                        }));

    return http.build();
  }

  @Bean
  public UserDetailsManager userDetailsManager() {
    var users = new ArrayList<UserDetails>();
    tenantPropertiesRepository
        .getAllTenants()
        .forEach(
            (tenantId, props) -> {
              props
                  .getUsers()
                  .forEach(
                      userId -> {
                        var userBuilder = User.withUsername(userId).password("{noop}");
                        if (props.isInternal()) userBuilder.roles("ADMIN");
                        users.add(userBuilder.build());
                      });
            });
    return new InMemoryUserDetailsManager(users);
  }

  @Bean
  public AuthenticatedUserProvider authenticatedUserProvider() {
    return () -> {
      if (SecurityContextHolder.getContext().getAuthentication()
          instanceof AnonymousAuthenticationToken) {
        return Optional.empty();
      } else {
        var name = SecurityContextHolder.getContext().getAuthentication().getName();

        return tenantPropertiesRepository.getAllTenants().values().stream()
            .filter(tenant -> tenant.getUsers().contains(name))
            .findFirst()
            .map(
                tenant -> {
                  List<String> roles;
                  var admin = false;
                  var userName = name;
                  if (tenant.isInternal()) {
                    roles = List.of("ROLE_ADMIN");
                    admin = true;
                  } else {
                    roles = List.of("ROLE_USER");
                  }

                  // Party first, then tenant — the record's order, and they were the wrong
                  // way round here. Harmless while there was one tenant whose party nothing
                  // looked up; now /user reports the party the session acts as, and the
                  // Parties screen marks a row by comparing it.
                  return new AuthenticatedUserProvider.DefaultAuthenticatedUser(
                      userName, tenant.getPartyId(), tenant.getTenantId(), roles, admin);
                });
      }
    };
  }

  @Bean
  public TokenProvider tokenProvider() {
    return () -> securityConfig.getToken();
  }

  @Bean
  public AuthenticatedPartyProvider authenticatedPartyProvider() {
    return new AuthenticatedPartyProvider() {
      @Override
      public Optional<String> getParty() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (!auth.isAuthenticated()) {
          return Optional.empty();
        }
        return tenantPropertiesRepository.getAllTenants().values().stream()
            .filter(tenant -> tenant.getUsers().contains(auth.getName()))
            .findFirst()
            .map(TenantPropertiesRepository.TenantProperties::getPartyId);
      }

      @Override
      public String getPartyOrFail() {
        return getParty().orElseThrow(() -> new IllegalStateException("No authenticated party"));
      }
    };
  }
}
