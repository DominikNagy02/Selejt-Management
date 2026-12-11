package hu.unideb.inf.backend.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import hu.unideb.inf.backend.security.JwtAuthenticationFilter;
import hu.unideb.inf.backend.security.JwtTokenService;
import hu.unideb.inf.backend.security.ProblemDetailAccessDeniedHandler;
import hu.unideb.inf.backend.security.ProblemDetailAuthenticationEntryPoint;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.time.Clock;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@EnableConfigurationProperties(JwtProperties.class)
public class SecurityConfig {

    @Bean
    public JwtTokenService jwtTokenService(JwtProperties jwtProperties, Clock clock) {
        return new JwtTokenService(jwtProperties, clock);
    }

    @Bean
    public JwtAuthenticationFilter jwtAuthenticationFilter(JwtTokenService jwtTokenService) {
        return new JwtAuthenticationFilter(jwtTokenService);
    }

    @Bean
    public FilterRegistrationBean<JwtAuthenticationFilter> jwtFilterRegistration(
            JwtAuthenticationFilter jwtAuthenticationFilter
    ) {
        FilterRegistrationBean<JwtAuthenticationFilter> registration = new FilterRegistrationBean<>(jwtAuthenticationFilter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public ProblemDetailAuthenticationEntryPoint problemDetailAuthenticationEntryPoint(
            ObjectMapper objectMapper,
            Clock clock
    ) {
        return new ProblemDetailAuthenticationEntryPoint(objectMapper, clock);
    }

    @Bean
    public ProblemDetailAccessDeniedHandler problemDetailAccessDeniedHandler(
            ObjectMapper objectMapper,
            Clock clock
    ) {
        return new ProblemDetailAccessDeniedHandler(objectMapper, clock);
    }

    @Bean
    @Order(1)
    public SecurityFilterChain apiSecurityFilterChain(
            HttpSecurity http,
            JwtAuthenticationFilter jwtAuthenticationFilter,
            ProblemDetailAuthenticationEntryPoint authenticationEntryPoint,
            ProblemDetailAccessDeniedHandler accessDeniedHandler
    ) throws Exception {
        return http
                .securityMatcher("/api/**")
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler)
                )
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/login").permitAll()
                        .requestMatchers("/api/v1/users/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/warehouses/**").hasAnyRole("ADMIN", "DISPATCHER")
                        .requestMatchers("/api/v1/warehouses/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/zones/**").hasAnyRole("ADMIN", "DISPATCHER")
                        .requestMatchers("/api/v1/zones/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/shelves/**").hasAnyRole("ADMIN", "DISPATCHER", "WORKER")
                        .requestMatchers("/api/v1/shelves/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/products/**").hasAnyRole("ADMIN", "DISPATCHER", "WORKER")
                        .requestMatchers("/api/v1/products/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/v1/inventory/scrap").hasAnyRole("ADMIN", "DISPATCHER")
                        .requestMatchers("/api/v1/inventory/**").hasAnyRole("ADMIN", "DISPATCHER", "WORKER")
                        .requestMatchers(HttpMethod.GET, "/api/v1/delivery-orders/*").hasAnyRole("ADMIN", "DISPATCHER", "WORKER")
                        .requestMatchers("/api/v1/delivery-orders/**").hasAnyRole("ADMIN", "DISPATCHER")
                        .requestMatchers(HttpMethod.GET, "/api/v1/tasks/my-tasks").hasAnyRole("ADMIN", "WORKER")
                        .requestMatchers(HttpMethod.POST, "/api/v1/tasks/*/accept").hasAnyRole("ADMIN", "WORKER")
                        .requestMatchers(HttpMethod.POST, "/api/v1/tasks/*/complete").hasAnyRole("ADMIN", "WORKER")
                        .requestMatchers(HttpMethod.GET, "/api/v1/tasks/*").hasAnyRole("ADMIN", "DISPATCHER", "WORKER")
                        .requestMatchers(HttpMethod.POST, "/api/v1/tasks/*/cancel").hasAnyRole("ADMIN", "DISPATCHER", "WORKER")
                        .requestMatchers("/api/v1/tasks/**").hasAnyRole("ADMIN", "DISPATCHER")
                        .requestMatchers("/api/v1/audit-log/**", "/api/v1/reports/**").hasAnyRole("ADMIN", "DISPATCHER")
                        .anyRequest().authenticated()
                )
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    @Bean
    @Order(2)
    public SecurityFilterChain webSecurityFilterChain(HttpSecurity http) throws Exception {
        return http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/login", "/error", "/css/**", "/js/**", "/images/**", "/webjars/**").permitAll()
                        .requestMatchers("/admin/users/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/admin/products/new", "/admin/products/*/edit").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/admin/products", "/admin/products/**").hasRole("ADMIN")
                        .requestMatchers(
                                HttpMethod.GET,
                                "/admin/warehouses/new",
                                "/admin/warehouses/*/edit",
                                "/admin/warehouses/zones/new",
                                "/admin/warehouses/zones/*/edit",
                                "/admin/warehouses/shelves/new",
                                "/admin/warehouses/shelves/*/edit"
                        ).hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/admin/warehouses", "/admin/warehouses/**").hasRole("ADMIN")
                        .requestMatchers("/admin/**").hasAnyRole("ADMIN", "DISPATCHER")
                        .anyRequest().authenticated()
                )
                .formLogin(form -> form
                        .defaultSuccessUrl("/admin/dashboard", true)
                        .permitAll()
                )
                .logout(logout -> logout
                        .logoutSuccessUrl("/login?logout")
                        .permitAll()
                )
                .build();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }
}
