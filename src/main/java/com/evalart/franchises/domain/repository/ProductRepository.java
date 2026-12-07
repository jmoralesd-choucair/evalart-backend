package com.evalart.franchises.domain.repository;

import com.evalart.franchises.domain.model.Product;
import java.time.Instant;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface ProductRepository extends ReactiveCrudRepository<Product, String> {

    Flux<Product> findByBranchIdAndDeletedAtIsNullOrderByEsNameAsc(String branchId);

    Flux<Product> findByFranchiseIdAndDeletedAtIsNull(String franchiseId);

    Flux<Product> findByFranchiseIdAndDeletedAt(String franchiseId, Instant deletedAt);

    Flux<Product> findByBranchIdAndDeletedAt(String branchId, Instant deletedAt);

    Mono<Product> findByIdAndBranchId(String id, String branchId);

    Mono<Product> findByIdAndBranchIdAndDeletedAtIsNull(String id, String branchId);

    Mono<Boolean> existsByBranchIdAndEsNameIgnoreCaseAndDeletedAtIsNull(String branchId, String esName);

    Mono<Boolean> existsByBranchIdAndEnNameIgnoreCaseAndDeletedAtIsNull(String branchId, String enName);

    Flux<Product> findByDeletedAtIsNullAndEnNameIsNull();

    Mono<Long> countByDeletedAtIsNullAndEnNameIsNull();

    Flux<Product> findByDeletedAtIsNotNullOrderByDeletedAtDesc();

    Mono<Long> countByDeletedAtIsNull();

    Mono<Long> countByDeletedAtIsNotNull();

    Mono<Long> countByFranchiseIdAndDeletedAtIsNull(String franchiseId);

    Mono<Long> countByBranchIdAndDeletedAtIsNull(String branchId);

    Flux<Product> findByDeletedAtIsNullOrderByEsNameAsc();
}
