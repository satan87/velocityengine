package ca.savoini.nicolas.velocityengine.repository;

import ca.savoini.nicolas.velocityengine.entity.InboundRequestLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface InboundRequestLogRepository extends JpaRepository<InboundRequestLog, Long> {
}
