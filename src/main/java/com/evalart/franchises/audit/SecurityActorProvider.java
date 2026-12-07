package com.evalart.franchises.audit;

import org.springframework.context.annotation.Primary;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

@Component
@Primary
public class SecurityActorProvider implements ActorProvider {

    @Override
    public Mono<String> currentActor() {
        return ReactiveSecurityContextHolder.getContext()
                .map(SecurityContext::getAuthentication)
                .filter(SecurityActorProvider::isUser)
                .map(Authentication::getName)
                .switchIfEmpty(Mono.deferContextual(context ->
                        Mono.just(context.getOrDefault(ActorChannel.CONTEXT_KEY, ActorChannel.API).actor())));
    }

    private static boolean isUser(Authentication authentication) {
        return authentication.isAuthenticated() && !(authentication instanceof AnonymousAuthenticationToken);
    }
}
