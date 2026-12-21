package com.bank.genreal.repository;

import com.bank.genreal.entity.AuditEvent;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Persists audit events and pages through audit history. */
public interface AuditRepository extends Repository<AuditEvent, UUID> {
    /** Persists an audit event in the callerâ€™s transaction. */
    AuditEvent save(AuditEvent event);

    /** Loads audit events before the cursor in descending time order. */
    @Query("""
        select e from AuditEvent e where (e.createdAt, e.id) < (:time, :id)
        order by e.createdAt desc, e.id desc
        """)
    List<AuditEvent> recent(Instant time, UUID id, Limit limit);
}
