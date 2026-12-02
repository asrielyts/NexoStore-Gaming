package cl.nexostore.api.data;
import jakarta.persistence.*;
@Entity @Table(name="suppliers")
public class SupplierRecord {
    @Id @Column(length=80) public String id;
    @Column(nullable=false,length=180) public String name;
    @Column(length=180) public String contactName;
    @Column(length=180) public String email;
    @Column(length=80) public String phone;
    @Column(length=500) public String address;
    @Lob public String notes;
    public SupplierRecord() {}
}
