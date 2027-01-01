package com.digitalqueue.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@Profile("local")
public class LocalSecurityConfig {

    @Bean
    UserDetailsService staffUserDetails(DigitalQueueProperties properties) {
        PasswordEncoder encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
        return new InMemoryUserDetailsManager(
                User.builder()
                        .username(properties.staff().username())
                        .password(encoder.encode(properties.staff().password()))
                        .roles("STAFF")
                        .build(),
                User.builder()
                        .username(properties.admin().username())
                        .password(encoder.encode(properties.admin().password()))
                        .roles("ADMIN", "STAFF")
                        .build());
    }

    @Bean
    SecurityFilterChain localApiSecurity(HttpSecurity http) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                        .requestMatchers(WebConfig.UI_ROUTES).permitAll()
                        .requestMatchers("/ui/**").permitAll()
                        .requestMatchers("/api/v1/queues/*/tokens").permitAll()
                        .requestMatchers("/api/v1/tokens/**").permitAll()
                        .requestMatchers("/api/v1/queues/*/stream").permitAll()
                        .requestMatchers("/api/v1/queues/*/display").permitAll()
                        .requestMatchers("/api/v1/push/**").permitAll()
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/staff/**").hasRole("STAFF")
                        .anyRequest().authenticated())
                .httpBasic(httpBasic -> {})
                .exceptionHandling(ex -> ex.authenticationEntryPoint(new JsonUnauthorizedEntryPoint()))
                .build();
    }
}