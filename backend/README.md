# NexoStore API — Spring Boot / Maven

Requisitos: JDK 17 y Maven 3.9+.

Desde esta carpeta:

```bash
mvn spring-boot:run
```

En IntelliJ IDEA: abre `backend/pom.xml` como proyecto Maven y ejecuta `spring-boot:run`.

- Health: `http://localhost:8080/api/health`
- Catálogo público: `http://localhost:8080/api/catalog`
- Swagger: `http://localhost:8080/swagger-ui/index.html`
- H2 Console local: `http://localhost:8080/h2-console`
- JDBC: `jdbc:h2:file:./data/nexostore`, usuario `sa`, contraseña vacía solo para desarrollo local.

La consola H2 está habilitada para desarrollo local y `web-allow-others=false`. Desactívala al desplegar en un servidor público.

## Persistencia

Los datos operativos se guardan en tablas SQL: `STORE_USERS`, `PRODUCTS`, `CATEGORIES`, `POSTS`, `ORDERS`, `ORDER_ITEMS`, `CONTACT_MESSAGES`, `SHOPPING_CARTS`, `SHOPPING_CART_ITEMS`, `SUPPLIERS` y `COUPONS`.

Al primer arranque de esta versión, el backend migra el snapshot JSON antiguo a las tablas. Mantén `backend/data/nexostore.mv.db` al actualizar para conservar y migrar tus datos. Tras una migración correcta, la fila legacy de `STORE_SNAPSHOT` se elimina; la tabla puede seguir existiendo, pero ya no es el almacenamiento activo.

Consultas SQL de ejemplo y descripción del esquema: `../DATABASE_STORAGE_REVIEW.md`.

## Configuración y seguridad

JWT se entrega mediante cookie HttpOnly. Configura `JWT_SECRET`, `COOKIE_SECURE` y `FRONTEND_ORIGIN` al desplegar. No publiques `.env.local`, archivos H2 ni credenciales demo.

Cuentas demo locales (solo para desarrollo): `admin@nexostore.cl` / `Admin123!` y `cliente@nexostore.cl` / `Cliente123!`.
