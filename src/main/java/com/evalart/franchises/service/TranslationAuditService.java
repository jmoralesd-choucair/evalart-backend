package com.evalart.franchises.service;

import com.evalart.franchises.domain.model.Branch;
import com.evalart.franchises.domain.model.Franchise;
import com.evalart.franchises.domain.model.Product;
import com.evalart.franchises.domain.repository.BranchRepository;
import com.evalart.franchises.domain.repository.FranchiseRepository;
import com.evalart.franchises.domain.repository.ProductRepository;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
public class TranslationAuditService {

    private final FranchiseRepository franchises;
    private final BranchRepository branches;
    private final ProductRepository products;

    public TranslationAuditService(FranchiseRepository franchises, BranchRepository branches, ProductRepository products) {
        this.franchises = franchises;
        this.branches = branches;
        this.products = products;
    }

    public Mono<MissingTranslations> findMissing() {
        return Mono.zip(
                        franchises.findByDeletedAtIsNullAndEnNameIsNull().collectList(),
                        branches.findByDeletedAtIsNullAndEnNameIsNull().collectList(),
                        products.findByDeletedAtIsNullAndEnNameIsNull().collectList())
                .map(tuple -> new MissingTranslations(tuple.getT1(), tuple.getT2(), tuple.getT3()));
    }

    public Mono<MissingTranslationCounts> countMissing() {
        return Mono.zip(
                        franchises.countByDeletedAtIsNullAndEnNameIsNull(),
                        branches.countByDeletedAtIsNullAndEnNameIsNull(),
                        products.countByDeletedAtIsNullAndEnNameIsNull())
                .map(tuple -> new MissingTranslationCounts(tuple.getT1(), tuple.getT2(), tuple.getT3()));
    }

    public record MissingTranslations(
            java.util.List<Franchise> franchises, java.util.List<Branch> branches, java.util.List<Product> products) {
    }

    public record MissingTranslationCounts(long franchises, long branches, long products) {
        public long total() {
            return franchises + branches + products;
        }
    }
}
