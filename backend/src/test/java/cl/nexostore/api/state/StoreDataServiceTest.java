package cl.nexostore.api.state;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class StoreDataServiceTest {
    @Autowired
    StoreDataService data;
    @Autowired
    ObjectMapper mapper;

    @BeforeEach
    void reset() {
        data.resetStore();
    }

    @Test
    void publicCatalogDoesNotContainPrivateCollections() {
        var catalog = data.publicCatalog();
        assertTrue(catalog.has("products"));
        assertTrue(catalog.has("categories"));
        assertTrue(catalog.has("posts"));
        assertFalse(catalog.has("users"));
        assertFalse(catalog.has("orders"));
        assertFalse(catalog.has("messages"));
    }

    @Test
    void backendCalculatesPriceAndRejectedPaymentDoesNotReduceStock() throws Exception {
        int stock = data.publicCatalog().path("products").get(1).path("stock").asInt();
        var request = mapper.readTree("{\"customer\":{\"name\":\"Test\",\"email\":\"test@example.cl\",\"address\":\"Demo 1\",\"region\":\"RM\"},\"items\":[{\"productId\":\"P102\",\"quantity\":2,\"price\":1}],\"paymentMethod\":\"demo\",\"simulateFailure\":true}");
        var order = data.createOrder(request, null);
        assertEquals("rechazado", order.path("status").asText());
        assertEquals(69980, order.path("total").asDouble());
        assertEquals(stock, data.publicCatalog().path("products").get(1).path("stock").asInt());
    }

    @Test
    void duplicateLinesCannotBypassStockValidation() throws Exception {
        int stock = data.publicCatalog().path("products").get(1).path("stock").asInt();
        var request = mapper.readTree("{\"customer\":{\"name\":\"Test\",\"email\":\"test@example.cl\",\"address\":\"Demo 1\",\"region\":\"RM\"},\"items\":[{\"productId\":\"P102\",\"quantity\":15},{\"productId\":\"P102\",\"quantity\":15}],\"paymentMethod\":\"demo\"}");
        assertThrows(IllegalArgumentException.class, () -> data.createOrder(request, null));
        assertEquals(stock, data.publicCatalog().path("products").get(1).path("stock").asInt());
    }

    @Test
    void orderIsStoredWithSeparateLineItems() throws Exception {
        var request = mapper.readTree("{\"customer\":{\"name\":\"Test\",\"email\":\"test@example.cl\",\"address\":\"Demo 1\",\"region\":\"RM\"},\"items\":[{\"productId\":\"P102\",\"quantity\":2}],\"paymentMethod\":\"transferencia\"}");
        var created = data.createOrder(request, null);
        var saved = data.state().path("orders").get(0);
        assertEquals(created.path("id").asText(), saved.path("id").asText());
        assertEquals(1, saved.path("items").size());
        assertEquals(2, saved.path("items").get(0).path("quantity").asInt());
    }

    @Test
    void shoppingCartCanBeSavedAndLoadedFromDatabase() throws Exception {
        String cartKey = "test-cart-key-1234567890";
        var items = mapper.readTree("[{\"productId\":\"P101\",\"quantity\":3}]");
        data.saveCart(cartKey, items);
        var saved = data.getCart(cartKey);
        assertEquals(1, saved.size());
        assertEquals("P101", saved.get(0).path("productId").asText());
        assertEquals(3, saved.get(0).path("quantity").asInt());
    }

    @Test
    void successfulOrderReducesServerStock() throws Exception {
        int stock = data.publicCatalog().path("products").get(1).path("stock").asInt();
        var request = mapper.readTree("{\"customer\":{\"name\":\"Test\",\"email\":\"test@example.cl\",\"address\":\"Demo 1\",\"region\":\"RM\"},\"items\":[{\"productId\":\"P102\",\"quantity\":1}],\"paymentMethod\":\"demo\",\"simulateFailure\":false}");
        var order = data.createOrder(request, null);
        assertEquals("pagado", order.path("status").asText());
        assertEquals(stock - 1, data.publicCatalog().path("products").get(1).path("stock").asInt());
    }
    @Test
    void couponDiscountIsAppliedAndUseLimitMarksItRedeemed() throws Exception {
        var coupon = data.createCoupon(mapper.readTree("{\"code\":\"TEST10\",\"discountType\":\"percentage\",\"discountValue\":10,\"usesLimit\":1,\"usesCount\":0,\"expirationDate\":\"2099-12-31\"}"));
        var request = mapper.readTree("{\"customer\":{\"name\":\"Test\",\"email\":\"test@example.cl\",\"address\":\"Demo 1\",\"region\":\"RM\"},\"items\":[{\"productId\":\"P102\",\"quantity\":1}],\"paymentMethod\":\"demo\",\"couponCode\":\"TEST10\"}");
        var order=data.createOrder(request,null);
        assertEquals(31491,order.path("total").asDouble(),0.01);
        assertEquals("canjeado",data.state().path("coupons").get(0).path("status").asText());
        assertThrows(IllegalArgumentException.class,()->data.validateCoupon("TEST10",new java.math.BigDecimal("69980")));
    }

    @Test
    void supplierCanBeAssignedToProductAndCannotBeDeletedWhileUsed() throws Exception {
        var supplier=data.createSupplier(mapper.readTree("{\"name\":\"Proveedor demo\",\"email\":\"proveedor@example.cl\"}"));
        var product=data.createProduct(mapper.readTree("{\"name\":\"Producto test\",\"categoryId\":\"teclados\",\"supplierId\":\""+supplier.path("id").asText()+"\",\"price\":1000,\"oldPrice\":0,\"stock\":2}"));
        assertEquals(supplier.path("id").asText(),product.path("supplierId").asText());
        assertThrows(IllegalArgumentException.class,()->data.deleteSupplier(supplier.path("id").asText()));
    }

    @Test
    void orderCanBeDeletedFromPersistentStore() throws Exception {
        var request=mapper.readTree("{\"customer\":{\"name\":\"Test\",\"email\":\"test@example.cl\",\"address\":\"Demo 1\",\"region\":\"RM\"},\"items\":[{\"productId\":\"P102\",\"quantity\":1}],\"paymentMethod\":\"demo\"}");
        var order=data.createOrder(request,null);
        data.deleteOrder(order.path("id").asText());
        assertTrue(data.state().path("orders").isEmpty());
    }

}
