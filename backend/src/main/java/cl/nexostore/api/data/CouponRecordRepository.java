package cl.nexostore.api.data;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
public interface CouponRecordRepository extends JpaRepository<CouponRecord,String> {
    Optional<CouponRecord> findByCodeIgnoreCase(String code);
}
