package vn.edu.oosd.beverageshop.catalog;

public enum BeverageType {
    SOFT_DRINK, WATER, JUICE, TEA, COFFEE, MILK, OTHER;

    @com.fasterxml.jackson.annotation.JsonCreator
    public static BeverageType fromJson(String name) { return valueOf(name); }
}
