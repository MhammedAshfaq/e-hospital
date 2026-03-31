package com.ehospital.security;

import java.io.Serializable;
import java.util.List;
import java.util.UUID;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class AuthenticatedPrincipal implements Serializable {
    private final UUID principalId;
    private final String principalType;
    private final UUID sessionId;
    private final String email;
    private final String tenantId;
    private final List<String> roles;
}
