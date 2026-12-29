package com.hungthinh.hungthinh.services.implement;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.mapper.ResidentMapper;
import com.hungthinh.hungthinh.models.dtos.resident.ResidentCreateRequest;
import com.hungthinh.hungthinh.models.entities.bases.Apartment;
import com.hungthinh.hungthinh.models.entities.bases.Resident;
import com.hungthinh.hungthinh.models.entities.enums.RelationshipType;
import com.hungthinh.hungthinh.models.security.AccessPolicy;
import com.hungthinh.hungthinh.repositories.ApartmentRepository;
import com.hungthinh.hungthinh.repositories.ResidentRepository;
import com.hungthinh.hungthinh.repositories.UserRepository;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import java.util.Optional;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ResidentServiceTest {
    @Test void unknownRelationshipIsRejectedBeforeDatabaseInsert() {
        var residents = mock(ResidentRepository.class);
        var apartments = mock(ApartmentRepository.class);
        var id = UUID.randomUUID();
        when(apartments.findById(id)).thenReturn(Optional.of(new Apartment()));
        var service = new ResidentService(residents, Mappers.getMapper(ResidentMapper.class),
                apartments, mock(UserRepository.class), mock(AccessPolicy.class));
        var request = ResidentCreateRequest.builder().fullName("Test Resident").phone("0900000000")
                .relation("INVALID_RELATIONSHIP").build();
        assertThrows(UserMessageException.class, () -> service.createResident(id, request));
        verifyNoInteractions(residents);
    }

    @Test void validResidentRetainsNameApartmentAndRequiredDefaults() {
        var residents = mock(ResidentRepository.class);
        var apartments = mock(ApartmentRepository.class);
        var home = new Apartment(); home.setId(UUID.randomUUID());
        when(apartments.findById(home.getId())).thenReturn(Optional.of(home));
        var service = new ResidentService(residents, Mappers.getMapper(ResidentMapper.class),
                apartments, mock(UserRepository.class), mock(AccessPolicy.class));
        service.createResident(home.getId(), ResidentCreateRequest.builder().fullName("Test Resident")
                .phone("0900000000").relation("RELATIVE").build());
        var captured = ArgumentCaptor.forClass(Resident.class);
        verify(residents).save(captured.capture());
        assertEquals("Test Resident", captured.getValue().getFullName());
        assertSame(home, captured.getValue().getApartment());
        assertEquals(RelationshipType.RELATIVE, captured.getValue().getRelationship());
        assertEquals(false, captured.getValue().getIsTemporary());
    }
}
