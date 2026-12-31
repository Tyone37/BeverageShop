package vn.edu.oosd.beverageshop.catalog;

public enum PackagingType {
    CAN, BOTTLE, CARTON, CUP, OTHER;

    @com.fasterxml.jackson.annotation.JsonCreator
    public static PackagingType fromJson(String name) { return valueOf(name); }
}
