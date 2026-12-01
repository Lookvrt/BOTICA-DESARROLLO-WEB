# 💊 Botica Ahorro y Salud - Sistema de Inventario y Ventas

Sistema web para el control de inventarios, la trazabilidad de lotes, las compras a proveedores y la gestión de ventas de la botica **Ahorro y Salud**. Es un monolito Spring MVC con vistas Thymeleaf.

---

## 🌟 Características Destacadas

* **📊 Dashboard:** indicadores del negocio y gráficos de ventas (hoy, semana y mes).
* **🧾 Punto de Venta:** registro rápido de ventas con boleta o factura y múltiples métodos de pago (Efectivo, Tarjeta, Transferencia, Yape, Plin y Otro).
* **🗂️ Ventas y Clientes:** historial de ventas con búsqueda por cliente o RUC, filtro por fechas, orden por fecha y anulación; gestión de clientes con RUC validado.
* **📦 Inventario y Control por Lotes:** existencias por producto con estado de stock (agotado, crítico o normal) y productos por vencer. Los lotes con stock 0 se ocultan y los vencidos se dan de baja con stock en 0.
* **🛒 Compras y Proveedores:** las compras son la única vía para ingresar lotes. Incluyen compras sugeridas a partir de las alertas.
* **🚨 Alertas de Stock:** productos con stock vendible por debajo del mínimo, con búsqueda, paginación y exportación a Excel o PDF (nivel y columnas personalizables).
* **📈 Reportes:** ventas por período, con exportación a Excel, PDF y CSV.
* **👥 Usuarios y Roles:** Administrador, Vendedor y Almacenero, con pantalla de inicio y permisos propios.
* **🔐 Seguridad:** inicio de sesión con usuario y clave, recordarme, doble verificación (2FA) por código OTP enviado al correo, acceso con Google (OAuth2), bloqueo temporal por intentos fallidos y recuperación de clave.

Todos los listados grandes (Inventario, Alertas, Proveedores, Usuarios, Clientes, Ventas y Compras) se paginan de a 10 filas. Las fechas del sistema usan la zona horaria de Lima (`America/Lima`).

---

## 👥 Roles y Accesos

| Rol | Pantalla de inicio | Módulos |
|---|---|---|
| **Administrador** | `/dashboard` | Todos, incluidos Dashboard, Reportes y Usuarios (exclusivos de este rol) |
| **Vendedor** | `/punto-de-venta` | Punto de Venta, Ventas y Clientes |
| **Almacenero** | `/compras` | Compras, Inventario, Proveedores y Alertas |

---

## 🛠️ Tech Stack

* **Backend:** Java 21, Spring Boot 4.1 (Spring Framework 7), Spring MVC, Spring Data JPA, Spring Security (login, 2FA OTP y OAuth2 con Google), Bean Validation, Lombok
* **Frontend:** Thymeleaf, Bootstrap 5.3, JavaScript
* **Base de Datos:** MySQL (Aiven en producción)
* **Reportes:** Apache POI (Excel), OpenPDF (PDF) y Apache Commons CSV
* **Correo:** Spring Mail (Mailtrap para el envío del OTP)
* **Construcción:** Maven

---

## 📁 Estructura del Proyecto

```text
src/main/
├── java/com/example/boticadesarrolloweb/
│   ├── controller/     # Controladores Spring MVC y endpoints HTTP
│   ├── entity/         # Entidades JPA (@Entity) mapeadas a la base de datos
│   ├── enums/          # Enumeraciones del sistema (Rol, MetodoPago, estados, motivos de baja)
│   ├── exception/      # Excepciones de negocio y manejador global (@ControllerAdvice)
│   ├── model/          # DTOs y modelos de formulario con validaciones (@NotBlank, @NotNull)
│   ├── repository/     # Interfaces de acceso a datos (Spring Data JPA)
│   ├── security/       # Configuración de seguridad, login, OTP, OAuth2 y bloqueo de cuentas
│   ├── service/        # Lógica de negocio del sistema
│   ├── util/           # Utilidades (FechaBotica, Paginacion, Busqueda)
│   └── validation/     # Validaciones propias (RUC)
│
└── resources/
    ├── static/         # Recursos estáticos (css, images, js)
    └── templates/      # Vistas HTML y componentes reutilizables (fragment/)
```

---

## ⚙️ Configuración

La configuración está en `src/main/resources/application.properties` y se puede cambiar con variables de entorno:

| Variable | Para qué sirve |
|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | Conexión a MySQL (por defecto, la base en Aiven; la contraseña no tiene valor por defecto) |
| `DDL_AUTO` | Modo de Hibernate. Por defecto `validate`; en local suele usarse `update` |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD` | Envío del OTP por correo (Mailtrap) |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | Acceso con Google (OAuth2) |
| `THYMELEAF_CACHE` | Caché de plantillas (`false` en desarrollo) |
| `PORT` | Puerto del servidor (por defecto 8080) |

Propiedades de seguridad:

* `app.security.2fa.enabled`: activa la doble verificación por OTP. **Por defecto está en `false`**, así que el inicio de sesión no pide código hasta que se active.
* `app.security.otp.log-codigo`: imprime el OTP en el log. Solo para desarrollo.
* `app.security.remember-me-key`: clave del «recordarme». Si no se define, se genera una al arrancar y esas sesiones se pierden al reiniciar.
* `app.seed.enabled`: crea datos iniciales (administrador, categorías, proveedores y productos). Solo para desarrollo local; en producción no se define.

---

## 🚀 Despliegue en Render (Producción en la Nube)

1. En tu dashboard de [Render.com](https://render.com), presiona **New + → Web Service**.
2. Conecta el repositorio: `Lookvrt/BOTICA-DESARROLLO-WEB` (o tu fork).
3. Render detectará automáticamente el **Dockerfile**. La imagen se compila con Maven y corre con la zona horaria `America/Lima`.
4. En **Environment Variables**, añade como mínimo:
   * `DB_PASSWORD` = `<tu_contraseña_aiven>`
   * `MAIL_PASSWORD` = `<tu_contraseña_mailtrap>`
   * `GOOGLE_CLIENT_SECRET` = `<tu_secreto_de_google>` (y `GOOGLE_CLIENT_ID`, si usas otra aplicación de Google)
5. Presiona **Deploy Web Service**. Render generará tu URL HTTPS pública automáticamente.

En producción el esquema solo se valida (`DDL_AUTO=validate`): las tablas deben existir en la base de datos.

---

## 💻 Ejecución Local (Para el Equipo)

### Requisitos Previos
* **JDK 21** o superior.
* Conexión a Internet si usas la base de datos de Aiven, o un MySQL propio (configura `DB_URL`, `DB_USERNAME` y `DB_PASSWORD`).

### Instrucciones de Ejecución

1. **Clonar el repositorio:**
   ```bash
   git clone git@github.com:Lookvrt/BOTICA-DESARROLLO-WEB.git
   cd BOTICA-DESARROLLO-WEB
   ```

2. **Configurar credenciales locales:**
   Crea el archivo `src/main/resources/application-local.properties` (no se sube al repositorio) con las contraseñas del equipo y las opciones de desarrollo:
   ```properties
   spring.datasource.password=<contraseña_de_la_base>
   spring.mail.password=<contraseña_mailtrap>
   spring.jpa.hibernate.ddl-auto=update
   spring.thymeleaf.cache=false
   app.seed.enabled=true
   app.security.otp.log-codigo=true
   ```

3. **Ejecutar el proyecto:**
   ```bash
   ./mvnw spring-boot:run
   ```
   *(En Windows: `.\mvnw.cmd spring-boot:run`)*

4. **Acceso Web:**
   * URL: `http://localhost:8080`
   * Con `app.seed.enabled=true` se crea un administrador de desarrollo: usuario `jadmin`, contraseña `jadmin12345`. No uses estas credenciales en producción.
   * Código OTP 2FA: solo se pide si activas `app.security.2fa.enabled=true`. El código llega a tu bandeja de Mailtrap y, con `app.security.otp.log-codigo=true`, también aparece en los logs de la terminal.