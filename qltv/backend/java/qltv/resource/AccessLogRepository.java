package qltv.resource;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AccessLogRepository extends JpaRepository<AccessLog, Long> {
    long countByResourceId(Long resourceId);
}