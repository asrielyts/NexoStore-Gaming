package cl.nexostore.api.data;
import jakarta.persistence.*;
import java.math.BigDecimal;
@Entity @Table(name="order_items")
public class OrderItemRecord {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="order_id", nullable=false) public OrderRecord order;
    @Column(length=80) public String productId;
    @Column(nullable=false, length=250) public String productName;
    @Column(nullable=false, precision=14, scale=2) public BigDecimal unitPrice;
    @Column(nullable=false) public int quantity;
    @Column(nullable=false, precision=14, scale=2) public BigDecimal subtotal;
    public OrderItemRecord() {}
}
