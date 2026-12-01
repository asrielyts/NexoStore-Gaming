package cl.nexostore.api.state;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/cart")
public class CartController {
    private final StoreDataService data;
    public CartController(StoreDataService data) { this.data = data; }

    @GetMapping("/{key}")
    public ArrayNode get(@PathVariable("key") String key) { return data.getCart(key); }

    @PutMapping("/{key}")
    public ResponseEntity<?> save(@PathVariable("key") String key, @RequestBody JsonNode body) {
        try { return ResponseEntity.ok(data.saveCart(key, body.path("items"))); }
        catch (IllegalArgumentException e) { return ResponseEntity.badRequest().body(Map.of("error", e.getMessage())); }
    }

    @DeleteMapping("/{key}")
    public ResponseEntity<Void> delete(@PathVariable("key") String key) { data.deleteCart(key); return ResponseEntity.noContent().build(); }
}
