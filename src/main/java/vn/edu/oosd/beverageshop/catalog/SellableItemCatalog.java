package vn.edu.oosd.beverageshop.catalog;

public interface SellableItemCatalog extends SearchableCatalog<SellableItem> {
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
