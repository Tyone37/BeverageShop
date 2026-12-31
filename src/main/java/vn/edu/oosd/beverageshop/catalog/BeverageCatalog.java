package vn.edu.oosd.beverageshop.catalog;

import java.util.Optional;

public interface BeverageCatalog extends SearchableCatalog<Beverage> {
    Optional<Beverage> findByCode(String code);
}
