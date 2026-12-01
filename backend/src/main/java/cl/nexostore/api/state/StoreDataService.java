package cl.nexostore.api.state;

import cl.nexostore.api.data.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@Service
public class StoreDataService {
    private final StoreSnapshotRepository legacySnapshots;
    private final ProductRecordRepository products;
    private final CategoryRecordRepository categories;
    private final PostRecordRepository posts;
    private final MessageRecordRepository messages;
    private final OrderRecordRepository orders;
    private final ShoppingCartRecordRepository carts;
    private final ShoppingCartItemRecordRepository cartItems;
    private final ObjectMapper mapper;

    public StoreDataService(StoreSnapshotRepository legacySnapshots, ProductRecordRepository products,
                            CategoryRecordRepository categories, PostRecordRepository posts,
                            MessageRecordRepository messages, OrderRecordRepository orders,
                            ShoppingCartRecordRepository carts, ShoppingCartItemRecordRepository cartItems,
                            ObjectMapper mapper) {
        this.legacySnapshots = legacySnapshots;
        this.products = products;
        this.categories = categories;
        this.posts = posts;
        this.messages = messages;
        this.orders = orders;
        this.carts = carts;
        this.cartItems = cartItems;
        this.mapper = mapper;
    }

    /** One-time migration: import legacy snapshot or seed data into normalized tables. */
    @Transactional
    public synchronized void initializeRelationalData() {
        if (products.count() > 0 || categories.count() > 0 || posts.count() > 0 ||
                messages.count() > 0 || orders.count() > 0) return;
        try {
            Optional<StoreSnapshot> old = legacySnapshots.findById(1L);
            ObjectNode source;
            if (old.isPresent() && old.get().getPayload() != null && !old.get().getPayload().isBlank()) {
                source = (ObjectNode) mapper.readTree(old.get().getPayload());
            } else {
                try (InputStream in = new ClassPathResource("store-seed.json").getInputStream()) {
                    source = (ObjectNode) mapper.readTree(in);
                }
            }
            importProducts(source.path("products"));
            importCategories(source.path("categories"));
            importPosts(source.path("posts"));
            importMessages(source.path("messages"));
            importOrders(source.path("orders"));
            // The snapshot is now only a legacy migration source; avoid retaining duplicate customer/order data.
            legacySnapshots.deleteById(1L);
        } catch (Exception ex) {
            throw new IllegalStateException("No se pudo migrar la información inicial a las tablas SQL", ex);
        }
    }

    @Transactional(readOnly = true)
    public synchronized ObjectNode state() {
        ObjectNode result = mapper.createObjectNode();
        result.put("version", 2);
        ArrayNode productArray = mapper.createArrayNode();
        products.findAll().forEach(p -> productArray.add(productJson(p)));
        ArrayNode categoryArray = mapper.createArrayNode();
        categories.findAll().forEach(c -> categoryArray.add(parseObject(c.payload)));
        ArrayNode postArray = mapper.createArrayNode();
        posts.findAll().forEach(p -> postArray.add(parseObject(p.payload)));
        ArrayNode orderArray = mapper.createArrayNode();
        orders.findAll().stream().sorted(Comparator.comparing((OrderRecord o) -> o.createdAt).reversed())
                .forEach(o -> orderArray.add(orderJson(o, true)));
        ArrayNode messageArray = mapper.createArrayNode();
        messages.findAll().stream().sorted(Comparator.comparing((MessageRecord m) -> m.date).reversed())
                .forEach(m -> messageArray.add(messageJson(m)));
        result.set("products", productArray);
        result.set("categories", categoryArray);
        result.set("posts", postArray);
        result.set("orders", orderArray);
        result.set("messages", messageArray);
        return result;
    }

    @Transactional(readOnly = true)
    public synchronized ObjectNode publicCatalog() {
        ObjectNode all = state(), result = mapper.createObjectNode();
        result.set("products", all.path("products").deepCopy());
        result.set("categories", all.path("categories").deepCopy());
        result.set("posts", all.path("posts").deepCopy());
        return result;
    }

    @Transactional(readOnly = true)
    public synchronized ObjectNode adminState(List<?> safeUsers) {
        ObjectNode result = state();
        result.set("users", mapper.valueToTree(safeUsers));
        return result;
    }

    @Transactional(readOnly = true)
    public synchronized ArrayNode getCart(String cartKey) {
        ArrayNode result = mapper.createArrayNode();
        for (ShoppingCartItemRecord item : cartItems.findByCart_CartKeyOrderByIdAsc(cartKey)) {
            ObjectNode row = mapper.createObjectNode(); row.put("productId", item.productId); row.put("quantity", item.quantity); result.add(row);
        }
        return result;
    }

    @Transactional
    public synchronized ArrayNode saveCart(String cartKey, JsonNode requested) {
        if (cartKey == null || cartKey.length() < 20 || cartKey.length() > 80 || !requested.isArray())
            throw new IllegalArgumentException("Carrito inválido.");
        Map<String, Integer> merged = new LinkedHashMap<>();
        for (JsonNode line : requested) {
            String productId = line.path("productId").asText();
            int quantity = line.path("quantity").asInt(0);
            ProductRecord product = products.findById(productId).orElse(null);
            if (product == null || quantity < 1) continue;
            merged.merge(productId, quantity, Integer::sum);
        }
        ShoppingCartRecord cart = carts.findById(cartKey).orElseGet(ShoppingCartRecord::new);
        cart.cartKey = cartKey; cart.updatedAt = Instant.now(); carts.save(cart);
        cartItems.deleteByCart_CartKey(cartKey);
        for (var entry : merged.entrySet()) {
            ProductRecord product = products.findById(entry.getKey()).orElse(null);
            if (product == null || product.stock < 1) continue;
            ShoppingCartItemRecord item = new ShoppingCartItemRecord(); item.cart = cart; item.productId = product.id;
            item.quantity = Math.min(product.stock, entry.getValue()); cartItems.save(item);
        }
        return getCart(cartKey);
    }

    @Transactional
    public synchronized void deleteCart(String cartKey) {
        cartItems.deleteByCart_CartKey(cartKey); carts.deleteById(cartKey);
    }

    @Transactional
    public synchronized ObjectNode createOrder(JsonNode request, String userId) {
        JsonNode customer = request.path("customer"), requestedItems = request.path("items");
        String customerName = customer.path("name").asText().trim();
        String customerEmail = customer.path("email").asText().trim();
        String address = customer.path("address").asText().trim();
        String region = customer.path("region").asText().trim();
        if (customerName.isBlank() || !customerEmail.contains("@") || address.isBlank() || region.isBlank() ||
                !requestedItems.isArray() || requestedItems.isEmpty())
            throw new IllegalArgumentException("Completa los datos del checkout.");

        Map<String, Integer> quantities = new LinkedHashMap<>();
        for (JsonNode line : requestedItems) {
            String productId = line.path("productId").asText();
            JsonNode quantityNode = line.path("quantity");
            if (productId.isBlank() || !quantityNode.isIntegralNumber() || quantityNode.asInt() < 1)
                throw new IllegalArgumentException("Cantidad inválida.");
            quantities.merge(productId, quantityNode.asInt(), Integer::sum);
        }

        boolean failed = request.path("simulateFailure").asBoolean(false);
        OrderRecord order = new OrderRecord();
        order.id = "ORD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        order.createdAt = Instant.now();
        order.userId = userId == null ? "" : userId;
        order.customerName = customerName;
        order.customerEmail = customerEmail;
        order.customerPhone = customer.path("phone").asText("").trim();
        order.customerAddress = address;
        order.customerCity = customer.path("city").asText("").trim();
        order.customerRegion = region;
        order.customerNotes = customer.path("notes").asText("").trim();
        order.paymentMethod = request.path("paymentMethod").asText("demo");
        order.status = failed ? "rechazado" : "pagado";
        BigDecimal total = BigDecimal.ZERO;

        for (var entry : quantities.entrySet()) {
            ProductRecord product = products.findById(entry.getKey()).orElse(null);
            int quantity = entry.getValue();
            if (product == null || product.stock < quantity)
                throw new IllegalArgumentException("Stock insuficiente para " + (product == null ? entry.getKey() : product.name) + ".");
            BigDecimal unitPrice = product.price == null ? BigDecimal.ZERO : product.price;
            BigDecimal subtotal = unitPrice.multiply(BigDecimal.valueOf(quantity));
            total = total.add(subtotal);
            OrderItemRecord item = new OrderItemRecord();
            item.order = order;
            item.productId = product.id;
            item.productName = product.name;
            item.unitPrice = unitPrice;
            item.quantity = quantity;
            item.subtotal = subtotal;
            order.items.add(item);
            if (!failed) {
                product.stock -= quantity;
                ObjectNode productPayload = productJson(product);
                productPayload.put("stock", product.stock);
                product.payload = productPayload.toString();
                products.save(product);
            }
        }
        order.total = total;
        orders.save(order);
        return orderJson(orders.findById(order.id).orElse(order), true);
    }

    @Transactional(readOnly = true)
    public synchronized Optional<ObjectNode> findOrder(String id) {
        return orders.findById(id).map(o -> orderJson(o, false));
    }

    @Transactional
    public synchronized ObjectNode createMessage(JsonNode body) {
        String name = body.path("name").asText().trim();
        String email = body.path("email").asText().trim();
        String text = body.path("message").asText().trim();
        if (name.isBlank() || !email.contains("@") || text.isBlank())
            throw new IllegalArgumentException("Completa el formulario.");
        MessageRecord m = new MessageRecord();
        m.id = "M-" + UUID.randomUUID().toString().substring(0, 8);
        m.name = name; m.email = email; m.message = text; m.date = Instant.now().toString();
        messages.save(m);
        return messageJson(m);
    }

    @Transactional
    public synchronized void deleteMessage(String id) { messages.deleteById(id); }

    @Transactional
    public synchronized ObjectNode updateOrder(String id, String status) {
        Set<String> allowed = Set.of("pagado", "preparando", "enviado", "entregado", "rechazado");
        if (!allowed.contains(status)) throw new IllegalArgumentException("Estado de pedido inválido.");
        OrderRecord order = orders.findById(id).orElseThrow(() -> new NoSuchElementException("Pedido no encontrado."));
        order.status = status;
        return orderJson(orders.save(order), true);
    }

    @Transactional
    public synchronized ObjectNode updateProduct(String id, JsonNode patch) {
        ProductRecord record = products.findById(id).orElseThrow(() -> new NoSuchElementException("Producto no encontrado."));
        ObjectNode p = productJson(record);
        patch.fields().forEachRemaining(e -> { if (!e.getKey().equals("id")) p.set(e.getKey(), e.getValue().deepCopy()); });
        validateProduct(p);
        recordFromJson(p, record);
        products.save(record);
        return productJson(record);
    }

    @Transactional
    public synchronized ObjectNode createProduct(JsonNode body) {
        ObjectNode p = body.deepCopy();
        p.put("id", "P-" + UUID.randomUUID().toString().substring(0, 8));
        validateProduct(p);
        ProductRecord record = new ProductRecord(); recordFromJson(p, record);
        products.save(record);
        return productJson(record);
    }

    @Transactional
    public synchronized void deleteProduct(String id) { products.deleteById(id); }

    @Transactional
    public synchronized ObjectNode createCategory(JsonNode body) {
        if (body.path("name").asText().isBlank()) throw new IllegalArgumentException("Se requiere un nombre.");
        ObjectNode c = body.deepCopy(); c.put("id", "C-" + UUID.randomUUID().toString().substring(0, 8));
        CategoryRecord record = categoryFromJson(c); categories.save(record); return parseObject(record.payload);
    }

    @Transactional
    public synchronized ObjectNode updateCategory(String id, JsonNode patch) {
        CategoryRecord record = categories.findById(id).orElseThrow(() -> new NoSuchElementException("Categoría no encontrada."));
        ObjectNode c = parseObject(record.payload);
        if (patch.has("name") && patch.path("name").asText().isBlank()) throw new IllegalArgumentException("Nombre obligatorio.");
        patch.fields().forEachRemaining(e -> { if (!e.getKey().equals("id")) c.set(e.getKey(), e.getValue().deepCopy()); });
        record.name = c.path("name").asText(); record.icon=c.path("icon").asText(""); record.description=c.path("description").asText(""); record.payload = c.toString(); categories.save(record); return c;
    }

    @Transactional
    public synchronized void deleteCategory(String id) {
        for (ProductRecord p : products.findAll()) if (id.equals(p.categoryId))
            throw new IllegalArgumentException("Esta categoría contiene productos.");
        categories.deleteById(id);
    }

    @Transactional
    public synchronized void resetStore() {
        products.deleteAll(); categories.deleteAll(); posts.deleteAll(); messages.deleteAll(); orders.deleteAll(); cartItems.deleteAll(); carts.deleteAll();
        try (InputStream in = new ClassPathResource("store-seed.json").getInputStream()) {
            ObjectNode seed = (ObjectNode) mapper.readTree(in);
            importProducts(seed.path("products")); importCategories(seed.path("categories")); importPosts(seed.path("posts"));
        } catch (Exception ex) { throw new IllegalStateException("No se pudo reiniciar la tienda", ex); }
    }

    private void importProducts(JsonNode array) { if (array.isArray()) for (JsonNode n : array) { ProductRecord p = new ProductRecord(); recordFromJson(n.deepCopy(), p); products.save(p); } }
    private void importCategories(JsonNode array) { if (array.isArray()) for (JsonNode n : array) categories.save(categoryFromJson(n.deepCopy())); }
    private void importPosts(JsonNode array) { if (array.isArray()) for (JsonNode n : array) { PostRecord p = new PostRecord(); p.id=n.path("id").asText(); p.tag=n.path("tag").asText(""); p.date=n.path("date").asText(""); p.title=n.path("title").asText(); p.excerpt=n.path("excerpt").asText(""); p.body=n.path("body").asText(""); p.payload=n.toString(); posts.save(p); } }
    private void importMessages(JsonNode array) { if (array.isArray()) for (JsonNode n : array) { MessageRecord m=new MessageRecord(); m.id=n.path("id").asText(); m.name=n.path("name").asText(); m.email=n.path("email").asText(); m.message=n.path("message").asText(); m.date=n.path("date").asText(Instant.now().toString()); messages.save(m); } }
    private void importOrders(JsonNode array) {
        if (!array.isArray()) return;
        for (JsonNode n : array) {
            OrderRecord o=new OrderRecord(); o.id=n.path("id").asText("ORD-"+UUID.randomUUID());
            try { o.createdAt=Instant.parse(n.path("createdAt").asText()); } catch(Exception e) { o.createdAt=Instant.now(); }
            o.userId=n.path("userId").asText(""); JsonNode c=n.path("customer");
            o.customerName=c.path("name").asText("Cliente"); o.customerEmail=c.path("email").asText("sin-correo@example.invalid");
            o.customerPhone=c.path("phone").asText(""); o.customerAddress=c.path("address").asText("Sin dirección");
            o.customerCity=c.path("city").asText(""); o.customerRegion=c.path("region").asText("Sin región"); o.customerNotes=c.path("notes").asText("");
            o.total=decimal(n.path("total")); o.paymentMethod=n.path("paymentMethod").asText("demo"); o.status=n.path("status").asText("pagado");
            JsonNode lines=n.path("items"); if(lines.isArray()) for(JsonNode line:lines){ OrderItemRecord i=new OrderItemRecord(); i.order=o; i.productId=line.path("productId").asText(""); i.productName=line.path("name").asText("Producto"); i.unitPrice=decimal(line.path("unitPrice")); i.quantity=line.path("quantity").asInt(1); i.subtotal=decimal(line.path("subtotal")); o.items.add(i); }
            orders.save(o);
        }
    }

    private void recordFromJson(JsonNode node, ProductRecord r) {
        ObjectNode p=node.deepCopy(); r.id=p.path("id").asText(); r.name=p.path("name").asText(); r.categoryId=p.path("categoryId").asText();
        r.price=decimal(p.path("price")); r.oldPrice=decimal(p.path("oldPrice")); r.stock=p.path("stock").asInt(); r.badge=p.path("badge").asText(""); r.art=p.path("art").asText(""); r.color=p.path("color").asText(""); r.description=p.path("description").asText(""); r.payload=p.toString();
    }
    private CategoryRecord categoryFromJson(JsonNode n) { CategoryRecord r=new CategoryRecord(); r.id=n.path("id").asText(); r.name=n.path("name").asText(); r.icon=n.path("icon").asText(""); r.description=n.path("description").asText(""); r.payload=n.toString(); return r; }
    private ObjectNode productJson(ProductRecord r) { ObjectNode p=parseObject(r.payload); p.put("id",r.id); p.put("name",r.name); p.put("categoryId",r.categoryId); p.put("price",r.price); p.put("oldPrice",r.oldPrice); p.put("stock",r.stock); p.put("badge",r.badge==null?"":r.badge); p.put("art",r.art==null?"":r.art); p.put("color",r.color==null?"":r.color); p.put("description",r.description==null?"":r.description); return p; }
    private ObjectNode messageJson(MessageRecord m) { ObjectNode n=mapper.createObjectNode(); n.put("id",m.id); n.put("name",m.name); n.put("email",m.email); n.put("message",m.message); n.put("date",m.date); return n; }
    private ObjectNode orderJson(OrderRecord o, boolean includeCustomer) {
        ObjectNode n=mapper.createObjectNode(); n.put("id",o.id); n.put("createdAt",o.createdAt.toString()); n.put("userId",o.userId==null?"":o.userId);
        if(includeCustomer){ ObjectNode c=mapper.createObjectNode(); c.put("name",o.customerName); c.put("email",o.customerEmail); c.put("phone",o.customerPhone); c.put("address",o.customerAddress); c.put("city",o.customerCity); c.put("region",o.customerRegion); c.put("notes",o.customerNotes==null?"":o.customerNotes); n.set("customer",c); }
        ArrayNode lines=mapper.createArrayNode(); for(OrderItemRecord i:o.items){ ObjectNode l=mapper.createObjectNode(); l.put("productId",i.productId==null?"":i.productId); l.put("name",i.productName); l.put("unitPrice",i.unitPrice); l.put("quantity",i.quantity); l.put("subtotal",i.subtotal); lines.add(l); }
        n.set("items",lines); n.put("total",o.total); n.put("paymentMethod",o.paymentMethod); n.put("status",o.status); return n;
    }
    private void validateProduct(ObjectNode p) {
        if (p.path("name").asText().isBlank() || p.path("price").asDouble(-1)<0 || p.path("oldPrice").asDouble(0)<0 || p.path("stock").asInt(-1)<0 || !categories.existsById(p.path("categoryId").asText()))
            throw new IllegalArgumentException("Producto inválido.");
    }
    private BigDecimal decimal(JsonNode n) { try { return new BigDecimal(n.asText("0")); } catch(Exception e) { return BigDecimal.ZERO; } }
    private ObjectNode parseObject(String json) { try { return (ObjectNode) mapper.readTree(json); } catch(Exception e) { return mapper.createObjectNode(); } }
}
