package qltv.resource;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import qltv.account.AccountRepository;

import java.io.IOException;
import java.nio.file.*;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.*;

@Service
public class DigitalResourceService {

    private static final Set<String> ALLOWED_FORMATS = Set.of("PDF", "EPUB", "DOC", "DOCX", "PPT", "PPTX");

    private final DigitalResourceRepository resourceRepository;
    private final AccessLogRepository accessLogRepository;
    private final AccountRepository accountRepository;
    private final JdbcTemplate jdbcTemplate;
    private final Path uploadDir;

    public DigitalResourceService(DigitalResourceRepository resourceRepository,
                                  AccessLogRepository accessLogRepository,
                                  AccountRepository accountRepository,
                                  JdbcTemplate jdbcTemplate,
                                  @Value("${app.upload.dir:uploads/digital}") String uploadDir) {
        this.resourceRepository = resourceRepository;
        this.accessLogRepository = accessLogRepository;
        this.accountRepository = accountRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.uploadDir = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    public Page<DigitalResource> search(String q, Long categoryId, String format, boolean onlyActive, int page) {
        String kw = q == null ? "" : q.trim();
        String fmt = format == null ? "" : format.trim();
        return resourceRepository.search(kw, categoryId, fmt, onlyActive,
                PageRequest.of(Math.max(page, 0), 10, Sort.by("id").descending()));
    }

    public DigitalResource findById(Long id) {
        return resourceRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy tài liệu số"));
    }

    @Transactional
    public DigitalResource save(Long id, String title, String authorName, Long categoryId,
                                String description, boolean active, MultipartFile file) throws IOException {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Tiêu đề tài liệu không được để trống");
        }

        DigitalResource res = (id != null) ? findById(id) : new DigitalResource();
        res.setTitle(title.trim());
        res.setCategoryId(categoryId);
        res.setDescription(description != null && !description.isBlank() ? description.trim() : null);
        res.setActive(active);

        if (authorName != null && !authorName.isBlank()) {
            res.setAuthorId(findOrCreateAuthor(authorName.trim()));
        } else {
            res.setAuthorId(null);
        }

        boolean hasFile = file != null && !file.isEmpty();
        if (id == null && !hasFile) {
            throw new IllegalArgumentException("Vui lòng chọn tệp tài liệu để tải lên");
        }

        if (hasFile) {
            String originalName = Objects.requireNonNullElse(file.getOriginalFilename(), "file");
            String ext = getExtension(originalName).toUpperCase();
            if (!ALLOWED_FORMATS.contains(ext)) {
                throw new IllegalArgumentException("Định dạng không hỗ trợ. Chỉ chấp nhận: PDF, EPUB, DOC, DOCX, PPT, PPTX");
            }

            Files.createDirectories(uploadDir);
            if (res.getFilePath() != null) {
                deletePhysicalFile(res.getFilePath());
            }

            String storedName = System.currentTimeMillis() + "_" + originalName.replaceAll("[^a-zA-Z0-9._-]", "_");
            Path target = uploadDir.resolve(storedName);
            Files.copy(file.getInputStream(), target, StandardCopyOption.REPLACE_EXISTING);

            res.setFilePath("/uploads/digital/" + storedName);
            res.setFormat(ext);
        }

        return resourceRepository.save(res);
    }

    @Transactional
    public void recordAccess(Long resourceId, String username) {
        AccessLog log = new AccessLog();
        log.setResourceId(resourceId);
        if (username != null) {
            accountRepository.findByUsername(username).ifPresent(acc -> log.setAccountId(acc.getId()));
        }
        accessLogRepository.save(log);
    }

    public Path resolveFilePath(DigitalResource res) {
        String fileName = Paths.get(res.getFilePath()).getFileName().toString();
        return uploadDir.resolve(fileName).normalize();
    }

    @Transactional
    public void delete(Long id) {
        DigitalResource res = findById(id);
        deletePhysicalFile(res.getFilePath());
        resourceRepository.delete(res);
    }

    private void deletePhysicalFile(String dbPath) {
        if (dbPath == null) return;
        try {
            String fileName = Paths.get(dbPath).getFileName().toString();
            Files.deleteIfExists(uploadDir.resolve(fileName));
        } catch (IOException ignored) {}
    }

    private String getExtension(String filename) {
        int dot = filename.lastIndexOf('.');
        return (dot >= 0 && dot < filename.length() - 1) ? filename.substring(dot + 1) : "";
    }

    private Long findOrCreateAuthor(String name) {
        List<Long> ids = jdbcTemplate.query(
                "SELECT id FROM authors WHERE LOWER(name) = LOWER(?) LIMIT 1",
                (rs, rowNum) -> rs.getLong("id"), name);
        if (!ids.isEmpty()) return ids.get(0);

        KeyHolder kh = new GeneratedKeyHolder();
        jdbcTemplate.update(con -> {
            PreparedStatement ps = con.prepareStatement("INSERT INTO authors (name) VALUES (?)", Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, name);
            return ps;
        }, kh);
        return kh.getKey().longValue();
    }
}