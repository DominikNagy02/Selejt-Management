package hu.unideb.inf.backend.service.facade.dto;

import hu.unideb.inf.core.dto.ZoneResponse;

import java.util.List;

public record ZoneHierarchyDto(
        ZoneResponse zone,
        List<ShelfViewDto> shelves
) {
    public ZoneResponse getZone() {
        return zone;
    }

    public List<ShelfViewDto> getShelves() {
        return shelves;
    }

    public int getShelfCount() {
        return shelves != null ? shelves.size() : 0;
    }

    public long getActiveShelfCount() {
        if (shelves == null) {
            return 0;
        }
        return shelves.stream()
                .filter(s -> s.shelf() != null && s.shelf().active())
                .count();
    }
}
