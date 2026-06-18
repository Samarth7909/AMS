package com.ams.config;

import com.ams.security.AmsUserDetailsService;
import com.ams.service.ApiTokenService;
import com.ams.service.InstallService;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final AmsUserDetailsService userDetailsService;
    private final InstallService installService;
    private final ApiTokenService apiTokenService;

    @Bean
    public PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }

    @Bean
    public DaoAuthenticationProvider authProvider() {
        DaoAuthenticationProvider p = new DaoAuthenticationProvider();
        p.setUserDetailsService(userDetailsService);
        p.setPasswordEncoder(passwordEncoder());
        return p;
    }

    @Bean
    public AuthenticationManager authManager(AuthenticationConfiguration cfg) throws Exception {
        return cfg.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .addFilterBefore(installGateFilter(), UsernamePasswordAuthenticationFilter.class)
            .addFilterBefore(apiTokenFilter(), UsernamePasswordAuthenticationFilter.class)
            .authenticationProvider(authProvider())
            .csrf(csrf -> csrf.ignoringRequestMatchers("/api/**", "/saml/acs"))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/install/**", "/css/**", "/js/**", "/react/**", "/favicon.ico").permitAll()
                .requestMatchers("/saml/**").permitAll()
                .requestMatchers("/api/**").permitAll()
                .anyRequest().authenticated()
            )
            .formLogin(form -> form
                .loginPage("/login")
                .loginProcessingUrl("/login")
                .defaultSuccessUrl("/dashboard", true)
                .failureUrl("/login?error")
                .permitAll()
            )
            .logout(logout -> logout
                .logoutUrl("/logout")
                .logoutSuccessUrl("/login?logout")
                .permitAll()
            );
        return http.build();
    }

    private Filter installGateFilter() {
        return new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
                    throws ServletException, IOException {
                String path = req.getRequestURI();
                boolean isPublic = path.startsWith("/install") || path.startsWith("/css") || path.startsWith("/js") || path.startsWith("/react") || path.startsWith("/api") || path.startsWith("/saml");
                if (!installService.isInstalled() && !isPublic) {
                    res.sendRedirect("/install");
                    return;
                }
                if (installService.isInstalled() && path.equals("/install")) {
                    res.sendRedirect("/login");
                    return;
                }
                chain.doFilter(req, res);
            }
        };
    }

    private Filter apiTokenFilter() {
        return new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
                    throws ServletException, IOException {
                // API token auth is handled in ApiController directly
                chain.doFilter(req, res);
            }
        };
    }
}
