package com.evalart.franchises.admin.view;

import com.evalart.franchises.admin.view.TranslationPage.Row;
import com.evalart.franchises.admin.view.TranslationPage.Summary;
import com.evalart.franchises.domain.model.Branch;
import com.evalart.franchises.domain.model.Franchise;
import com.evalart.franchises.domain.model.Product;
import com.evalart.franchises.domain.repository.BranchRepository;
import com.evalart.franchises.domain.repository.FranchiseRepository;
import com.evalart.franchises.domain.repository.ProductRepository;
import com.evalart.franchises.i18n.Language;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
public class TranslationPageService {

    private final FranchiseRepository franchises;
    private final BranchRepository branches;
    private final ProductRepository products;

    public TranslationPageService(FranchiseRepository franchises, BranchRepository branches, ProductRepository products) {
        this.franchises = franchises;
        this.branches = branches;
        this.products = products;
    }

    public Mono<TranslationPage> build(TranslationType type, boolean onlyMissing, PageParams params, Language language) {
        return Mono.zip(summaries(), rows(type, onlyMissing, language))
                .map(data -> new TranslationPage(data.getT1(), type, onlyMissing, PageView.slice(data.getT2(), params)));
    }

    private Mono<List<Summary>> summaries() {
        return Mono.zip(
                        summary(TranslationType.FRANCHISES, franchises.countByDeletedAtIsNull(), franchises.countByDeletedAtIsNullAndEnNameIsNull()),
                        summary(TranslationType.BRANCHES, branches.countByDeletedAtIsNull(), branches.countByDeletedAtIsNullAndEnNameIsNull()),
                        summary(TranslationType.PRODUCTS, products.countByDeletedAtIsNull(), products.countByDeletedAtIsNullAndEnNameIsNull()))
                .map(all -> List.of(all.getT1(), all.getT2(), all.getT3()));
    }

    private Mono<Summary> summary(TranslationType type, Mono<Long> total, Mono<Long> missing) {
        return Mono.zip(total, missing).map(counts -> new Summary(type, counts.getT1(), counts.getT2(),
                counts.getT1() == 0 ? 100 : (int) Math.round(100.0 * (counts.getT1() - counts.getT2()) / counts.getT1())));
    }

    private Mono<List<Row>> rows(TranslationType type, boolean onlyMissing, Language language) {
        return switch (type) {
            case FRANCHISES -> franchiseRows(onlyMissing);
            case BRANCHES -> branchRows(onlyMissing, language);
            case PRODUCTS -> productRows(onlyMissing, language);
        };
    }

    private Mono<List<Row>> franchiseRows(boolean onlyMissing) {
        Flux<Franchise> source = onlyMissing
                ? franchises.findByDeletedAtIsNullAndEnNameIsNull()
                : franchises.findByDeletedAtIsNullOrderByEsNameAsc();
        return source.sort(Comparator.comparing(Franchise::esName, String.CASE_INSENSITIVE_ORDER))
                .map(franchise -> new Row(franchise.id(), null, null, franchise.esName(), franchise.enName(), ""))
                .collectList();
    }

    private Mono<List<Row>> branchRows(boolean onlyMissing, Language language) {
        Flux<Branch> source = onlyMissing
                ? branches.findByDeletedAtIsNullAndEnNameIsNull()
                : branches.findByDeletedAtIsNullOrderByEsNameAsc();
        return source.sort(Comparator.comparing(Branch::esName, String.CASE_INSENSITIVE_ORDER)).collectList()
                .flatMap(found -> franchiseNames(found.stream().map(Branch::franchiseId).toList(), language)
                        .map(names -> found.stream()
                                .map(branch -> new Row(branch.id(), branch.franchiseId(), null, branch.esName(), branch.enName(),
                                        names.getOrDefault(branch.franchiseId(), "")))
                                .toList()));
    }

    private Mono<List<Row>> productRows(boolean onlyMissing, Language language) {
        Flux<Product> source = onlyMissing
                ? products.findByDeletedAtIsNullAndEnNameIsNull()
                : products.findByDeletedAtIsNullOrderByEsNameAsc();
        return source.sort(Comparator.comparing(Product::esName, String.CASE_INSENSITIVE_ORDER)).collectList()
                .flatMap(found -> Mono.zip(
                                franchiseNames(found.stream().map(Product::franchiseId).toList(), language),
                                branches.findAllById(found.stream().map(Product::branchId).toList())
                                        .collectMap(Branch::id, branch -> branch.nameIn(language)))
                        .map(names -> found.stream()
                                .map(product -> new Row(product.id(), product.franchiseId(), product.branchId(),
                                        product.esName(), product.enName(),
                                        names.getT1().getOrDefault(product.franchiseId(), "") + " › "
                                                + names.getT2().getOrDefault(product.branchId(), "")))
                                .toList()));
    }

    private Mono<Map<String, String>> franchiseNames(List<String> ids, Language language) {
        return franchises.findAllById(ids).collectMap(Franchise::id, franchise -> franchise.nameIn(language));
    }
}
