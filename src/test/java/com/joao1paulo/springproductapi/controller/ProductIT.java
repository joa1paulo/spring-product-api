package com.joao1paulo.springproductapi.controller;

import com.joao1paulo.springproductapi.model.Product;
import com.joao1paulo.springproductapi.model.Role;
import com.joao1paulo.springproductapi.model.User;
import com.joao1paulo.springproductapi.repository.ProductRepository;
import com.joao1paulo.springproductapi.repository.UserRepository;
import com.joao1paulo.springproductapi.service.TokenService;
import com.joao1paulo.springproductapi.support.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class ProductIT extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private JsonMapper jsonMapper;

    private String userToken;
    private String adminToken;

    @BeforeEach
    void setUp() {
        productRepository.deleteAll();
        userRepository.deleteAll();

        User regularUser = userRepository.save(new User(
                "Regular User", "user@example.com", passwordEncoder.encode("secret123"), Role.USER
        ));
        User adminUser = userRepository.save(new User(
                "Admin User", "admin@example.com", passwordEncoder.encode("secret123"), Role.ADMIN
        ));

        this.userToken = "Bearer " + tokenService.generateToken(regularUser);
        this.adminToken = "Bearer " + tokenService.generateToken(adminUser);
    }

    @Test
    void shouldCreateReadPutAndPatchProductWithExactBigDecimalPrecision() throws Exception {
        String createResponse = mockMvc.perform(post("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "USB-C Cable",
                                  "description": "2m braided",
                                  "price": 19.99
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().exists(HttpHeaders.LOCATION))
                .andExpect(jsonPath("$.name").value("USB-C Cable"))
                .andExpect(jsonPath("$.price").value(19.99))
                .andReturn()
                .getResponse()
                .getContentAsString();

        Long id = jsonMapper.readTree(createResponse).get("id").asLong();

        mockMvc.perform(get("/api/products/{id}", id)
                        .header(HttpHeaders.AUTHORIZATION, userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("2m braided"));

        mockMvc.perform(put("/api/products/{id}", id)
                        .header(HttpHeaders.AUTHORIZATION, userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "USB-C Pro Cable",
                                  "description": "3m braided",
                                  "price": 24.55
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("USB-C Pro Cable"))
                .andExpect(jsonPath("$.price").value(24.55));

        mockMvc.perform(patch("/api/products/{id}", id)
                        .header(HttpHeaders.AUTHORIZATION, userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "price": 29.95
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("USB-C Pro Cable"))
                .andExpect(jsonPath("$.description").value("3m braided"))
                .andExpect(jsonPath("$.price").value(29.95));

        Product persisted = productRepository.findById(id).orElseThrow();
        assertThat(persisted.getPrice()).isEqualByComparingTo(new BigDecimal("29.95"));
    }

    @Test
    void shouldPaginateSortAndFilterProductsByName() throws Exception {
        productRepository.saveAll(List.of(
                new Product("Mechanical Keyboard", "TKL", new BigDecimal("299.90")),
                new Product("Wireless Mouse", "Silent", new BigDecimal("99.50")),
                new Product("4K Monitor", "27 inch", new BigDecimal("1899.00")),
                new Product("Compact Keyboard", "60%", new BigDecimal("199.90")),
                new Product("Headset", "USB", new BigDecimal("249.00"))
        ));

        mockMvc.perform(get("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, userToken)
                        .param("page", "0")
                        .param("size", "2")
                        .param("sort", "price,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].name").value("Wireless Mouse"))
                .andExpect(jsonPath("$.content[1].name").value("Compact Keyboard"))
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.totalPages").value(3))
                .andExpect(jsonPath("$.first").value(true))
                .andExpect(jsonPath("$.last").value(false));

        mockMvc.perform(get("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, userToken)
                        .param("name", "keyboard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void shouldRejectInvalidPayloadsWith400AndUnknownIdWith404() throws Exception {
        mockMvc.perform(post("/api/products")
                        .header(HttpHeaders.AUTHORIZATION, userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "",
                                  "price": 10.999
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.name").exists())
                .andExpect(jsonPath("$.fieldErrors.price").exists());

        mockMvc.perform(get("/api/products/999999")
                        .header(HttpHeaders.AUTHORIZATION, userToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void shouldForbidDeleteForUserAndAllowDeleteForAdmin() throws Exception {
        Product saved = productRepository.save(new Product("Webcam", "1080p", new BigDecimal("150.00")));

        mockMvc.perform(delete("/api/products/{id}", saved.getId())
                        .header(HttpHeaders.AUTHORIZATION, userToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value("Insufficient permissions for this action"));

        assertThat(productRepository.existsById(saved.getId())).isTrue();

        mockMvc.perform(delete("/api/products/{id}", saved.getId())
                        .header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isNoContent());

        assertThat(productRepository.existsById(saved.getId())).isFalse();
    }
}