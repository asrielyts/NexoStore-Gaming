package cl.nexostore.api.data;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
@Entity @Table(name="coupons")
public class CouponRecord {
    @Id @Column(length=80) public String id;
    @Column(nullable=false,unique=true,length=80) public String code;
    @Column(nullable=false,length=20) public String discountType;
    @Column(nullable=false,precision=14,scale=2) public BigDecimal discountValue=BigDecimal.ZERO;
    @Column(nullable=false) public int usesLimit=1;
    @Column(nullable=false) public int usesCount=0;
    @Column(nullable=false) public LocalDate expirationDate;
    @Lob public String description;
    public CouponRecord() {}
}
