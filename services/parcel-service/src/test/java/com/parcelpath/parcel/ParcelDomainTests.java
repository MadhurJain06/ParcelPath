package com.parcelpath.parcel;

import com.parcelpath.parcel.entity.Parcel;
import com.parcelpath.parcel.entity.ParcelStatus;
import com.parcelpath.parcel.exception.InvalidParcelStateException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ParcelDomainTests {

    @Test
    void newParcelStartsReceivedAndCanOnlyMoveToAwaitingPickup() {
        Parcel parcel = new Parcel(UUID.randomUUID(), "PP-2026-000001", UUID.randomUUID(),
                null, null, null, UUID.randomUUID(), Instant.now());

        assertEquals(ParcelStatus.RECEIVED, parcel.getStatus());
        parcel.markReady(Instant.now());
        assertEquals(ParcelStatus.AWAITING_PICKUP, parcel.getStatus());
        assertThrows(InvalidParcelStateException.class, () -> parcel.markReady(Instant.now()));
    }
}
