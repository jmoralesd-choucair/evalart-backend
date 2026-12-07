package com.evalart.franchises.audit;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.core.context.SecurityContextImpl;
import reactor.test.StepVerifier;

class SecurityActorProviderTest {

    private final SecurityActorProvider provider = new SecurityActorProvider();

    @Test
    void returnsTheAuthenticatedUsername() {
        var authentication = UsernamePasswordAuthenticationToken.authenticated("maria", "n/a", AuthorityUtils.createAuthorityList("ROLE_ADMIN"));

        StepVerifier.create(provider.currentActor()
                        .contextWrite(ReactiveSecurityContextHolder.withSecurityContext(
                                reactor.core.publisher.Mono.just(new SecurityContextImpl(authentication)))))
                .expectNext("maria")
                .verifyComplete();
    }

    @Test
    void fallsBackToApiWithoutSecurityContext() {
        StepVerifier.create(provider.currentActor()).expectNext("api").verifyComplete();
    }

    @Test
    void fallsBackToApiForAnonymousCallers() {
        var anonymous = new AnonymousAuthenticationToken("key", "anonymousUser", List.of(AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS").get(0)));

        StepVerifier.create(provider.currentActor()
                        .contextWrite(ReactiveSecurityContextHolder.withSecurityContext(
                                reactor.core.publisher.Mono.just(new SecurityContextImpl(anonymous)))))
                .expectNext("api")
                .verifyComplete();
    }

    @Test
    void anonymousCallersOfThePanelAreRecordedAsPanel() {
        var anonymous = new AnonymousAuthenticationToken("key", "anonymousUser", List.of(AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS").get(0)));

        StepVerifier.create(provider.currentActor()
                        .contextWrite(ReactiveSecurityContextHolder.withSecurityContext(
                                reactor.core.publisher.Mono.just(new SecurityContextImpl(anonymous))))
                        .contextWrite(context -> context.put(ActorChannel.CONTEXT_KEY, ActorChannel.PANEL)))
                .expectNext("panel")
                .verifyComplete();
    }

    @Test
    void authenticatedUserWinsOverTheChannel() {
        var authentication = UsernamePasswordAuthenticationToken.authenticated("maria", "n/a", AuthorityUtils.createAuthorityList("ROLE_ADMIN"));

        StepVerifier.create(provider.currentActor()
                        .contextWrite(ReactiveSecurityContextHolder.withSecurityContext(
                                reactor.core.publisher.Mono.just(new SecurityContextImpl(authentication))))
                        .contextWrite(context -> context.put(ActorChannel.CONTEXT_KEY, ActorChannel.PANEL)))
                .expectNext("maria")
                .verifyComplete();
    }
}
