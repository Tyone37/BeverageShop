package vn.edu.oosd.beverageshop.combo;

import java.util.List;
import org.salespointframework.catalog.Catalog;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import vn.edu.oosd.beverageshop.catalog.ProductCode;

/** Kho lưu trữ mở rộng {@link org.salespointframework.catalog.Catalog} cho {@link Combo} kèm tra cứu mã combo. */
public interface ComboCatalog extends Catalog<Combo> {
    // Giữ mã tra cứu đã phát hành, không thêm thuộc tính code vào mô hình Combo.
    @Modifying(flushAutomatically = true)
    @Query(value = "update product set code = :code where product_id = :id and code is null", nativeQuery = true)
    int assignLookupCode(String id, String code);

    @Query("select column(c.code as String) from Combo c where c.id.productId = :id")
    String lookupCode(String id);

    record Match(Combo combo, String code) {}

    @Query("""
            select new vn.edu.oosd.beverageshop.combo.ComboCatalog$Match(c, column(c.code as String))
            from Combo c where locate(upper(:term), upper(c.name)) > 0
                or locate(upper(:term), upper(column(c.code as String))) > 0
            order by c.name, column(c.code as String)
            """)
    List<Match> matches(String term);

    default Combo insert(Combo combo, String code) {
        String normalized = ProductCode.normalize(code);
        Combo saved = save(combo);
        try {
            if (assignLookupCode(saved.getId().toString(), normalized) != 1) {
                throw new IllegalStateException("Không thể gán mã tra cứu combo");
            }
        } catch (org.springframework.dao.DataIntegrityViolationException duplicate) {
            throw ProductCode.duplicate();
        }
        return saved;
    }
}
