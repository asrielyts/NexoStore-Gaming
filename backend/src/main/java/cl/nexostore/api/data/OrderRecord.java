package cl.nexostore.api.data;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity @Table(name="orders")
public class OrderRecord {
    @Id @Column(length=80) public String id;
    @Column(nullable=false) public Instant createdAt;
    @Column(length=80) public String userId;
    @Column(nullable=false, length=180) public String customerName;
    @Column(nullable=false, length=250) public String customerEmail;
    @Column(length=80) public String customerPhone;
    @Column(nullable=false, length=300) public String customerAddress;
    @Column(length=150) public String customerCity;
    @Column(nullable=false, length=150) public String customerRegion;
    @Lob public String customerNotes;
    @Column(nullable=false, precision=14, scale=2) public BigDecimal total = BigDecimal.ZERO;
    @Column(length=80) public String couponCode;
    @Column(precision=14, scale=2) public BigDecimal discountAmount=BigDecimal.ZERO;
    @Column(nullable=false, length=80) public String paymentMethod;
    @Column(nullable=false, length=40) public String status;
    @OneToMany(mappedBy="order", cascade=CascadeType.ALL, orphanRemoval=true, fetch=FetchType.LAZY)
    @OrderBy("id ASC") public List<OrderItemRecord> items = new ArrayList<>();
    public OrderRecord() {}
}
