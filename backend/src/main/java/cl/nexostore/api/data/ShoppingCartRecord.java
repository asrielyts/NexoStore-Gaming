package cl.nexostore.api.data;
import jakarta.persistence.*;
import java.time.Instant;
@Entity @Table(name="shopping_carts")
public class ShoppingCartRecord {
    @Id @Column(name="cart_key", length=80) public String cartKey;
    @Column(nullable=false) public Instant updatedAt;
    public ShoppingCartRecord() {}
}
