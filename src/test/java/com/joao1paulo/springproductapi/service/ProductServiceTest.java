package com.joao1paulo.springproductapi.service;

import com.joao1paulo.springproductapi.dto.product.ProductPatchRequest;
import com.joao1paulo.springproductapi.dto.product.ProductRequest;
import com.joao1paulo.springproductapi.dto.product.ProductResponse;
import com.joao1paulo.springproductapi.exception.ResourceNotFoundException;
import com.joao1paulo.springproductapi.model.Product;
import com.joao1paulo.springproductapi.repository.ProductRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @Mock
    private ProductRepository productRepository;

    @InjectMocks
    private ProductService productService;

    @Test
    void shouldCreateProductWithNormalizedPriceScale() {
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> {
            Product p = invocation.getArgument(0);
            p.setId(1L);
            return p;
        });

        ProductResponse created = productService.create(
                new ProductRequest("  Mechanical Keyboard  ", "  RGB  ", new BigDecimal("199.9"))
        );

        assertThat(created.id()).isEqualTo(1L);
        assertThat(created.name()).isEqualTo("Mechanical Keyboard");
        assertThat(created.description()).isEqualTo("RGB");
        assertThat(created.price()).isEqualByComparingTo(new BigDecimal("199.90"));
    }

    @Test
    void shouldPatchOnlyProvidedFields() {
        Product existing = new Product("Mouse", "Wireless mouse", new BigDecimal("89.90"));
        existing.setId(10L);
        when(productRepository.findById(10L)).thenReturn(Optional.of(existing));
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ProductResponse patched = productService.patch(
                10L,
                new ProductPatchRequest(null, null, new BigDecimal("79.50"))
        );

        assertThat(patched.name()).isEqualTo("Mouse");
        assertThat(patched.description()).isEqualTo("Wireless mouse");
        assertThat(patched.price()).isEqualByComparingTo(new BigDecimal("79.50"));
    }

    @Test
    void shouldUpdateAllFieldsOnPut() {
        Product existing = new Product("Old", "Old desc", new BigDecimal("10.00"));
        existing.setId(5L);
        when(productRepository.findById(5L)).thenReturn(Optional.of(existing));
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ProductResponse updated = productService.update(
                5L,
                new ProductRequest("New Name", "New desc", new BigDecimal("25.55"))
        );

        assertThat(updated.name()).isEqualTo("New Name");
        assertThat(updated.description()).isEqualTo("New desc");
        assertThat(updated.price()).isEqualByComparingTo(new BigDecimal("25.55"));
    }

    @Test
    void shouldThrowNotFoundWhenProductDoesNotExist() {
        when(productRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.findById(99L))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> productService.delete(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void shouldDeleteExistingProduct() {
        Product existing = new Product("Desk", null, new BigDecimal("350.00"));
        existing.setId(3L);
        when(productRepository.findById(3L)).thenReturn(Optional.of(existing));

        productService.delete(3L);

        verify(productRepository).delete(existing);
    }
}