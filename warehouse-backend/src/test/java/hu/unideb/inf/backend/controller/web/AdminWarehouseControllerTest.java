package hu.unideb.inf.backend.controller.web;

import hu.unideb.inf.backend.config.ClockConfig;
import hu.unideb.inf.backend.service.facade.AdminViewFacade;
import hu.unideb.inf.backend.service.facade.dto.ShelfViewDto;
import hu.unideb.inf.backend.service.facade.dto.WarehouseHierarchyDto;
import hu.unideb.inf.backend.service.facade.dto.ZoneHierarchyDto;
import hu.unideb.inf.core.dto.ShelfRequest;
import hu.unideb.inf.core.dto.ShelfResponse;
import hu.unideb.inf.core.dto.WarehouseRequest;
import hu.unideb.inf.core.dto.WarehouseResponse;
import hu.unideb.inf.core.dto.ZoneRequest;
import hu.unideb.inf.core.dto.ZoneResponse;
import hu.unideb.inf.core.enums.StorageType;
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
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(AdminWarehouseController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(ClockConfig.class)
class AdminWarehouseControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AdminViewFacade adminViewFacade;

    private WarehouseResponse testWarehouse;
    private ZoneResponse testZoneNormal;
    private ZoneResponse testZoneChilled;
    private ZoneResponse testZoneHazardous;
    private ShelfResponse shelfLow;
    private ShelfResponse shelfMid;
    private ShelfResponse shelfHigh;

    @BeforeEach
    void setUp() {
        Instant now = Instant.parse("2026-10-01T10:00:00Z");
        testWarehouse = new WarehouseResponse(
                1L, "WH-DEB-01", "Debrecen Központi Raktár", "4030 Debrecen, Logisztikai park 12.", true, now, now
        );
        testZoneNormal = new ZoneResponse(1L, 1L, "Z-NORM-A", "A-Zóna", ZoneType.NORMAL, true, now, now);
        testZoneChilled = new ZoneResponse(2L, 1L, "Z-CHILL-B", "B-Zóna", ZoneType.CHILLED, true, now, now);
        testZoneHazardous = new ZoneResponse(3L, 1L, "Z-HAZ-C", "C-Zóna", ZoneType.HAZARDOUS, false, now, now);

        shelfLow = new ShelfResponse(
                1L, 1L, "Z-NORM-A", "A-01-1", StorageType.RACK, 4,
                new BigDecimal("1000.000"), new BigDecimal("3.000000"),
                new BigDecimal("450.000"), new BigDecimal("1.200000"),
                true, now, now
        );
        shelfMid = new ShelfResponse(
                2L, 2L, "Z-CHILL-B", "B-01-1", StorageType.GROUND, 2,
                new BigDecimal("1000.000"), new BigDecimal("3.000000"),
                new BigDecimal("800.000"), new BigDecimal("2.400000"),
                true, now, now
        );
        shelfHigh = new ShelfResponse(
                3L, 3L, "Z-HAZ-C", "C-01-1", StorageType.RACK, 3,
                new BigDecimal("1000.000"), new BigDecimal("3.000000"),
                new BigDecimal("950.000"), new BigDecimal("2.850000"),
                false, now, now
        );

        WarehouseHierarchyDto hierarchy = new WarehouseHierarchyDto(
                testWarehouse,
                List.of(
                        new ZoneHierarchyDto(testZoneNormal, List.of(ShelfViewDto.from(shelfLow))),
                        new ZoneHierarchyDto(testZoneChilled, List.of(ShelfViewDto.from(shelfMid))),
                        new ZoneHierarchyDto(testZoneHazardous, List.of(ShelfViewDto.from(shelfHigh)))
                )
        );

        given(adminViewFacade.getCurrentUsername()).willReturn("Adminisztrátor");
        given(adminViewFacade.getCurrentUserRole()).willReturn("Diszpécser");
        given(adminViewFacade.getWarehouseHierarchy()).willReturn(List.of(hierarchy));
        given(adminViewFacade.getWarehouses()).willReturn(List.of(testWarehouse));
        given(adminViewFacade.getWarehouseById(1L)).willReturn(testWarehouse);
        given(adminViewFacade.getZones()).willReturn(List.of(testZoneNormal, testZoneChilled, testZoneHazardous));
        given(adminViewFacade.getZoneById(1L)).willReturn(testZoneNormal);
        given(adminViewFacade.getShelfById(1L)).willReturn(shelfLow);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    @DisplayName("GET /admin/warehouses should return 200 OK and render hierarchy with all utilization bands")
    void listWarehouses_shouldReturn200AndHierarchyView() throws Exception {
        mockMvc.perform(get("/admin/warehouses"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/warehouses/list"))
                .andExpect(model().attribute("activeMenu", "warehouses"))
                .andExpect(model().attribute("canManageMasterData", true))
                .andExpect(model().attributeExists("warehouses"))
                .andExpect(content().string(containsString("/admin/warehouses/new")))
                .andExpect(content().string(containsString("WH-DEB-01")))
                .andExpect(content().string(containsString("Debrecen Központi Raktár")))
                .andExpect(content().string(containsString("Z-NORM-A")))
                .andExpect(content().string(containsString("Z-CHILL-B")))
                .andExpect(content().string(containsString("Z-HAZ-C")))
                .andExpect(content().string(containsString("A-01-1")))
                .andExpect(content().string(containsString("B-01-1")))
                .andExpect(content().string(containsString("C-01-1")))
                .andExpect(content().string(containsString("bg-success")))
                .andExpect(content().string(containsString("bg-warning")))
                .andExpect(content().string(containsString("bg-danger")));
    }

    @Test
    @DisplayName("GET /admin/warehouses without authentication should fail-closed on canManageMasterData")
    void listWarehouses_withoutAuthentication_shouldFailClosedCanManageMasterData() throws Exception {
        mockMvc.perform(get("/admin/warehouses"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("canManageMasterData", false))
                .andExpect(content().string(not(containsString("/admin/warehouses/new"))));
    }

    @Test
    @DisplayName("GET /admin/warehouses/new should return warehouse form")
    void showCreateWarehouseForm_shouldReturn200() throws Exception {
        mockMvc.perform(get("/admin/warehouses/new"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/warehouses/warehouse-form"))
                .andExpect(model().attribute("isEdit", false))
                .andExpect(model().attributeExists("warehouseRequest"));
    }

    @Test
    @DisplayName("POST /admin/warehouses with valid data should create warehouse and redirect")
    void createWarehouse_valid_shouldRedirect() throws Exception {
        mockMvc.perform(post("/admin/warehouses")
                        .param("code", "WH-DEB-03")
                        .param("name", "Új Raktár")
                        .param("address", "Debrecen")
                        .param("active", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/warehouses"))
                .andExpect(flash().attributeExists("successMessage"));

        verify(adminViewFacade).createWarehouse(any(WarehouseRequest.class));
    }

    @Test
    @DisplayName("POST /admin/warehouses with invalid data should return form with errors")
    void createWarehouse_invalid_shouldReturnForm() throws Exception {
        mockMvc.perform(post("/admin/warehouses")
                        .param("code", "")
                        .param("name", ""))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/warehouses/warehouse-form"))
                .andExpect(model().hasErrors());

        verify(adminViewFacade, never()).createWarehouse(any());
    }

    @Test
    @DisplayName("GET /admin/warehouses/{id}/edit and POST update should work")
    void editAndUpdateWarehouse_shouldWork() throws Exception {
        mockMvc.perform(get("/admin/warehouses/1/edit"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/warehouses/warehouse-form"))
                .andExpect(model().attribute("isEdit", true))
                .andExpect(model().attribute("warehouseId", 1L));

        mockMvc.perform(post("/admin/warehouses/1")
                        .param("code", "WH-DEB-01")
                        .param("name", "Módosított Raktár")
                        .param("address", "Új cím")
                        .param("active", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/warehouses"))
                .andExpect(flash().attributeExists("successMessage"));

        verify(adminViewFacade).updateWarehouse(eq(1L), any(WarehouseRequest.class));

        mockMvc.perform(post("/admin/warehouses/1")
                        .param("code", "")
                        .param("name", ""))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/warehouses/warehouse-form"))
                .andExpect(model().hasErrors());

        verify(adminViewFacade, times(1)).updateWarehouse(eq(1L), any(WarehouseRequest.class));
    }

    @Test
    @DisplayName("POST /admin/warehouses/{id}/toggle should toggle active state and redirect")
    void toggleWarehouseActive_shouldRedirect() throws Exception {
        WarehouseResponse inactive = new WarehouseResponse(
                1L, "WH-DEB-01", "Debrecen Központi Raktár", "Cím", false, Instant.now(), Instant.now()
        );
        given(adminViewFacade.toggleWarehouseActive(1L)).willReturn(inactive).willReturn(testWarehouse);

        mockMvc.perform(post("/admin/warehouses/1/toggle"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/warehouses"))
                .andExpect(flash().attribute("successMessage", "Raktár sikeresen inaktiválva!"));

        mockMvc.perform(post("/admin/warehouses/1/toggle"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/warehouses"))
                .andExpect(flash().attribute("successMessage", "Raktár sikeresen aktiválva!"));
    }

    @Test
    @DisplayName("Zone forms and toggle endpoints should work")
    void zoneCrudAndToggle_shouldWork() throws Exception {
        mockMvc.perform(get("/admin/warehouses/zones/new").param("warehouseId", "1"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/warehouses/zone-form"))
                .andExpect(model().attribute("isEdit", false))
                .andExpect(model().attributeExists("warehouses"))
                .andExpect(model().attributeExists("zoneTypes"));

        mockMvc.perform(post("/admin/warehouses/zones")
                        .param("warehouseId", "1")
                        .param("code", "Z-NEW-E")
                        .param("name", "E-Zóna")
                        .param("zoneType", "CHILLED")
                        .param("active", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/warehouses"))
                .andExpect(flash().attributeExists("successMessage"));

        verify(adminViewFacade).createZone(any(ZoneRequest.class));

        mockMvc.perform(post("/admin/warehouses/zones")
                        .param("code", "")
                        .param("name", ""))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/warehouses/zone-form"))
                .andExpect(model().hasErrors());

        verify(adminViewFacade, times(1)).createZone(any());

        mockMvc.perform(get("/admin/warehouses/zones/1/edit"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/warehouses/zone-form"))
                .andExpect(model().attribute("isEdit", true))
                .andExpect(model().attribute("zoneId", 1L));

        mockMvc.perform(post("/admin/warehouses/zones/1")
                        .param("warehouseId", "1")
                        .param("code", "Z-NORM-A")
                        .param("name", "A-Zóna Frissített")
                        .param("zoneType", "NORMAL")
                        .param("active", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/warehouses"));

        verify(adminViewFacade).updateZone(eq(1L), any(ZoneRequest.class));

        mockMvc.perform(post("/admin/warehouses/zones/1")
                        .param("code", "")
                        .param("name", ""))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/warehouses/zone-form"))
                .andExpect(model().hasErrors());

        verify(adminViewFacade, times(1)).updateZone(eq(1L), any(ZoneRequest.class));

        given(adminViewFacade.toggleZoneActive(1L)).willReturn(testZoneHazardous).willReturn(testZoneNormal);

        mockMvc.perform(post("/admin/warehouses/zones/1/toggle"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/warehouses"))
                .andExpect(flash().attribute("successMessage", "Tárolózóna sikeresen inaktiválva!"));

        mockMvc.perform(post("/admin/warehouses/zones/1/toggle"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/warehouses"))
                .andExpect(flash().attribute("successMessage", "Tárolózóna sikeresen aktiválva!"));
    }

    @Test
    @DisplayName("GET /admin/warehouses/shelves/new should return shelf creation form")
    void showCreateShelfForm_shouldReturn200() throws Exception {
        mockMvc.perform(get("/admin/warehouses/shelves/new").param("zoneId", "1"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/warehouses/shelf-form"))
                .andExpect(model().attribute("isEdit", false))
                .andExpect(model().attributeExists("shelfRequest"))
                .andExpect(model().attributeExists("zones"))
                .andExpect(model().attributeExists("storageTypes"))
                .andExpect(content().string(containsString("Új Polc Rögzítése")));
    }

    @Test
    @DisplayName("POST /admin/warehouses/shelves with valid data should create shelf and redirect (302)")
    void createShelf_withValidData_shouldRedirect() throws Exception {
        mockMvc.perform(post("/admin/warehouses/shelves")
                        .param("zoneId", "1")
                        .param("code", "A-03-1")
                        .param("storageType", "RACK")
                        .param("maxTiers", "4")
                        .param("maxWeightKg", "1200.000")
                        .param("maxVolumeM3", "3.500000")
                        .param("active", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/warehouses"))
                .andExpect(flash().attributeExists("successMessage"));

        verify(adminViewFacade).createShelf(any(ShelfRequest.class));
    }

    @Test
    @DisplayName("POST /admin/warehouses/shelves with <= 0 capacity or tiers should return form with errors")
    void createShelf_withNonPositiveCapacityOrTiers_shouldReturnFormWithErrors() throws Exception {
        mockMvc.perform(post("/admin/warehouses/shelves")
                        .param("zoneId", "1")
                        .param("code", "A-ERR-1")
                        .param("storageType", "RACK")
                        .param("maxTiers", "0")
                        .param("maxWeightKg", "0")
                        .param("maxVolumeM3", "-1.0"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/warehouses/shelf-form"))
                .andExpect(model().hasErrors())
                .andExpect(model().attributeHasFieldErrors("shelfRequest", "maxTiers", "maxWeightKg", "maxVolumeM3"));

        verify(adminViewFacade, never()).createShelf(any());
    }

    @Test
    @DisplayName("GET /admin/warehouses/shelves/{id}/edit and POST update should validate capacity and update")
    void editAndUpdateShelf_shouldWork() throws Exception {
        mockMvc.perform(get("/admin/warehouses/shelves/1/edit"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/warehouses/shelf-form"))
                .andExpect(model().attribute("isEdit", true))
                .andExpect(model().attribute("shelfId", 1L))
                .andExpect(content().string(containsString("A-01-1")));

        // Valid update above current load (450 kg / 1.2 m3)
        mockMvc.perform(post("/admin/warehouses/shelves/1")
                        .param("zoneId", "1")
                        .param("code", "A-01-1")
                        .param("storageType", "GROUND")
                        .param("maxTiers", "2")
                        .param("maxWeightKg", "1500.000")
                        .param("maxVolumeM3", "4.000000")
                        .param("active", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/warehouses"))
                .andExpect(flash().attributeExists("successMessage"));

        verify(adminViewFacade).updateShelf(eq(1L), any(ShelfRequest.class));

        // Invalid update: maxWeightKg / maxVolumeM3 below current load
        mockMvc.perform(post("/admin/warehouses/shelves/1")
                        .param("zoneId", "1")
                        .param("code", "A-01-1")
                        .param("storageType", "RACK")
                        .param("maxTiers", "4")
                        .param("maxWeightKg", "100.000")
                        .param("maxVolumeM3", "0.500000")
                        .param("active", "true"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/warehouses/shelf-form"))
                .andExpect(model().hasErrors())
                .andExpect(model().attributeHasFieldErrors("shelfRequest", "maxWeightKg", "maxVolumeM3"));

        // Invalid update: <= 0 values
        mockMvc.perform(post("/admin/warehouses/shelves/1")
                        .param("zoneId", "1")
                        .param("code", "A-01-1")
                        .param("storageType", "RACK")
                        .param("maxTiers", "0")
                        .param("maxWeightKg", "0")
                        .param("maxVolumeM3", "0"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/warehouses/shelf-form"))
                .andExpect(model().hasErrors());

        verify(adminViewFacade, times(1)).updateShelf(eq(1L), any(ShelfRequest.class));
    }

    @Test
    @DisplayName("POST /admin/warehouses/shelves/{id}/toggle should toggle shelf active state and redirect")
    void toggleShelfActive_shouldRedirect() throws Exception {
        ShelfResponse deactivated = new ShelfResponse(
                1L, 1L, "Z-NORM-A", "A-01-1", StorageType.RACK, 4,
                new BigDecimal("1000.000"), new BigDecimal("3.000000"),
                new BigDecimal("450.000"), new BigDecimal("1.200000"),
                false, Instant.now(), Instant.now()
        );
        given(adminViewFacade.toggleShelfActive(1L)).willReturn(deactivated).willReturn(shelfLow);

        mockMvc.perform(post("/admin/warehouses/shelves/1/toggle"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/warehouses"))
                .andExpect(flash().attribute("successMessage", "Polc sikeresen inaktiválva!"));

        mockMvc.perform(post("/admin/warehouses/shelves/1/toggle"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/warehouses"))
                .andExpect(flash().attribute("successMessage", "Polc sikeresen aktiválva!"));

        verify(adminViewFacade, times(2)).toggleShelfActive(1L);
    }

    @Test
    @DisplayName("Edit GET endpoints and shelf POST update should redirect with flash errorMessage on ResourceNotFoundException")
    void editEndpoints_whenNotFound_shouldRedirectWithFlashError() throws Exception {
        ResourceNotFoundException whNotFound = ResourceNotFoundException.of("Warehouse", 99L);
        ResourceNotFoundException zoneNotFound = ResourceNotFoundException.of("Zone", 99L);
        ResourceNotFoundException shelfNotFound = ResourceNotFoundException.of("Shelf", 99L);

        given(adminViewFacade.getWarehouseById(99L)).willThrow(whNotFound);
        given(adminViewFacade.getZoneById(99L)).willThrow(zoneNotFound);
        given(adminViewFacade.getShelfById(99L)).willThrow(shelfNotFound);

        mockMvc.perform(get("/admin/warehouses/99/edit"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/warehouses"))
                .andExpect(flash().attribute("errorMessage", whNotFound.getMessage()));

        mockMvc.perform(get("/admin/warehouses/zones/99/edit"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/warehouses"))
                .andExpect(flash().attribute("errorMessage", zoneNotFound.getMessage()));

        mockMvc.perform(get("/admin/warehouses/shelves/99/edit"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/warehouses"))
                .andExpect(flash().attribute("errorMessage", shelfNotFound.getMessage()));

        mockMvc.perform(post("/admin/warehouses/shelves/99")
                        .param("zoneId", "1")
                        .param("code", "A-99-1")
                        .param("storageType", "RACK")
                        .param("maxTiers", "3")
                        .param("maxWeightKg", "500.000")
                        .param("maxVolumeM3", "2.000000")
                        .param("active", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/warehouses"))
                .andExpect(flash().attribute("errorMessage", shelfNotFound.getMessage()));
    }

    @Test
    @DisplayName("Create, update, and toggle endpoints should display errorMessage on business exceptions")
    void businessErrors_shouldReturnFormOrFlashError() throws Exception {
        given(adminViewFacade.createWarehouse(any(WarehouseRequest.class)))
                .willThrow(new DuplicateResourceException("Warehouse", "code", "WH-DEB-01"));
        given(adminViewFacade.updateWarehouse(eq(1L), any(WarehouseRequest.class)))
                .willThrow(new IllegalArgumentException("Raktár hiba"));
        given(adminViewFacade.toggleWarehouseActive(1L))
                .willThrow(new IllegalArgumentException("Nem inaktiválható raktár"));

        given(adminViewFacade.createZone(any(ZoneRequest.class)))
                .willThrow(new DuplicateResourceException("Zone", "code", "Z-NORM-A"));
        given(adminViewFacade.updateZone(eq(1L), any(ZoneRequest.class)))
                .willThrow(new IllegalArgumentException("Zóna hiba"));
        given(adminViewFacade.toggleZoneActive(1L))
                .willThrow(new IllegalArgumentException("Nem inaktiválható zóna"));

        given(adminViewFacade.createShelf(any(ShelfRequest.class)))
                .willThrow(new DuplicateResourceException("Shelf", "code", "A-01-1"));
        given(adminViewFacade.updateShelf(eq(1L), any(ShelfRequest.class)))
                .willThrow(new IllegalArgumentException("Polc hiba"));
        given(adminViewFacade.toggleShelfActive(1L))
                .willThrow(new IllegalArgumentException("Nem inaktiválható polc"));

        mockMvc.perform(post("/admin/warehouses")
                        .param("code", "WH-DEB-01")
                        .param("name", "Duplikált")
                        .param("address", "Cím")
                        .param("active", "true"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/warehouses/warehouse-form"))
                .andExpect(model().attributeExists("errorMessage"));

        mockMvc.perform(post("/admin/warehouses/1")
                        .param("code", "WH-DEB-01")
                        .param("name", "Módosított")
                        .param("address", "Cím")
                        .param("active", "true"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/warehouses/warehouse-form"))
                .andExpect(model().attribute("errorMessage", "Raktár hiba"));

        mockMvc.perform(post("/admin/warehouses/1/toggle"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/warehouses"))
                .andExpect(flash().attribute("errorMessage", "Nem inaktiválható raktár"));

        mockMvc.perform(post("/admin/warehouses/zones")
                        .param("warehouseId", "1")
                        .param("code", "Z-NORM-A")
                        .param("name", "Duplikált Zóna")
                        .param("zoneType", "NORMAL")
                        .param("active", "true"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/warehouses/zone-form"))
                .andExpect(model().attributeExists("errorMessage"));

        mockMvc.perform(post("/admin/warehouses/zones/1")
                        .param("warehouseId", "1")
                        .param("code", "Z-NORM-A")
                        .param("name", "Zóna")
                        .param("zoneType", "NORMAL")
                        .param("active", "true"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/warehouses/zone-form"))
                .andExpect(model().attribute("errorMessage", "Zóna hiba"));

        mockMvc.perform(post("/admin/warehouses/zones/1/toggle"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/warehouses"))
                .andExpect(flash().attribute("errorMessage", "Nem inaktiválható zóna"));

        mockMvc.perform(post("/admin/warehouses/shelves")
                        .param("zoneId", "1")
                        .param("code", "A-01-1")
                        .param("storageType", "RACK")
                        .param("maxTiers", "3")
                        .param("maxWeightKg", "1000.000")
                        .param("maxVolumeM3", "3.000000")
                        .param("active", "true"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/warehouses/shelf-form"))
                .andExpect(model().attributeExists("errorMessage"));

        mockMvc.perform(post("/admin/warehouses/shelves/1")
                        .param("zoneId", "1")
                        .param("code", "A-01-1")
                        .param("storageType", "RACK")
                        .param("maxTiers", "4")
                        .param("maxWeightKg", "1200.000")
                        .param("maxVolumeM3", "3.500000")
                        .param("active", "true"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/warehouses/shelf-form"))
                .andExpect(model().attribute("errorMessage", "Polc hiba"));

        mockMvc.perform(post("/admin/warehouses/shelves/1/toggle"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/warehouses"))
                .andExpect(flash().attribute("errorMessage", "Nem inaktiválható polc"));
    }
}
