package com.evalart.franchises.config;

import java.net.URI;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.core.userdetails.MapReactiveUserDetailsService;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.authentication.RedirectServerAuthenticationFailureHandler;
import org.springframework.security.web.server.authentication.RedirectServerAuthenticationSuccessHandler;
import org.springframework.security.web.server.authentication.logout.RedirectServerLogoutSuccessHandler;
import org.springframework.security.web.server.csrf.CsrfWebFilter;
import org.springframework.security.web.server.util.matcher.AndServerWebExchangeMatcher;
import org.springframework.security.web.server.util.matcher.ServerWebExchangeMatchers;

@Configuration(proxyBeanMethods = false)
@EnableWebFluxSecurity
public class SecurityConfig {

    public static final String ADMIN_PATH = "/admin";
    public static final String LOGIN_PATH = "/admin/login";

    @Bean
    SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http, AdminProperties admin) {
        // CSRF stays on for the panel even when it is open: any page on the internet could otherwise submit its forms.
        http.csrf(csrf -> csrf.requireCsrfProtectionMatcher(new AndServerWebExchangeMatcher(
                ServerWebExchangeMatchers.pathMatchers(ADMIN_PATH, "/admin/**"),
                CsrfWebFilter.DEFAULT_CSRF_MATCHER)));
        if (admin.authEnabled()) {
            requireLogin(http);
        } else {
            http.authorizeExchange(exchanges -> exchanges.anyExchange().permitAll());
        }
        return http.build();
    }

    private void requireLogin(ServerHttpSecurity http) {
        RedirectServerLogoutSuccessHandler logoutSuccess = new RedirectServerLogoutSuccessHandler();
        logoutSuccess.setLogoutSuccessUrl(URI.create(LOGIN_PATH + "?logout"));
        http.authorizeExchange(exchanges -> exchanges
                        .pathMatchers(LOGIN_PATH, "/admin/admin.css", "/admin/live.js").permitAll()
                        .pathMatchers(ADMIN_PATH, "/admin/**").authenticated()
                        .anyExchange().permitAll())
                .formLogin(login -> login
                        .loginPage(LOGIN_PATH)
                        .authenticationSuccessHandler(new RedirectServerAuthenticationSuccessHandler(ADMIN_PATH))
                        .authenticationFailureHandler(new RedirectServerAuthenticationFailureHandler(LOGIN_PATH + "?error")))
                .logout(logout -> logout
                        .logoutUrl("/admin/logout")
                        .logoutSuccessHandler(logoutSuccess));
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    MapReactiveUserDetailsService adminUserDetailsService(AdminProperties admin, PasswordEncoder passwordEncoder) {
        return new MapReactiveUserDetailsService(User.withUsername(admin.username())
                .password(passwordEncoder.encode(admin.password()))
                .roles("ADMIN")
                .build());
    }
}
