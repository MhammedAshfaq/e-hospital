package com.ehospital.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import com.ehospital.domain.enums.UserStatus;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "admins", indexes = {
                @Index(name = "idx_admin_email", columnList = "email"),
                @Index(name = "idx_admin_status", columnList = "status"),
                @Index(name = "idx_admin_deleted_at", columnList = "deleted_at")
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Admin {

        @Id
        @GeneratedValue(strategy = GenerationType.UUID)
        private UUID id;

        @Column(nullable = false, unique = true, columnDefinition = "citext")
        private String email;

        @Column(name = "password_hash", nullable = false)
        private String passwordHash;

        /** UTC instant when {@code password_hash} was last updated (self-service or reset flows). */
        @Column(name = "password_changed_at")
        private Instant passwordChangedAt;

        @Column(name = "is_email_verified", nullable = false)
        @Builder.Default
        private Boolean isEmailVerified = false;

        @Column(name = "first_name")
        private String firstName;

        @Column(name = "last_name")
        private String lastName;

        @Column(name = "mobile")
        private String mobile;

        @Column(name = "country")
        private String country;

        @Column(name = "state")
        private String state;

        @Column(name = "postcode")
        private String postcode;

        @Column(name = "profile_image")
        private String profileImage;

        @Enumerated(EnumType.STRING)
        @JdbcTypeCode(SqlTypes.NAMED_ENUM)
        @Column(name = "status", nullable = false, columnDefinition = "user_status")
        @Builder.Default
        private UserStatus status = UserStatus.ACTIVE;

        @Column(name = "last_login_at")
        private LocalDateTime lastLoginAt;

        @Column(name = "last_login_ip")
        private String lastLoginIp;

        @Column(name = "last_login_device")
        private String lastLoginDevice;

        @Column(name = "deleted_at")
        private LocalDateTime deletedAt;

        @Column(name = "is_push_notification", nullable = false)
        @Builder.Default
        private Boolean isPushNotification = true;

        @Column(name = "is_email_notification", nullable = false)
        @Builder.Default
        private Boolean isEmailNotification = true;

        @CreationTimestamp
        @Column(name = "created_at", nullable = false, updatable = false)
        private LocalDateTime createdAt;

        @Column(name = "created_by")
        private UUID createdBy;

        @UpdateTimestamp
        @Column(name = "updated_at", nullable = false)
        private LocalDateTime updatedAt;
}
