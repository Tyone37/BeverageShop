package vn.edu.oosd.beverageshop;

import org.salespointframework.EnableSalespoint;
import org.springframework.boot.SpringApplication;

/** Điểm khởi chạy ứng dụng quản lý bán hàng cửa hàng đồ uống BeverageShop sử dụng Spring Boot và Salespoint. */
@EnableSalespoint
public class BeverageShopApplication {
    public static void main(String[] args) {
        SpringApplication.run(BeverageShopApplication.class, args);
    }
}
