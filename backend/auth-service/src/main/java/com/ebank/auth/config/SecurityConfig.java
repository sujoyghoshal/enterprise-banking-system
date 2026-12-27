package com.ebank.auth.config;

import com.ebank.auth.ratelimit.AuthRateLimitFilter;
import com.ebank.auth.ratelimit.RateLimitProperties;
import com.ebank.common.config.EbankCommonProperties;
import com.ebank.common.security.JwtRolesConverter;
import com.ebank.common.security.ProblemSecurityHandlers;
import com.ebank.common.security.TokenValidators;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtDecoder jwtDecoder, JwtRolesConverter rolesConverter,
                                            ProblemSecurityHandlers problemHandlers, RateLimitProperties rateLimits,
                                            ObjectMapper objectMapper, Clock clock) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable) // stateless API, bearer tokens only (no cookies)
                .cors(Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/register", "/api/v1/auth/login",
                                "/api/v1/auth/refresh").permitAll()
                        .requestMatchers(HttpMethod.GET, "/.well-known/jwks.json").permitAll()
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .requestMatchers("/actuator/health/**", "/actuator/info").permitAll()
                        .requestMatchers("/error").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(rs -> rs
                        .jwt(jwt -> jwt.decoder(jwtDecoder).jwtAuthenticationConverter(rolesConverter))
                        .authenticationEntryPoint(problemHandlers))
                .exceptionHandling(ex -> ex.authenticationEntryPoint(problemHandlers).accessDeniedHandler(problemHandlers))
                .addFilterBefore(new AuthRateLimitFilter(rateLimits, objectMapper, clock), BearerTokenAuthenticationFilter.class);
        return http.build();
    }

    /** auth-service validates its own tokens with the local public key (other services use the JWKS endpoint). */
    @Bean
    JwtDecoder jwtDecoder(JwtKeyProvider keys, EbankCommonProperties common) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(keys.publicKey()).build();
        decoder.setJwtValidator(TokenValidators.issuerAndAudience(common.jwtIssuer(), common.jwtAudience()));
        return decoder;
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
