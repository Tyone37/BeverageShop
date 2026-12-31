package vn.edu.oosd.beverageshop.catalog;

import java.util.List;
import org.salespointframework.catalog.Catalog;
import org.springframework.data.repository.NoRepositoryBean;

@NoRepositoryBean
public interface SearchableCatalog<T extends SellableItem> extends Catalog<T> {
    List<T> findByNameContainingIgnoreCaseOrCodeContainingIgnoreCaseOrderByNameAscCodeAsc(
            String name, String code);

    default List<T> search(String query) {
        String term = query == null ? "" : query.strip();
        return findByNameContainingIgnoreCaseOrCodeContainingIgnoreCaseOrderByNameAscCodeAsc(term, term);
    }
}
