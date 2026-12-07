package com.evalart.franchises.domain.repository;

import com.evalart.franchises.domain.model.Branch;
import java.time.Instant;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface BranchRepository extends ReactiveCrudRepository<Branch, String> {

    Flux<Branch> findByFranchiseIdAndDeletedAtIsNullOrderByEsNameAsc(String franchiseId);

    Flux<Branch> findByFranchiseIdAndDeletedAt(String franchiseId, Instant deletedAt);

    Mono<Branch> findByIdAndFranchiseId(String id, String franchiseId);

    Mono<Branch> findByIdAndFranchiseIdAndDeletedAtIsNull(String id, String franchiseId);

    Mono<Boolean> existsByFranchiseIdAndEsNameIgnoreCaseAndDeletedAtIsNull(String franchiseId, String esName);

    Mono<Boolean> existsByFranchiseIdAndEnNameIgnoreCaseAndDeletedAtIsNull(String franchiseId, String enName);

    Flux<Branch> findByDeletedAtIsNullAndEnNameIsNull();

    Mono<Long> countByDeletedAtIsNullAndEnNameIsNull();

    Flux<Branch> findByDeletedAtIsNotNullOrderByDeletedAtDesc();

    Mono<Long> countByDeletedAtIsNull();

    Mono<Long> countByDeletedAtIsNotNull();

    Mono<Long> countByFranchiseIdAndDeletedAtIsNull(String franchiseId);

    Flux<Branch> findByDeletedAtIsNullOrderByEsNameAsc();
}
