package com.campus.ticket.gateway.security;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.ReactiveAuthenticationManager;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * 身份解析已由 {@link JwtServerAuthenticationConverter} 完成，这里只做透传校验。
 */
@Component
public class JwtReactiveAuthenticationManager implements ReactiveAuthenticationManager {

    @Override
    public Mono<Authentication> authenticate(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated() || authentication.getPrincipal() == null) {
            return Mono.error(new BadCredentialsException("未认证的请求"));
        }
        return Mono.just(authentication);
    }
}
