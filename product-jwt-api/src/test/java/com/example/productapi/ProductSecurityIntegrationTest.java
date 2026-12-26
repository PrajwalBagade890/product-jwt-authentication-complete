package com.example.productapi;

import com.example.productapi.product.ProductRepository;
import com.example.productapi.security.JwtService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ProductSecurityIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired ProductRepository repository;

    private static final String PRODUCT = """
            {"name":"Keyboard","description":"Mechanical keyboard","price":1499.00,"quantity":10}
            """;

    @BeforeEach
    void cleanDatabase() { repository.deleteAll(); }

    private String login(String username, String password) throws Exception {
        String result = mvc.perform(post("/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("username", username, "password", password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(3600))
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + objectMapper.readTree(result).get("token").asText();
    }

    @Test
    void noTokenReturns401() throws Exception {
        mvc.perform(get("/api/products")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON).content(PRODUCT))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/products/1")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/products/1").contentType(MediaType.APPLICATION_JSON).content(PRODUCT))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/products/1")).andExpect(status().isUnauthorized());
    }

    @Test
    void invalidTokenReturns401() throws Exception {
        mvc.perform(get("/api/products").header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tamperedTokenReturns401() throws Exception {
        String bearer = login("admin", "admin123");
        int start = bearer.lastIndexOf('.') + 1;
        String tampered = bearer.substring(0, start) +
                (bearer.charAt(start) == 'A' ? 'B' : 'A') + bearer.substring(start + 1);
        mvc.perform(get("/api/products").header("Authorization", tampered))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void wrongCredentialsReturn401() throws Exception {
        mvc.perform(post("/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void readerCanReadButCannotWrite() throws Exception {
        String bearer = login("reader", "reader123");
        mvc.perform(get("/api/products").header("Authorization", bearer)).andExpect(status().isOk());
        mvc.perform(post("/api/products").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(PRODUCT))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/products/1").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(PRODUCT))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/products/1").header("Authorization", bearer))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanPerformCompleteCrud() throws Exception {
        String bearer = login("admin", "admin123");
        String created = mvc.perform(post("/api/products").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(PRODUCT))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.name").value("Keyboard"))
                .andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(created).get("id").asLong();

        mvc.perform(get("/api/products").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].name").value("Keyboard"));
        mvc.perform(get("/api/products/{id}", id).header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        mvc.perform(put("/api/products/{id}", id).header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(PRODUCT.replace("Keyboard", "Mouse")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Mouse"));
        mvc.perform(delete("/api/products/{id}", id).header("Authorization", bearer))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/products/{id}", id).header("Authorization", bearer))
                .andExpect(status().isNotFound());
    }

    @Test
    void invalidProductIsRejected() throws Exception {
        mvc.perform(post("/api/products").header("Authorization", login("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"price\":-1,\"quantity\":-2}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields.name").exists());
    }

    @Test
    void expiredJwtRejectedByJwtService() {
        var key = io.jsonwebtoken.Jwts.SIG.HS256.key().build();
        String secret = io.jsonwebtoken.io.Encoders.BASE64.encode(key.getEncoded());
        JwtService shortLived = new JwtService(secret, 3600000);
        String token = io.jsonwebtoken.Jwts.builder().subject("admin").issuer("product-jwt-api")
                .expiration(new java.util.Date(System.currentTimeMillis() - 60000))
                .signWith(key, io.jsonwebtoken.Jwts.SIG.HS256).compact();
        org.junit.jupiter.api.Assertions.assertThrows(io.jsonwebtoken.ExpiredJwtException.class,
                () -> shortLived.validateAndGetUsername(token));
    }
}
