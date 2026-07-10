package com.migrationdemo.app.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {

    // Spring Security 6.x style: lambda DSL, requestMatchers(), authorizeHttpRequests().
    // This is the form to migrate to on Spring Boot 3.x — authorizeRequests()/
    // antMatchers() still compiled (deprecated) through 3.x but are removed
    // entirely on Spring Boot 4.x. See docs/spring-boot-2-to-3.md.
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/**").authenticated()
                .anyRequest().permitAll());
        return http.build();
    }
}
