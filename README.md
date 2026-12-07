# NovaPay — Billetera Digital

Aplicación web full-stack de billetera digital en **soles peruanos (`S/` — PEN)** con diseño fintech oscuro, seguridad bancaria basada en JWT y control estricto de concurrencia e idempotencia para operaciones financieras.

---

## Arquitectura y Stack Tecnológico

| Capa | Tecnologías |
| :--- | :--- |
| **Backend** | Java 21 · Spring Boot 4.2.0 · Spring Web · Spring Data JPA · Spring Security · Bean Validation · Lombok · JJWT 0.12.6 · Maven Wrapper (`./mvnw`) |
| **Frontend** | Angular 22 · TypeScript 6 · Standalone Components · Signals · Reactive Forms · `qrcode` · Canvas 2D (exportación de comprobantes PNG) |
| **Base de datos** | PostgreSQL 18 (Docker Compose) |

### Estructura del proyecto

```text
billetera-digital/
├── docker-compose.yml        # Contenedor PostgreSQL 18 (puerto local 5433 -> 5432)
├── backend/                  # API REST en Spring Boot 4.2 + Java 21
│   └── src/main/java/com/billetera/backend/
│       ├── controllers/      # AuthController, WalletController, SecurityController, HealthController, GlobalExceptionHandler
│       ├── services/         # AuthService, WalletService, PinSecurityService
│       ├── repositories/     # UserRepository, WalletRepository (PESSIMISTIC_WRITE), TransactionRepository
│       ├── models/           # User, Wallet, Transaction, TransactionType, TransactionStatus
│       ├── dtos/             # Requests/Responses validados con Jakarta Validation
│       └── security/         # SecurityConfig, JwtService, JwtAuthenticationFilter, AuthenticatedUser
└── frontend/                 # SPA en Angular 22
    └── src/app/
        ├── core/             # AuthService, WalletService, authInterceptor, authGuard, models, receipt-exporter
        └── features/
            ├── auth/         # Login y Registro con validaciones visuales
            └── dashboard/    # Dashboard principal, Recargas, Transferencias, Mi QR, Seguridad e Historial
```

---

## Funcionalidades Principales

- **Autenticación y creación automática de billetera**: registro con nombre completo, correo, celular único de 9 dígitos, contraseña y PIN transaccional de 4 dígitos. Genera automáticamente una `Wallet` con número de cuenta único de 10 dígitos y saldo `S/ 0.00`.
- **Dashboard fintech (modo oscuro)**: saludo personalizado, número de cuenta copiable, tarjeta de **Saldo Disponible (`S/`)** con botón de ojito para ocultar/mostrar, y tres acciones rápidas: **Recargar**, **Transferir** y **Mi QR**.
- **Contactos frecuentes**: muestra los últimos 5 destinatarios únicos de transferencias exitosas como chips rápidos en el Paso 1 del modal de transferencia.
- **Transferencias en 2 pasos + Comprobante**:
  1. Búsqueda del destinatario por celular (9 dígitos) o número de cuenta (10 dígitos) con verificación de nombre completo.
  2. Ingreso de monto (límite máximo `S/ 2,000.00` por operación), concepto opcional y validación del PIN transaccional de 4 dígitos.
  3. **Comprobante de Operación** con código único (`NP-YYYYMMDD-XXXXXX`), fecha y hora, y botón **Descargar imagen** en formato PNG.
- **Mi QR**: genera un código QR escaneable con los datos de cuenta y celular, con descarga en PNG.
- **Historial de movimientos**: ordenado del más reciente al más antiguo, con filtros (*Todos*, *Ingresos*, *Envíos*), buscador en tiempo real por nombre, concepto o código, montos diferenciados (`+ S/` verde, `- S/` rojo) y modal de detalle descargable en PNG.
- **Configuración y Seguridad**: cambio de PIN transaccional (validando el PIN anterior) e interruptor para **congelar envíos salientes** sin afectar ingresos ni recargas.

---

## Seguridad e Integridad Financiera

- **JWT Stateless + Spring Security**: cada solicitud privada en Angular adjunta `Authorization: Bearer <token>` mediante `authInterceptor`, y las rutas privadas están protegidas por `authGuard`. CORS configurado para `http://localhost:4200`.
- **Encriptación BCrypt**: tanto la contraseña de acceso como el PIN transaccional de 4 dígitos se almacenan con `BCryptPasswordEncoder`.
- **Bloqueo temporal por intentos fallidos de PIN**: tras **3 intentos fallidos consecutivos**, las operaciones con PIN quedan bloqueadas durante **15 minutos** (persistido con `Propagation.REQUIRES_NEW` para evitar pérdida del conteo ante rollbacks), informando el tiempo restante exacto.
- **Precisión monetaria**: todos los montos y saldos utilizan `BigDecimal` con escala de 2 decimales (`precision = 19, scale = 2`).
- **Control de concurrencia (`@Transactional` + `PESSIMISTIC_WRITE`)**: las transferencias adquieren bloqueos pesimistas sobre ambas billeteras en **orden determinista por UUID** para prevenir condiciones de carrera y deadlocks.
- **Idempotencia**: cada recarga y transferencia incluye un `idempotencyKey` (UUID) único en la tabla `transactions`, evitando cobros duplicados ante reintentos de red o doble clic.

---

## Endpoints Principales de la API

| Método | Ruta | Descripción |
| :--- | :--- | :--- |
| `GET` | `/api/health` | Estado de salud del servicio (`{"status": "OK"}`) |
| `POST` | `/api/auth/register` | Registro de usuario + creación automática de `Wallet` |
| `POST` | `/api/auth/login` | Inicio de sesión con correo o celular y generación de JWT |
| `GET` | `/api/wallets/me` | Resumen de billetera, saldo y estado de seguridad |
| `GET` | `/api/wallets/lookup/{identifier}` | Búsqueda de destinatario por celular o número de cuenta |
| `GET` | `/api/wallets/recent-contacts` | Últimos 5 contactos frecuentes de envíos exitosos |
| `POST` | `/api/wallets/deposit` | Recarga de saldo en soles |
| `POST` | `/api/wallets/transfer` | Transferencia atómica con PIN, bloqueo pesimista e idempotencia |
| `GET` | `/api/wallets/transactions?filter=ALL\|INCOME\|EXPENSE` | Historial de movimientos filtrado |
| `GET` | `/api/security/settings` | Estado de congelamiento de envíos y bloqueo de PIN |
| `PUT` | `/api/security/pin` | Cambio de PIN transaccional |
| `PATCH` | `/api/security/freeze-transfers` | Activar o desactivar congelamiento de envíos salientes |

---

## Cómo Ejecutar el Proyecto Localmente

### Requisitos previos
- **Docker** y **Docker Compose**
- **Java 21** (OpenJDK 21)
- **Node.js 20+** y **npm**

### 1. Levantar la base de datos PostgreSQL 18

```bash
docker compose up -d
```

Esto inicia `billetera_postgres` en el puerto local `5433` (`billetera_db`, usuario `postgres`, contraseña `password123`).

### 2. Ejecutar el Backend (Spring Boot)

```bash
cd backend
./mvnw spring-boot:run
```

> Si en macOS tienes varias versiones de Java instaladas, especifica `JAVA_HOME` apuntando a JDK 21 antes de ejecutar `./mvnw`.

El backend quedará disponible en `http://localhost:8080`.

### 3. Ejecutar el Frontend (Angular)

```bash
cd frontend
npm install
npm start
```

La aplicación web quedará disponible en `http://localhost:4200`.

### 4. Comandos de verificación (Build)

```bash
# Compilar backend
cd backend && ./mvnw clean compile

# Compilar frontend para producción
cd frontend && npm run build
```
