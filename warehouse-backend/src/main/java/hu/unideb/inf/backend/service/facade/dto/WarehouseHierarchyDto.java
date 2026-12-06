package hu.unideb.inf.backend.service.facade.dto;

import hu.unideb.inf.core.dto.WarehouseResponse;

import java.util.List;

public record WarehouseHierarchyDto(
        WarehouseResponse warehouse,
        List<ZoneHierarchyDto> zones
) {
    public WarehouseResponse getWarehouse() {
        return warehouse;
    }

    public List<ZoneHierarchyDto> getZones() {
        return zones;
    }

    public int getZoneCount() {
        return zones != null ? zones.size() : 0;
    }

    public int getShelfCount() {
        if (zones == null) {
            return 0;
        }
        return zones.stream()
                .mapToInt(ZoneHierarchyDto::getShelfCount)
                .sum();
    }
}
