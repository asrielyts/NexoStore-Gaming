package cl.nexostore.api.data;
import jakarta.persistence.*;
@Entity @Table(name="categories")
public class CategoryRecord {
    @Id @Column(length=80) public String id;
    @Column(nullable=false, length=180) public String name;
    @Column(length=80) public String icon;
    @Column(length=500) public String description;
    @Lob @Column(nullable=false) public String payload;
    public CategoryRecord() {}
}
