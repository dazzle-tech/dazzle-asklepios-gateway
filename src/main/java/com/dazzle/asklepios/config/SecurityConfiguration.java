package com.dazzle.asklepios.config;

import com.dazzle.asklepios.security.AuthoritiesConstants;
import com.dazzle.asklepios.security.CustomAuthenticationProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.ReactiveAuthenticationManager;
import org.springframework.security.config.annotation.method.configuration.EnableReactiveMethodSecurity;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.header.ReferrerPolicyServerHttpHeadersWriter;
import org.springframework.security.web.server.header.XFrameOptionsServerHttpHeadersWriter.Mode;
import org.springframework.security.web.server.util.matcher.NegatedServerWebExchangeMatcher;
import org.springframework.security.web.server.util.matcher.OrServerWebExchangeMatcher;
import static org.springframework.security.config.Customizer.withDefaults;
import static org.springframework.security.web.server.util.matcher.ServerWebExchangeMatchers.pathMatchers;

@Configuration
@EnableWebFluxSecurity
@EnableReactiveMethodSecurity
public class SecurityConfiguration {
    //TODO: maybe move to properties
    private final String contentSecurityPolicy = "default-src 'self'; frame-src 'self' data:; script-src 'self' 'unsafe-inline' 'unsafe-eval' https://storage.googleapis.com; style-src 'self' 'unsafe-inline'; img-src 'self' data:; font-src 'self' data:";

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    @Qualifier("customAuthenticationProvider")
    public ReactiveAuthenticationManager authenticationManager(CustomAuthenticationProvider customAuthenticationProvider) {
        return customAuthenticationProvider;
    }

    @Bean
    public SecurityWebFilterChain springSecurityFilterChain(ServerHttpSecurity http) {
        http
            .securityMatcher(
                new NegatedServerWebExchangeMatcher(
                    new OrServerWebExchangeMatcher(pathMatchers("/app/**", "/i18n/**", "/content/**", "/swagger-ui/**"))
                )
            )
            .cors(withDefaults())
            .csrf(csrf -> csrf.disable())
            .headers(headers ->
                headers
                    .contentSecurityPolicy(csp -> csp.policyDirectives(contentSecurityPolicy))
                    .frameOptions(frameOptions -> frameOptions.mode(Mode.DENY))
                    .referrerPolicy(referrer ->
                        referrer.policy(ReferrerPolicyServerHttpHeadersWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN)
                    )
                    .permissionsPolicy(permissions ->
                        permissions.policy(
                            "camera=(), fullscreen=(self), geolocation=(), gyroscope=(), magnetometer=(), microphone=(), midi=(), payment=(), sync-xhr=()"
                        )
                    )
            )
            .authorizeExchange(authz -> authz
                .pathMatchers(HttpMethod.GET, "/api/setup/system-config").permitAll()
                .pathMatchers(HttpMethod.GET, "/api/system-config/logo").permitAll()
                // Public check behind the QR code printed on procedure reports
                .pathMatchers(HttpMethod.GET, "/api/analytics/public/procedure-report/verify").permitAll()
                .pathMatchers(HttpMethod.GET, "/api/setup/mobile-app-config/value").permitAll()
                .pathMatchers(HttpMethod.GET, "/api/setup/mobile-app-config/value/**").permitAll()
                .pathMatchers(HttpMethod.GET,  "/api/account/create-password/validate").permitAll()
                .pathMatchers(HttpMethod.POST, "/api/account/create-password/finish").permitAll()
                .pathMatchers(HttpMethod.GET,  "/api/patient/patient-satisfaction-survey/submit").permitAll()
                .pathMatchers(HttpMethod.POST, "/api/patient/patient-satisfaction-survey/submit").permitAll()
                .pathMatchers(HttpMethod.POST, "/api/patient/patient-complaints/submit").permitAll()
                .pathMatchers(HttpMethod.POST, "/api/patient/patient-complaints/lookup-by-document").permitAll()
                .pathMatchers(HttpMethod.GET, "/api/patient/patient-complaints/form-lookups").permitAll()
                .pathMatchers(HttpMethod.GET, "/api/patient/survey/form").permitAll()
                .pathMatchers(HttpMethod.POST, "/api/patient/survey/request-otp").permitAll()
                .pathMatchers(HttpMethod.POST, "/api/patient/survey/verify-otp").permitAll()
                .pathMatchers(HttpMethod.POST, "/api/patient/survey/submit").permitAll()
                .pathMatchers(HttpMethod.POST, "/api/patient/patient-portal/request-otp").permitAll()
                .pathMatchers(HttpMethod.POST, "/api/patient/patient-portal/verify-login-otp").permitAll()
                .pathMatchers(HttpMethod.POST, "/api/patient/external").permitAll()
                .pathMatchers(HttpMethod.POST, "/api/patient/point-of-sale-transactions/webhook").permitAll()
                // Partner hospital system -> Ask visits; its X-Api-Key is checked in patient-service
                .pathMatchers(HttpMethod.POST, "/api/patient/integration/partner/visits").permitAll()
                .pathMatchers(HttpMethod.GET,"/api/setup/country/external/active").permitAll()
                .pathMatchers(HttpMethod.POST , "/api/hl7-events").permitAll()
                .pathMatchers("/api/authenticate").permitAll()
                .pathMatchers("/api/register").permitAll()
                .pathMatchers(HttpMethod.GET, "/api/setup/facility/active").permitAll()
                .pathMatchers(HttpMethod.GET, "/api/setup/languages").permitAll()
                .pathMatchers(HttpMethod.GET, "/api/setup/department/external/active/by-facility/**").permitAll()
                .pathMatchers(HttpMethod.GET, "/api/setup/department/internalJob/**").permitAll()
                .pathMatchers(HttpMethod.GET, "/api/setup/ambient-scribe/internalJob").permitAll()
                .pathMatchers(HttpMethod.GET, "/api/setup/user-department/department/internalJob/*").permitAll()
                .pathMatchers(HttpMethod.POST, "/api/notification/notifications").permitAll()
                .pathMatchers("/api/setup/**").authenticated()
                .pathMatchers("/api/patient/**").authenticated()
                .pathMatchers("/api/inventory/**").authenticated()
                .pathMatchers("/api/billing/**").authenticated()
                .pathMatchers("/api/activate").permitAll()
                .pathMatchers("/api/ai/v1/**").permitAll()
                .pathMatchers("/api/account/reset-password/init").permitAll()
                .pathMatchers("/api/account/reset-password/finish").permitAll()
                .pathMatchers(HttpMethod.POST, "/api/account/forgot-password").permitAll()
                .pathMatchers("/v3/api-docs").authenticated()
                .pathMatchers(
                    HttpMethod.GET,
                    "/api/admin/users/*"
                ).authenticated()
                .pathMatchers("/api/admin/**").hasAuthority(AuthoritiesConstants.ADMIN)
                .pathMatchers("/services/*/management/health/readiness").permitAll()
                .pathMatchers("/setup-service/v3/api-docs/**").authenticated()
                .pathMatchers("/services/*/v3/api-docs").hasAuthority(AuthoritiesConstants.ADMIN)
                .pathMatchers("/services/**").authenticated()
                .pathMatchers("/v3/api-docs/**").hasAuthority(AuthoritiesConstants.ADMIN)
                .pathMatchers("/management/health").permitAll()
                .pathMatchers("/management/health/**").permitAll()
                .pathMatchers("/management/info").permitAll()
                .pathMatchers("/management/prometheus").permitAll()
                .pathMatchers("/management/**").hasAuthority(AuthoritiesConstants.ADMIN)
                //TODO change the permitAll to authenticated (there is no token in old backend)
                .pathMatchers("/reference-data/**").permitAll()
                .pathMatchers("/appointment/**").permitAll()
                .pathMatchers("/attachment/**").permitAll()
                .pathMatchers("/dental/**").permitAll()
                .pathMatchers("/dvm/**").permitAll()
                .pathMatchers("/encounter/**").permitAll()
                .pathMatchers("/general/**").permitAll()
                .pathMatchers("/lab/**").permitAll()
                .pathMatchers("/medications/**").permitAll()
                .pathMatchers("/observation/**").permitAll()
                .pathMatchers("/pas/**").permitAll()
                .pathMatchers("/rad/**").permitAll()
                .pathMatchers("/setup/**").permitAll()
                .pathMatchers("/auth/**").permitAll()
                .pathMatchers("/transaction/**").permitAll()
                .pathMatchers("/operation/**").permitAll()
                .pathMatchers("/procedures/**").permitAll()
                .pathMatchers("/api/analytics").permitAll()
                .pathMatchers("/api/notification").permitAll()
                .anyExchange().authenticated()
            )
            .httpBasic(basic -> basic.disable())
            .oauth2ResourceServer(oauth2 -> oauth2.jwt(withDefaults()));
        return http.build();
    }
}
