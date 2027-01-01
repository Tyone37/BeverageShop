package vn.edu.oosd.beverageshop.catalog;

import org.springframework.data.jpa.repository.Query;

/** Kho lưu trữ chung cho mọi {@link SellableItem} (cả đồ uống lẻ lẫn combo) phục vụ quầy bán hàng. */
public interface SellableItemCatalog extends SearchableCatalog<SellableItem> {
    @Query("select count(p) > 0 from SellableItem p where upper(column(p.code as String)) = upper(:code)")
    boolean existsByCodeIgnoreCase(String code);
    <S extends SellableItem> S saveAndFlush(S item);

    default Beverage insert(Beverage item) {
        if (existsByCodeIgnoreCase(item.getCode())) throw ProductCode.duplicate();
        try {
            return saveAndFlush(item);
        } catch (org.springframework.dao.DataIntegrityViolationException concurrentInsert) {
            throw ProductCode.duplicate();
        }
    }
}
