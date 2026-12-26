# Product CRUD API — JWT Stateless Authentication

A complete standalone Spring Boot implementation of the Product CRUD API secured with signed JWT bearer tokens.

## Requirements
- Java JDK 17 or later (Java 21 works)
- Apache Maven 3.9+, or IntelliJ IDEA with Maven
- Postman (optional)

The project uses Spring Boot 3.4.5, Spring Security, JJWT 0.12.6, Spring Data JPA, validation and H2. No MySQL setup is necessary. The local database is automatically created in `data/`.

## Run locally
1. Extract the ZIP and open the `product-jwt-api` folder in IntelliJ.
2. Open the `pom.xml` as a Maven project and let dependencies download.
3. From the project folder terminal:

```powershell
mvn clean test
mvn spring-boot:run
```

Alternatively, run `ProductApiApplication.java` through IntelliJ. The application listens on http://localhost:8080.

## Demo users (local testing only)

| Username | Password | Role |
|---|---|---|
| admin | admin123 | ADMIN (all CRUD operations) |
| reader | reader123 | USER (read only) |

Passwords are BCrypt-encoded in memory at startup. These are sample accounts, not production credentials.

## API endpoints

| Method | Endpoint | Access | Success |
|---|---|---|---|
| POST | /login | Public | 200 |
| GET | /api/products | ADMIN, USER | 200 |
| GET | /api/products/{id} | ADMIN, USER | 200 |
| POST | /api/products | ADMIN | 201 |
| PUT | /api/products/{id} | ADMIN | 200 |
| DELETE | /api/products/{id} | ADMIN | 204 |

### Step 1: Generate JWT
POST http://localhost:8080/login with Content-Type: application/json:

```json
{"username":"admin","password":"admin123"}
```

Expected response (token value will be different):
```json
{"token":"<signed JWT>","tokenType":"Bearer","expiresIn":3600}
```

### Step 2: Call products without a token
GET http://localhost:8080/api/products, with no Authorization header.
Expected HTTP 401 Unauthorized.

### Step 3: Create a product using the token
POST http://localhost:8080/api/products

Headers: Content-Type: application/json and Authorization: Bearer YOUR_TOKEN

```json
{"name":"Keyboard","description":"Mechanical keyboard","price":1499.00,"quantity":10}
```

Expected HTTP 201 and product response containing its generated ID.

### Step 4: Complete CRUD
Use the returned ID for GET, PUT, and DELETE. Include the same Authorization header in each call. For PUT, supply all product fields. After deletion, GET by that ID returns 404.

### Step 5: Verify access control
- Valid admin token: read and write succeed.
- No token / malformed token / expired token: 401.
- Incorrect login password: 401.
- Valid reader token: GET succeeds; POST, PUT, DELETE return 403.
- Invalid product payload: 400.

## Postman
Import `Product_JWT_API.postman_collection.json`. Run the collection in order. It stores the admin/reader tokens and created product ID as collection variables, and includes status assertions. No real credentials are needed.

## JWT request flow
Client -> POST /login -> AuthenticationManager -> BCrypt password check -> signed JWT
Client -> Authorization: Bearer JWT -> JwtAuthenticationFilter -> signature, issuer and expiry validation -> user authorities -> SecurityContext -> @PreAuthorize -> controller

The filter extends OncePerRequestFilter and runs before UsernamePasswordAuthenticationFilter. SessionCreationPolicy.STATELESS prevents server-side HTTP login sessions. CSRF is disabled because the API does not use cookie-based authentication. Method security is enabled using @EnableMethodSecurity.

## Configuration and production considerations
- By default, a cryptographically generated HS256 signing key is created at startup. Restarting the application invalidates previously issued tokens unless a fixed key is configured.
- To retain tokens across restarts, set JWT_SECRET to a securely generated Base64-encoded 32-byte random key. Never commit it. In PowerShell:
```powershell
$bytes = New-Object byte[] 32
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($bytes)
$env:JWT_SECRET = [Convert]::ToBase64String($bytes)
$rng.Dispose()
```
- Replace local credentials through DEMO_USERNAME, DEMO_PASSWORD, READER_USERNAME and READER_PASSWORD environment variables before non-local use.
- Use HTTPS, secret management, persistent user storage and appropriate rate limiting for deployment. This project is a learning/demo API, not a fully production-hardened identity system.

## Automated tests
Run `mvn clean test`. Integration tests cover login, rejected credentials, missing/invalid/tampered JWT, admin CRUD, read-only authorization, validation and expiry.

## Build JAR
```powershell
mvn clean package
java -jar target/product-jwt-api-1.0.0.jar
```
