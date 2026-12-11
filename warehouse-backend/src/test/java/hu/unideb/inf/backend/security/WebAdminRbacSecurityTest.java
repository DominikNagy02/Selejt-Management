package hu.unideb.inf.backend.security;

import hu.unideb.inf.backend.config.ClockConfig;
import hu.unideb.inf.backend.config.SecurityConfig;
import hu.unideb.inf.backend.controller.web.AdminProductController;
import hu.unideb.inf.backend.controller.web.AdminWarehouseController;
import hu.unideb.inf.backend.service.facade.AdminViewFacade;
import hu.unideb.inf.backend.service.facade.dto.ShelfViewDto;
import hu.unideb.inf.backend.service.facade.dto.WarehouseHierarchyDto;
import hu.unideb.inf.backend.service.facade.dto.ZoneHierarchyDto;
import hu.unideb.inf.core.dto.ProductRequest;
import hu.unideb.inf.core.dto.ProductResponse;
import hu.unideb.inf.core.dto.ShelfResponse;
import hu.unideb.inf.core.dto.WarehouseRequest;
import hu.unideb.inf.core.dto.WarehouseResponse;
import hu.unideb.inf.core.dto.ZoneResponse;
import hu.unideb.inf.core.enums.StorageType;
import hu.unideb.inf.core.enums.ZoneType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {AdminProductController.class, AdminWarehouseController.class})
@Import({SecurityConfig.class, ClockConfig.class})
@ActiveProfiles("test")
class WebAdminRbacSecurityTest {

    private static final Instant NOW = Instant.parse("2026-10-20T14:30:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AdminViewFacade adminViewFacade;

    private ProductResponse testProduct;
    private WarehouseResponse testWarehouse;
    private ZoneResponse testZone;
    private ShelfResponse testShelf;

    @BeforeEach
    void setUp() {
        testProduct = new ProductResponse(
                1L,
                "SKU-1092",
                "5901234567890",
                "Fékfolyadék DOT4 500ml",
                "Szintetikus fékfolyadék",
                new BigDecimal("0.600"),
                new BigDecimal("0.000800"),
                true,
                ZoneType.HAZARDOUS,
                10,
                true,
                NOW,
                NOW
        );
        testWarehouse = new WarehouseResponse(
                1L, "WH-DEB-01", "Debrecen Központi Raktár", "4030 Debrecen, Logisztikai park 12.", true, NOW, NOW
        );
        testZone = new ZoneResponse(1L, 1L, "Z-NORM-A", "A-Zóna", ZoneType.NORMAL, true, NOW, NOW);
        testShelf = new ShelfResponse(
                1L, 1L, "Z-NORM-A", "A-01-1", StorageType.RACK, 4,
                new BigDecimal("1000.000"), new BigDecimal("3.000000"),
                new BigDecimal("450.000"), new BigDecimal("1.200000"),
                true, NOW, NOW
        );
        WarehouseHierarchyDto hierarchy = new WarehouseHierarchyDto(
                testWarehouse,
                List.of(new ZoneHierarchyDto(testZone, List.of(ShelfViewDto.from(testShelf))))
        );

        given(adminViewFacade.getCurrentUsername()).willReturn("Teszt Felhasználó");
        given(adminViewFacade.getCurrentUserRole()).willReturn("Diszpécser");
        given(adminViewFacade.getProducts(any(), any())).willReturn(List.of(testProduct));
        given(adminViewFacade.getProductById(1L)).willReturn(testProduct);
        given(adminViewFacade.createProduct(any(ProductRequest.class))).willReturn(testProduct);
        given(adminViewFacade.getWarehouseHierarchy()).willReturn(List.of(hierarchy));
        given(adminViewFacade.getWarehouses()).willReturn(List.of(testWarehouse));
        given(adminViewFacade.getWarehouseById(1L)).willReturn(testWarehouse);
        given(adminViewFacade.createWarehouse(any(WarehouseRequest.class))).willReturn(testWarehouse);
        given(adminViewFacade.getZones()).willReturn(List.of(testZone));
        given(adminViewFacade.getZoneById(1L)).willReturn(testZone);
        given(adminViewFacade.getShelfById(1L)).willReturn(testShelf);
        given(adminViewFacade.toggleShelfActive(1L)).willReturn(testShelf);
    }

    @Test
    @WithMockUser(username = "dispatcher", roles = "DISPATCHER")
    @DisplayName("DISPATCHER should see read-only product catalog and warehouse hierarchy without write controls")
    void dispatcherCanReadMasterDataViewsWithoutWriteControls() throws Exception {
        mockMvc.perform(get("/admin/products"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("canManageMasterData", false))
                .andExpect(content().string(containsString("SKU-1092")))
                .andExpect(content().string(not(containsString("/admin/products/new"))))
                .andExpect(content().string(not(containsString("/admin/products/1/edit"))))
                .andExpect(content().string(not(containsString("Új Termék"))));

        mockMvc.perform(get("/admin/warehouses"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("canManageMasterData", false))
                .andExpect(content().string(containsString("WH-DEB-01")))
                .andExpect(content().string(containsString("A-01-1")))
                .andExpect(content().string(not(containsString("/admin/warehouses/new"))))
                .andExpect(content().string(not(containsString("/admin/warehouses/zones/new"))))
                .andExpect(content().string(not(containsString("/admin/warehouses/shelves/new"))))
                .andExpect(content().string(not(containsString("/admin/warehouses/1/edit"))))
                .andExpect(content().string(not(containsString("/admin/warehouses/shelves/1/toggle"))));
    }

    @Test
    @WithMockUser(username = "dispatcher", roles = "DISPATCHER")
    @DisplayName("DISPATCHER should receive 403 Forbidden on all Web Admin master-data write and form endpoints")
    void dispatcherIsForbiddenOnMasterDataWriteAndFormEndpoints() throws Exception {
        // Product write & form routes
        mockMvc.perform(get("/admin/products/new")).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/products/1/edit")).andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/products").with(csrf())).andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/products/1").with(csrf())).andExpect(status().isForbidden());

        // Warehouse, zone, and shelf form & write routes
        mockMvc.perform(get("/admin/warehouses/new")).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/warehouses/1/edit")).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/warehouses/zones/new")).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/warehouses/zones/1/edit")).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/warehouses/shelves/new")).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/warehouses/shelves/1/edit")).andExpect(status().isForbidden());

        mockMvc.perform(post("/admin/warehouses").with(csrf())).andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/warehouses/1").with(csrf())).andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/warehouses/1/toggle").with(csrf())).andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/warehouses/zones").with(csrf())).andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/warehouses/zones/1").with(csrf())).andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/warehouses/zones/1/toggle").with(csrf())).andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/warehouses/shelves").with(csrf())).andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/warehouses/shelves/1").with(csrf())).andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/warehouses/shelves/1/toggle").with(csrf())).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("ADMIN should see master-data controls and be allowed to access create forms and submit writes")
    void adminCanViewControlsAccessFormsAndSubmitWrites() throws Exception {
        mockMvc.perform(get("/admin/products"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("canManageMasterData", true))
                .andExpect(content().string(containsString("/admin/products/new")))
                .andExpect(content().string(containsString("/admin/products/1/edit")));

        mockMvc.perform(get("/admin/warehouses"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("canManageMasterData", true))
                .andExpect(content().string(containsString("/admin/warehouses/new")))
                .andExpect(content().string(containsString("/admin/warehouses/shelves/1/toggle")));

        mockMvc.perform(get("/admin/products/new"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/admin/warehouses/new"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/admin/products")
                        .with(csrf())
                        .param("sku", "SKU-9999")
                        .param("barcode", "5901234567899")
                        .param("name", "Admin Termék")
                        .param("description", "Leírás")
                        .param("unitWeightKg", "1.500")
                        .param("unitVolumeM3", "0.002000")
                        .param("requiredZoneType", "NORMAL")
                        .param("minStockLevel", "5")
                        .param("requiresExpiry", "false")
                        .param("active", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/products"));

        verify(adminViewFacade).createProduct(any(ProductRequest.class));

        mockMvc.perform(post("/admin/warehouses")
                        .with(csrf())
                        .param("code", "WH-DEB-02")
                        .param("name", "Admin Raktár")
                        .param("address", "Debrecen")
                        .param("active", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/warehouses"));

        verify(adminViewFacade).createWarehouse(any(WarehouseRequest.class));

        mockMvc.perform(post("/admin/warehouses/shelves/1/toggle")
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/warehouses"));

        verify(adminViewFacade).toggleShelfActive(1L);
    }

    @Test
    @WithMockUser(username = "worker", roles = "WORKER")
    @DisplayName("WORKER should receive 403 Forbidden on Web Admin product and warehouse views")
    void workerIsForbiddenOnAdminMasterDataRoutes() throws Exception {
        mockMvc.perform(get("/admin/products")).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/warehouses")).andExpect(status().isForbidden());
    }
}
