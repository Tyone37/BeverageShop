package vn.edu.oosd.beverageshop.catalog;

import java.util.Optional;
import org.salespointframework.catalog.Catalog;

public interface BeverageCatalog extends Catalog<Beverage> {
    Optional<Beverage> findByCode(String code);
    boolean existsByCodeIgnoreCase(String code);
    void flush();
}
