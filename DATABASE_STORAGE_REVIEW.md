# NexoStore-Gaming — almacenamiento en base de datos

## Qué se cambió

La persistencia activa ya no usa `STORE_SNAPSHOT.PAYLOAD` como almacenamiento principal. Spring Boot crea/actualiza las tablas mediante `spring.jpa.hibernate.ddl-auto=update`.

| Tabla | Datos |
|---|---|
| `STORE_USERS` | Cuentas, correo, contraseña cifrada, rol y estado activo. |
| `PRODUCTS` | Un registro por producto; incluye `SUPPLIER_ID` que lo relaciona con `SUPPLIERS`, además de nombre, categoría, precio, stock y atributos del producto. `PAYLOAD` conserva atributos opcionales. |
| `CATEGORIES` | Un registro por categoría; columnas `ID`, `NAME`, `ICON`, `DESCRIPTION` y `PAYLOAD` para atributos opcionales. |
| `POSTS` | Una fila por publicación/guía; columnas `ID`, `TAG`, `DATE`, `TITLE`, `EXCERPT`, `BODY` y `PAYLOAD` para atributos opcionales. |
| `ORDERS` | Una fila por pedido; fecha, usuario, datos del comprador, subtotal, descuento aplicado, código de cupón, total, método de pago y estado. Se puede eliminar desde el panel; sus líneas se eliminan en cascada. |
| `ORDER_ITEMS` | Una fila por línea de compra; pedido, ID y nombre del producto guardado al comprar, precio unitario, cantidad y subtotal. Conserva el precio/nombre histórico aunque luego se edite o elimine el producto del catálogo. |
| `CONTACT_MESSAGES` | Mensajes de contacto con nombre, correo, texto y fecha. |
| `SHOPPING_CARTS` | Carrito persistente identificado por una clave aleatoria del navegador y fecha de actualización. |
| `SHOPPING_CART_ITEMS` | Productos y cantidades de cada carrito. |
| `SUPPLIERS` | Proveedores: nombre, contacto, correo, teléfono, dirección y notas. |
| `COUPONS` | Código, tipo y valor de descuento, límite de usos, usos realizados y fecha de expiración. El estado se calcula como disponible, canjeado o expirado. |

## Migración de datos existentes

Al iniciar el backend, `StoreDataService.initializeRelationalData()` importa una sola vez los datos que estaban en la fila antigua de `STORE_SNAPSHOT` (productos, categorías, publicaciones, mensajes y órdenes) a las tablas nuevas. Si no existe snapshot, usa `store-seed.json` como datos iniciales.

Después de una migración exitosa, se elimina la fila antigua del snapshot para no mantener una copia duplicada de datos personales/pedidos. La tabla legacy puede seguir apareciendo en H2, pero ya no se usa para guardar datos nuevos.

No borres `backend/data/nexostore.mv.db` antes de iniciar la versión actualizada: allí puede estar el snapshot que debe migrarse.

## Consultas útiles en H2 Console

```sql
-- Ver las tablas
SHOW TABLES;

-- Productos
SELECT ID, NAME, CATEGORY_ID, PRICE, OLD_PRICE, STOCK, BADGE, DESCRIPTION
FROM PRODUCTS ORDER BY ID;

-- Categorías
SELECT ID, NAME FROM CATEGORIES ORDER BY ID;

-- Pedidos más recientes
SELECT ID, CREATED_AT, CUSTOMER_NAME, CUSTOMER_EMAIL, TOTAL, STATUS
FROM ORDERS
ORDER BY CREATED_AT DESC;

-- Detalle de cada pedido
SELECT o.ID AS ORDER_ID, o.CREATED_AT, o.CUSTOMER_NAME,
       i.PRODUCT_NAME, i.UNIT_PRICE, i.QUANTITY, i.SUBTOTAL
FROM ORDERS o
JOIN ORDER_ITEMS i ON i.ORDER_ID = o.ID
ORDER BY o.CREATED_AT DESC, i.ID;

-- Publicaciones del sitio
SELECT ID, TAG, DATE, TITLE, EXCERPT FROM POSTS ORDER BY DATE DESC;

-- Mensajes de contacto
SELECT ID, NAME, EMAIL, MESSAGE, DATE
FROM CONTACT_MESSAGES
ORDER BY DATE DESC;

-- Proveedores y productos asociados
SELECT s.ID, s.NAME AS SUPPLIER, p.ID AS PRODUCT_ID, p.NAME AS PRODUCT
FROM SUPPLIERS s LEFT JOIN PRODUCTS p ON p.SUPPLIER_ID = s.ID
ORDER BY s.NAME, p.NAME;

-- Cupones y límites de uso
SELECT ID, CODE, DISCOUNT_TYPE, DISCOUNT_VALUE, USES_LIMIT, USES_COUNT, EXPIRATION_DATE
FROM COUPONS ORDER BY CODE;

-- Usuarios (no seleccionar PASSWORD salvo que sea estrictamente necesario;
-- contiene hash BCrypt, nunca contraseña en texto plano)
SELECT ID, NAME, EMAIL, ROLE, ACTIVE FROM STORE_USERS;

-- Carritos guardados
SELECT c.CART_KEY, c.UPDATED_AT, i.PRODUCT_ID, i.QUANTITY
FROM SHOPPING_CARTS c
LEFT JOIN SHOPPING_CART_ITEMS i ON i.CART_KEY = c.CART_KEY;
```

## Nota de seguridad

El checkout sigue siendo de demostración: no almacena datos de tarjeta ni procesa pagos reales. No ingreses datos bancarios reales. Las contraseñas de usuario se guardan con BCrypt. No publiques archivos `backend/data/*.mv.db`, `.env.local` ni secretos en repositorios públicos.
