package com.tomato.live.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.live.common.ApiError;
import com.tomato.live.common.ErrorResponse;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

  private final JwtAuthFilter jwtAuthFilter;
  private final ObjectMapper objectMapper;
  private final boolean evalHooksEnabled;

  public SecurityConfig(
      JwtAuthFilter jwtAuthFilter,
      ObjectMapper objectMapper,
      @Value("${app.eval-hooks-enabled:false}") boolean evalHooksEnabled) {
    this.jwtAuthFilter = jwtAuthFilter;
    this.objectMapper = objectMapper;
    this.evalHooksEnabled = evalHooksEnabled;
  }

  @Bean
  public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
    http
        .csrf(csrf -> csrf.disable())
        .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .exceptionHandling(eh -> eh
            .authenticationEntryPoint(unauthorizedEntryPoint())
            .accessDeniedHandler(forbiddenHandler()))
        .authorizeHttpRequests(auth -> {
          auth.requestMatchers(
                  "/docs",
                  "/swagger-ui/**",
                  "/v3/api-docs/**",
                  "/actuator/health",
                  "/api/auth/dev-token",
                  "/api/payments/webhook")
              .permitAll();
          if (evalHooksEnabled) {
            auth.requestMatchers(HttpMethod.POST, "/api/eval/**").permitAll();
          }
          auth.anyRequest().authenticated();
        })
        .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);

    return http.build();
  }

  @Bean
  public AuthenticationEntryPoint unauthorizedEntryPoint() {
    return (request, response, ex) -> {
      response.setStatus(401);
      response.setContentType(MediaType.APPLICATION_JSON_VALUE);
      var body = new ErrorResponse(
          new ApiError("UNAUTHORIZED", "Authentication required", Map.of()));
      objectMapper.writeValue(response.getOutputStream(), body);
    };
  }

  @Bean
  public AccessDeniedHandler forbiddenHandler() {
    return (request, response, ex) -> {
      response.setStatus(403);
      response.setContentType(MediaType.APPLICATION_JSON_VALUE);
      var body = new ErrorResponse(
          new ApiError("FORBIDDEN", "Insufficient permissions", Map.of()));
      objectMapper.writeValue(response.getOutputStream(), body);
    };
  }
}