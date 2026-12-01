package cl.nexostore.api.data;
import jakarta.persistence.*;
@Entity @Table(name="posts")
public class PostRecord {
    @Id @Column(length=100) public String id;
    @Column(length=120) public String tag;
    @Column(length=80) public String date;
    @Column(nullable=false, length=250) public String title;
    @Column(length=500) public String excerpt;
    @Lob public String body;
    @Lob @Column(nullable=false) public String payload;
    public PostRecord() {}
}
