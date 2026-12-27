package com.hungthinh.hungthinh.models.dtos.auth;
import com.hungthinh.hungthinh.models.entities.enums.UserRole;
import com.hungthinh.hungthinh.models.dtos.vote.VoteApartmentResponse;
import java.util.*;
public record MeResponse(UUID id, String username, UserRole role, List<VoteApartmentResponse> apartments) {}
