package cl.nexostore.api.data;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface ShoppingCartItemRecordRepository extends JpaRepository<ShoppingCartItemRecord, Long> {
    List<ShoppingCartItemRecord> findByCart_CartKeyOrderByIdAsc(String cartKey);
    void deleteByCart_CartKey(String cartKey);
}
