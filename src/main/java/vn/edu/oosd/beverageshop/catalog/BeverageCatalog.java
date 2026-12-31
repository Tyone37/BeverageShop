package vn.edu.oosd.beverageshop.catalog;

import java.util.Optional;

/** Kho lưu trữ mở rộng {@link org.salespointframework.catalog.Catalog} cho thực thể {@link Beverage}. */
public interface BeverageCatalog extends SearchableCatalog<Beverage> {
    Optional<Beverage> findByCode(String code);
}
