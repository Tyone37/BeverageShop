package vn.edu.oosd.beverageshop.catalog;

import org.salespointframework.catalog.Catalog;

public interface SellableItemCatalog extends Catalog<SellableItem> {
    boolean existsByCodeIgnoreCase(String code);
    <S extends SellableItem> S saveAndFlush(S item);

    default <S extends SellableItem> S insert(S item) {
        if (existsByCodeIgnoreCase(item.getCode())) throw ProductCode.duplicate();
        try {
            return saveAndFlush(item);
        } catch (org.springframework.dao.DataIntegrityViolationException concurrentInsert) {
            throw ProductCode.duplicate();
        }
    }
}
