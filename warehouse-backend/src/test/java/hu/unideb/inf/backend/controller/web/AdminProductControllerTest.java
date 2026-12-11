package hu.unideb.inf.backend.controller.web;

import hu.unideb.inf.backend.config.ClockConfig;
import hu.unideb.inf.backend.service.facade.AdminViewFacade;
import hu.unideb.inf.core.dto.ProductRequest;
import hu.unideb.inf.core.dto.ProductResponse;
import hu.unideb.inf.core.enums.ZoneType;
import hu.unideb.inf.core.exception.DuplicateResourceException;
import hu.unideb.inf.core.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(AdminProductController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(ClockConfig.class)
class AdminProductControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AdminViewFacade adminViewFacade;

    private ProductResponse testProduct;

    @BeforeEach
    void setUp() {
        testProduct = new ProductResponse(
                1L,
                "SKU-1092",
                "5901234567890",
                "Fékfolyadék DOT4 500ml",
                "Nagy teljesítményű szintetikus fékfolyadék",
                BigDecimal.valueOf(0.600).setScale(3),
                BigDecimal.valueOf(0.000800).setScale(6),
                true,
                ZoneType.HAZARDOUS,
                10,
                true,
                Instant.now(),
                Instant.now()
        );

        given(adminViewFacade.getCurrentUsername()).willReturn("Adminisztrátor");
        given(adminViewFacade.getCurrentUserRole()).willReturn("Diszpécser");
        given(adminViewFacade.getProducts(any(), any())).willReturn(List.of(testProduct));
        given(adminViewFacade.getProductById(1L)).willReturn(testProduct);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("GET /admin/products should return 200 OK, catalog view and product list")
    void listProducts_shouldReturn200AndListView() throws Exception {
        mockMvc.perform(get("/admin/products"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/products/list"))
                .andExpect(model().attribute("activeMenu", "products"))
                .andExpect(model().attribute("canManageMasterData", true))
                .andExpect(model().attributeExists("products"))
                .andExpect(model().attributeExists("zoneTypes"))
                .andExpect(content().string(containsString("Terméktörzs Katalógus")))
                .andExpect(content().string(containsString("/admin/products/new")))
                .andExpect(content().string(containsString("SKU-1092")))
                .andExpect(content().string(containsString("Fékfolyadék DOT4")))
                .andExpect(content().string(containsString("Normál")))
                .andExpect(content().string(containsString("Hűtött")))
                .andExpect(content().string(containsString("Veszélyes")));
    }

    @Test
    @DisplayName("GET /admin/products without authentication should fail-closed on canManageMasterData")
    void listProducts_withoutAuthentication_shouldFailClosedCanManageMasterData() throws Exception {
        mockMvc.perform(get("/admin/products"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("canManageMasterData", false))
                .andExpect(content().string(not(containsString("/admin/products/new"))));
    }

    @Test
    @DisplayName("GET /admin/products with search query and zoneType should pass filter parameters")
    void listProducts_withFilters_shouldPassParametersToFacade() throws Exception {
        mockMvc.perform(get("/admin/products")
                        .param("query", "DOT4")
                        .param("zoneType", "HAZARDOUS"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/products/list"))
                .andExpect(model().attribute("query", "DOT4"))
                .andExpect(model().attribute("selectedZoneType", ZoneType.HAZARDOUS));

        verify(adminViewFacade).getProducts("DOT4", ZoneType.HAZARDOUS);
    }

    @Test
    @DisplayName("GET /admin/products/new should return 200 OK and empty product form")
    void showCreateForm_shouldReturn200AndFormView() throws Exception {
        mockMvc.perform(get("/admin/products/new"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/products/form"))
                .andExpect(model().attribute("isEdit", false))
                .andExpect(model().attributeExists("productRequest"))
                .andExpect(content().string(containsString("Új Termék Rögzítése")))
                .andExpect(content().string(containsString("alapadatait")))
                .andExpect(content().string(containsString("input-group has-validation")))
                .andExpect(content().string(containsString("Normál")))
                .andExpect(content().string(containsString("Hűtött")))
                .andExpect(content().string(containsString("Veszélyes")));
    }

    @Test
    @DisplayName("POST /admin/products with valid data should save product and redirect to /admin/products (302)")
    void createProduct_withValidData_shouldRedirect() throws Exception {
        mockMvc.perform(post("/admin/products")
                        .param("sku", "SKU-9999")
                        .param("barcode", "5901234567899")
                        .param("name", "Teszt Termék")
                        .param("description", "Teszt leírás")
                        .param("unitWeightKg", "1.500")
                        .param("unitVolumeM3", "0.002000")
                        .param("requiredZoneType", "NORMAL")
                        .param("minStockLevel", "5")
                        .param("requiresExpiry", "true")
                        .param("active", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/products"))
                .andExpect(flash().attributeExists("successMessage"));

        verify(adminViewFacade).createProduct(any(ProductRequest.class));
    }

    @Test
    @DisplayName("POST /admin/products with invalid data should return 200 and show form with errors")
    void createProduct_withInvalidData_shouldReturnFormWithErrors() throws Exception {
        mockMvc.perform(post("/admin/products")
                        .param("sku", "")
                        .param("barcode", "")
                        .param("name", "")
                        .param("unitWeightKg", "-1.0")
                        .param("unitVolumeM3", "-0.5"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/products/form"))
                .andExpect(model().hasErrors());

        verify(adminViewFacade, never()).createProduct(any());
    }

    @Test
    @DisplayName("GET /admin/products/{id}/edit should return 200 OK and prefilled form")
    void showEditForm_shouldReturn200AndPrefilledForm() throws Exception {
        mockMvc.perform(get("/admin/products/1/edit"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/products/form"))
                .andExpect(model().attribute("isEdit", true))
                .andExpect(model().attribute("productId", 1L))
                .andExpect(content().string(containsString("Termék Szerkesztése")))
                .andExpect(content().string(containsString("SKU-1092")));
    }

    @Test
    @DisplayName("POST /admin/products/{id} with valid data should update and redirect to /admin/products (302)")
    void updateProduct_withValidData_shouldRedirect() throws Exception {
        mockMvc.perform(post("/admin/products/1")
                        .param("sku", "SKU-1092")
                        .param("barcode", "5901234567890")
                        .param("name", "Fékfolyadék Módosított")
                        .param("description", "Frissített leírás")
                        .param("unitWeightKg", "0.650")
                        .param("unitVolumeM3", "0.000900")
                        .param("requiresExpiry", "false")
                        .param("requiredZoneType", "HAZARDOUS")
                        .param("minStockLevel", "12")
                        .param("active", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/products"))
                .andExpect(flash().attributeExists("successMessage"));

        verify(adminViewFacade).updateProduct(eq(1L), any(ProductRequest.class));
    }

    @Test
    @DisplayName("POST /admin/products/{id} with invalid data should return 200 and show errors")
    void updateProduct_withInvalidData_shouldReturnFormWithErrors() throws Exception {
        mockMvc.perform(post("/admin/products/1")
                        .param("sku", "")
                        .param("name", ""))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/products/form"))
                .andExpect(model().hasErrors());

        verify(adminViewFacade, never()).updateProduct(any(), any());
    }

    @Test
    @DisplayName("GET /admin/products/{id}/edit when product does not exist should redirect with flash errorMessage")
    void showEditForm_whenNotFound_shouldRedirectWithFlashError() throws Exception {
        ResourceNotFoundException notFound = ResourceNotFoundException.of("Product", 999L);
        given(adminViewFacade.getProductById(999L)).willThrow(notFound);

        mockMvc.perform(get("/admin/products/999/edit"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/products"))
                .andExpect(flash().attribute("errorMessage", notFound.getMessage()));
    }

    @Test
    @DisplayName("POST /admin/products when business exception occurs should return form with errorMessage")
    void createProduct_withBusinessError_shouldReturnFormWithErrorMessage() throws Exception {
        given(adminViewFacade.createProduct(any(ProductRequest.class)))
                .willThrow(new DuplicateResourceException("Product", "sku", "SKU-1092"));

        mockMvc.perform(post("/admin/products")
                        .param("sku", "SKU-1092")
                        .param("barcode", "5901234567890")
                        .param("name", "Duplikált Termék")
                        .param("unitWeightKg", "1.000")
                        .param("unitVolumeM3", "0.001000")
                        .param("requiredZoneType", "NORMAL")
                        .param("minStockLevel", "5")
                        .param("requiresExpiry", "false")
                        .param("active", "true"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/products/form"))
                .andExpect(model().attributeExists("errorMessage"));
    }

    @Test
    @DisplayName("POST /admin/products/{id} when business exception occurs should return form with errorMessage")
    void updateProduct_withBusinessError_shouldReturnFormWithErrorMessage() throws Exception {
        given(adminViewFacade.updateProduct(eq(1L), any(ProductRequest.class)))
                .willThrow(new IllegalArgumentException("Duplikált vonalkód"));

        mockMvc.perform(post("/admin/products/1")
                        .param("sku", "SKU-1092")
                        .param("barcode", "5901234567890")
                        .param("name", "Módosított Termék")
                        .param("unitWeightKg", "1.000")
                        .param("unitVolumeM3", "0.001000")
                        .param("requiredZoneType", "NORMAL")
                        .param("minStockLevel", "5")
                        .param("requiresExpiry", "false")
                        .param("active", "true"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/products/form"))
                .andExpect(model().attribute("errorMessage", "Duplikált vonalkód"))
                .andExpect(content().string(containsString("Duplikált vonalkód")));
    }
}
