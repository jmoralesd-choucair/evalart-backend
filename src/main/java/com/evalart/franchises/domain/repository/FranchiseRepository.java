package com.evalart.franchises.domain.repository;

import com.evalart.franchises.domain.model.Franchise;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface FranchiseRepository extends ReactiveCrudRepository<Franchise, String> {

    Flux<Franchise> findByDeletedAtIsNullOrderByEsNameAsc();

    Mono<Franchise> findByIdAndDeletedAtIsNull(String id);

    Mono<Boolean> existsByEsNameIgnoreCaseAndDeletedAtIsNull(String esName);

    Mono<Boolean> existsByEnNameIgnoreCaseAndDeletedAtIsNull(String enName);

    Flux<Franchise> findByDeletedAtIsNullAndEnNameIsNull();

    Mono<Long> countByDeletedAtIsNullAndEnNameIsNull();

    Flux<Franchise> findByDeletedAtIsNotNullOrderByDeletedAtDesc();

    Mono<Long> countByDeletedAtIsNull();

    Mono<Long> countByDeletedAtIsNotNull();
}
