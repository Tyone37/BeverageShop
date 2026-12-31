package vn.edu.oosd.beverageshop.catalog;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import vn.edu.oosd.beverageshop.catalog.CatalogService.Details;
import vn.edu.oosd.beverageshop.catalog.CatalogService.Form;

/** Controller REST cung cấp API tra cứu, thêm, cập nhật giá và đổi trạng thái kinh doanh đồ uống. */
@RestController
@RequestMapping("/api/beverages")
public class CatalogController {
    private final CatalogService catalog;

    public CatalogController(CatalogService catalog) { this.catalog = catalog; }

    @GetMapping
    public List<Details> search(@RequestParam(defaultValue = "") String q) { return catalog.search(q); }

    @GetMapping("/{id}")
    public Details details(@PathVariable String id) { return catalog.findBeverage(id); }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Details create(@Valid @RequestBody Form form) { return catalog.create(form); }

    @PutMapping("/{id}")
    public Details update(@PathVariable String id, @Valid @RequestBody Form form) {
        return catalog.update(id, form);
    }

    public record Price(@NotNull @Positive @Digits(integer = 17, fraction = 2) BigDecimal price) {}

    @PatchMapping("/{id}/price")
    public Details updatePrice(@PathVariable String id, @Valid @RequestBody Price input) {
        return catalog.updatePrice(id, input.price());
    }

    public record Status(@NotNull Boolean active) {}

    @PatchMapping("/{id}/active")
    public Details setActive(@PathVariable String id, @Valid @RequestBody Status status) {
        return catalog.setActive(id, status.active());
    }
}
