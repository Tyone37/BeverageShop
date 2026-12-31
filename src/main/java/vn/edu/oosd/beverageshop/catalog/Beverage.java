package vn.edu.oosd.beverageshop.catalog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.util.Objects;
import javax.money.MonetaryAmount;

/** Thực thể đồ uống kế thừa {@link SellableItem}, lưu mã sản phẩm duy nhất, loại đồ uống, thương hiệu, dung tích và quy cách đóng gói. */
@Entity
public class Beverage extends SellableItem {
    @Column(unique = true, length = 30, updatable = false)
    private String code;
    @Enumerated(EnumType.STRING)
    private BeverageType type;
    @Column(length = 100)
    private String brand;
    private int volumeMl;
    @Enumerated(EnumType.STRING)
    private PackagingType packaging;

    protected Beverage() {}

    public Beverage(String code, String name, MonetaryAmount price, BeverageType type,
                    String brand, int volumeMl, PackagingType packaging) {
        super(name, price);
        this.code = ProductCode.normalize(code);
        describe(type, brand, volumeMl, packaging);
    }

    void describe(BeverageType type, String brand, int volumeMl, PackagingType packaging) {
        String label = requireText(brand);
        if (label.length() > 100 || volumeMl <= 0) {
            throw new IllegalArgumentException("Thương hiệu tối đa 100 ký tự và dung tích phải dương");
        }
        this.brand = label;
        this.type = Objects.requireNonNull(type);
        this.packaging = Objects.requireNonNull(packaging);
        this.volumeMl = volumeMl;
    }

    public String getCode() { return code; }
    public BeverageType getType() { return type; }
    public String getBrand() { return brand; }
    public int getVolumeMl() { return volumeMl; }
    public PackagingType getPackaging() { return packaging; }
}
