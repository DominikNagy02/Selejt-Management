package hu.unideb.inf.backend.model.entity;

import hu.unideb.inf.core.enums.StorageType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.time.Instant;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class EntityEqualsHashCodeTest {

    record EntitySpec<T>(String name, Supplier<T> factory, BiConsumer<T, Long> idSetter) {
        @Override
        public String toString() {
            return name;
        }
    }

    static Stream<EntitySpec<?>> allEntities() {
        return Stream.of(
                new EntitySpec<>("AuditEventEntity", AuditEventEntity::new, AuditEventEntity::setId),
                new EntitySpec<>("DeliveryOrderEntity", DeliveryOrderEntity::new, DeliveryOrderEntity::setId),
                new EntitySpec<>("DeliveryOrderLineEntity", DeliveryOrderLineEntity::new, DeliveryOrderLineEntity::setId),
                new EntitySpec<>("InventoryItemEntity", InventoryItemEntity::new, InventoryItemEntity::setId),
                new EntitySpec<>("LotEntity", LotEntity::new, LotEntity::setId),
                new EntitySpec<>("ProductEntity", ProductEntity::new, ProductEntity::setId),
                new EntitySpec<>("ShelfEntity", ShelfEntity::new, ShelfEntity::setId),
                new EntitySpec<>("StockMovementEntity", StockMovementEntity::new, StockMovementEntity::setId),
                new EntitySpec<>("StockReservationEntity", StockReservationEntity::new, StockReservationEntity::setId),
                new EntitySpec<>("TaskEntity", TaskEntity::new, TaskEntity::setId),
                new EntitySpec<>("TaskLineEntity", TaskLineEntity::new, TaskLineEntity::setId),
                new EntitySpec<>("UserEntity", UserEntity::new, UserEntity::setId),
                new EntitySpec<>("WarehouseEntity", WarehouseEntity::new, WarehouseEntity::setId),
                new EntitySpec<>("ZoneEntity", ZoneEntity::new, ZoneEntity::setId)
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("allEntities")
    @DisplayName("Minden JPA entitás Hibernate-proxy-biztos és tranziens-biztos equals/hashCode szerződést követ")
    <T> void entityFollowsTransientSafeAndProxySafeEqualsHashCodeContract(EntitySpec<T> spec) {
        T transient1 = spec.factory().get();
        T transient2 = spec.factory().get();

        // Same reference -> true
        assertEquals(transient1, transient1);

        // null and unrelated class -> false
        assertNotEquals(transient1, null);
        assertNotEquals(transient1, "unrelated-object");

        // Two distinct transient instances (id == null) -> false
        assertNotEquals(transient1, transient2);

        // hashCode stays constant across transient -> persisted transition
        int transientHash = transient1.hashCode();
        spec.idSetter().accept(transient1, 42L);
        assertEquals(transientHash, transient1.hashCode());

        // Persisted vs transient -> false (both directions)
        assertNotEquals(transient1, transient2);
        assertNotEquals(transient2, transient1);

        // Same non-null ID -> true and equal hashCode
        T persistedSameId = spec.factory().get();
        spec.idSetter().accept(persistedSameId, 42L);
        assertEquals(transient1, persistedSameId);
        assertEquals(persistedSameId, transient1);
        assertEquals(transient1.hashCode(), persistedSameId.hashCode());

        // Different non-null ID -> false
        T persistedDifferentId = spec.factory().get();
        spec.idSetter().accept(persistedDifferentId, 99L);
        assertNotEquals(transient1, persistedDifferentId);
        assertNotEquals(persistedDifferentId, transient1);
    }

    @Test
    @DisplayName("ShelfEntity.onCreate() null storageType esetén RACK alapértéket állít be, GROUND-ot megőrzi")
    void shelfOnCreateDefaultsStorageTypeToRackWhenNullAndPreservesGround() {
        ShelfEntity defaultShelf = new ShelfEntity();
        defaultShelf.setStorageType(null);
        defaultShelf.onCreate();
        assertEquals(StorageType.RACK, defaultShelf.getStorageType());

        ShelfEntity groundShelf = new ShelfEntity();
        groundShelf.setStorageType(StorageType.GROUND);
        groundShelf.onCreate();
        assertEquals(StorageType.GROUND, groundShelf.getStorageType());
    }

    @Test
    @DisplayName("UserEntity.onCreate() megőrzi az előre beállított createdAt értéket, null esetén inicializálja")
    void userOnCreatePreservesPresetCreatedAtAndInitializesWhenNull() {
        Instant preset = Instant.parse("2025-01-15T10:30:00Z");
        UserEntity withPreset = new UserEntity();
        withPreset.setCreatedAt(preset);
        withPreset.onCreate();
        assertEquals(preset, withPreset.getCreatedAt());
        assertNotNull(withPreset.getUpdatedAt());

        UserEntity withoutPreset = new UserEntity();
        withoutPreset.setCreatedAt(null);
        withoutPreset.onCreate();
        assertNotNull(withoutPreset.getCreatedAt());
        assertNotNull(withoutPreset.getUpdatedAt());
    }
}
