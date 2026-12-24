package com.hungthinh.hungthinh.models.dtos.vote;

import java.util.UUID;

public record VoteApartmentResponse(UUID id, String apartmentNumber, String block, Integer floor) { }
