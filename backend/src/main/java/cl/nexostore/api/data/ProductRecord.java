package cl.nexostore.api.data;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity @Table(name="products")
public class ProductRecord {
    @Id @Column(length=80) public String id;
    @Column(nullable=false, length=250) public String name;
    @Column(nullable=false, length=80) public String categoryId;
    @Column(length=80) public String supplierId;
    @Column(nullable=false, precision=14, scale=2) public BigDecimal price = BigDecimal.ZERO;
    @Column(nullable=false, precision=14, scale=2) public BigDecimal oldPrice = BigDecimal.ZERO;
    @Column(nullable=false) public int stock;
    @Column(length=120) public String badge;
    @Column(length=100) public String art;
    @Column(length=40) public String color;
    @Lob public String description;
    // Keeps optional/custom product attributes without losing them during updates.
    @Lob @Column(nullable=false) public String payload;
    public ProductRecord() {}
}
