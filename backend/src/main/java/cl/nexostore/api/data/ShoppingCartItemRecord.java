package cl.nexostore.api.data;
import jakarta.persistence.*;
@Entity @Table(name="shopping_cart_items")
public class ShoppingCartItemRecord {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="cart_key", nullable=false) public ShoppingCartRecord cart;
    @Column(nullable=false, length=80) public String productId;
    @Column(nullable=false) public int quantity;
    public ShoppingCartItemRecord() {}
}
