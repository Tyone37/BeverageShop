package vn.edu.oosd.beverageshop.combo;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import vn.edu.oosd.beverageshop.combo.ComboService.Details;
import vn.edu.oosd.beverageshop.combo.ComboService.Form;

/** Controller REST cung cấp API tra cứu, tạo, cập nhật và ngừng/mở lại kinh doanh combo đồ uống. */
@RestController
@RequestMapping("/api/combos")
public class ComboController {
    private final ComboService combos;

    public ComboController(ComboService combos) { this.combos = combos; }

    @GetMapping
    public List<Details> search(@RequestParam(defaultValue = "") String q) { return combos.search(q); }

    @GetMapping("/{id}")
    public Details details(@PathVariable String id) { return combos.getDetails(id); }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Details create(@Valid @RequestBody Form form) { return combos.saveCombo(form); }

    @PutMapping("/{id}")
    public Details update(@PathVariable String id, @Valid @RequestBody Form form) {
        return combos.update(id, form);
    }

    public record Status(@NotNull Boolean active) {}

    @PatchMapping("/{id}/active")
    public Details setActive(@PathVariable String id, @Valid @RequestBody Status status) {
        return combos.setActive(id, status.active());
    }
}
