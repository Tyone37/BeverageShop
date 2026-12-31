package vn.edu.oosd.beverageshop.catalog;

/** Liệt kê các phân loại đồ uống kinh doanh tại cửa hàng (nước giải khát, nước suối, nước ép, trà, cà phê, sữa, khác). */
public enum BeverageType {
    SOFT_DRINK, WATER, JUICE, TEA, COFFEE, MILK, OTHER;

    @com.fasterxml.jackson.annotation.JsonCreator
    public static BeverageType fromJson(String name) { return valueOf(name); }
}
