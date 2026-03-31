package com.ehospital.repository;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.ehospital.domain.VerificationToken;
import com.ehospital.domain.enums.PrincipalType;
import com.ehospital.domain.enums.VerificationStatus;
import com.ehospital.domain.enums.VerificationType;

@Repository
public interface VerificationTokenRepository extends JpaRepository<VerificationToken, UUID> {

    Optional<VerificationToken> findByTokenHash(String tokenHash);

    @Modifying
    @Query("""
                update VerificationToken t
                set t.status = :status,
                    t.usedAt = :updatedAt
                where t.principalType = :principalType
                  and t.principalId = :principalId
                  and t.verificationType = :verificationType
                  and t.status = com.ehospital.domain.enums.VerificationStatus.PENDING
            """)
    int markAllPendingByPrincipalAndType(
            @Param("principalType") PrincipalType principalType,
            @Param("principalId") UUID principalId,
            @Param("verificationType") VerificationType verificationType,
            @Param("status") VerificationStatus status,
            @Param("updatedAt") LocalDateTime updatedAt);
}
