package vn.edu.oosd.beverageshop.catalog;

/** Liệt kê các quy cách đóng gói đồ uống (lon, chai, hộp, ly, khác). */
public enum PackagingType {
    CAN, BOTTLE, CARTON, CUP, OTHER;

    @com.fasterxml.jackson.annotation.JsonCreator
    public static PackagingType fromJson(String name) { return valueOf(name); }
}
