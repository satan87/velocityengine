package ca.savoini.nicolas.velocityengine.repository;

import ca.savoini.nicolas.velocityengine.entity.FileImport;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface FileImportRepository extends JpaRepository<FileImport, Long> {
}
