package com.hungthinh.hungthinh.models.dtos.apartment;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
public record ApartmentTransferRequest(@NotNull UUID newOwnerId) {}
