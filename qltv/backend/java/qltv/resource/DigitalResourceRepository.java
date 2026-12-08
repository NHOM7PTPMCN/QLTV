package qltv.resource;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DigitalResourceRepository extends JpaRepository<DigitalResource, Long> {

    @Query("""
           select d from DigitalResource d
           where (:onlyActive = false or d.active = true)
             and (:q = '' or lower(d.title) like lower(concat('%', :q, '%'))
                  or lower(coalesce(d.description, '')) like lower(concat('%', :q, '%')))
             and (:categoryId is null or d.categoryId = :categoryId)
             and (:format = '' or upper(d.format) = upper(:format))
           """)
    Page<DigitalResource> search(@Param("q") String q,
                                 @Param("categoryId") Long categoryId,
                                 @Param("format") String format,
                                 @Param("onlyActive") boolean onlyActive,
                                 Pageable pageable);
}