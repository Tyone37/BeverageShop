package vn.edu.oosd.beverageshop.catalog;

import java.util.List;
import org.salespointframework.catalog.Catalog;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.NoRepositoryBean;

/** Giao diện mở rộng hỗ trợ tìm kiếm không phân biệt hoa thường theo mã hoặc tên sản phẩm. */
@NoRepositoryBean
public interface SearchableCatalog<T extends SellableItem> extends Catalog<T> {
    // Salespoint dùng chung bảng Product. Mã tra cứu combo cũ vẫn nằm ở cột code.
    @Query("""
            select p from #{#entityName} p
            where locate(upper(:term), upper(p.name)) > 0
               or locate(upper(:term), upper(column(p.code as String))) > 0
            order by p.name, column(p.code as String)
            """)
    List<T> searchTerm(String term);

    default List<T> search(String query) {
        String term = query == null ? "" : query.strip();
        return searchTerm(term);
    }
}
