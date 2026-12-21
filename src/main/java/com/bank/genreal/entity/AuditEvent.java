package com.bank.genreal.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

import java.time.Instant;
import java.util.UUID;

/** Stores the actor, operation, and affected resource for an audit event. */
@Entity
@Table(name = "audit_events")
@Immutable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AuditEvent {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID actorId;
    private String eventType;
    private UUID resourceId;
    @Column(insertable = false)
    private Instant createdAt;

    /** Creates a record of an actor, action, and affected resource. */
    public AuditEvent(UUID actorId, String eventType, UUID resourceId) {
        this.actorId = actorId;
        this.eventType = eventType;
        this.resourceId = resourceId;
    }
}
