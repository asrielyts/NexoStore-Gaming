package cl.nexostore.api.data;
import jakarta.persistence.*;
@Entity @Table(name="contact_messages")
public class MessageRecord {
    @Id @Column(length=100) public String id;
    @Column(nullable=false, length=180) public String name;
    @Column(nullable=false, length=250) public String email;
    @Lob @Column(nullable=false) public String message;
    @Column(nullable=false, length=80) public String date;
    public MessageRecord() {}
}
