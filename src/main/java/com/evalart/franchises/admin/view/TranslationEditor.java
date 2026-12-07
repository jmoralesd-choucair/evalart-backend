package com.evalart.franchises.admin.view;

import com.evalart.franchises.admin.form.InvalidFormException;
import com.evalart.franchises.i18n.TranslatedName;
import com.evalart.franchises.service.BranchService;
import com.evalart.franchises.service.FranchiseService;
import com.evalart.franchises.service.ProductService;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
public class TranslationEditor {

    private final FranchiseService franchiseService;
    private final BranchService branchService;
    private final ProductService productService;

    public TranslationEditor(FranchiseService franchiseService, BranchService branchService, ProductService productService) {
        this.franchiseService = franchiseService;
        this.branchService = branchService;
        this.productService = productService;
    }

    public Mono<String> setEnglishName(TranslationType type, String id, String franchiseId, String branchId, String enName) {
        if (enName == null || enName.isBlank()) {
            return Mono.error(new InvalidFormException("admin.error.translation-required"));
        }
        return switch (type) {
            case FRANCHISES -> franchiseService.findActiveById(id)
                    .flatMap(current -> franchiseService.rename(id, TranslatedName.of(current.esName(), enName)))
                    .map(saved -> saved.esName());
            case BRANCHES -> branchService.findActiveById(franchiseId, id)
                    .flatMap(current -> branchService.rename(franchiseId, id, TranslatedName.of(current.esName(), enName)))
                    .map(saved -> saved.esName());
            case PRODUCTS -> productService.findActiveById(franchiseId, branchId, id)
                    .flatMap(current -> productService.rename(franchiseId, branchId, id, TranslatedName.of(current.esName(), enName)))
                    .map(saved -> saved.esName());
        };
    }
}
