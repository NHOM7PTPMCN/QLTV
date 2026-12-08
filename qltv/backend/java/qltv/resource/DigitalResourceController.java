package qltv.resource;

import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.Principal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/resources")
public class DigitalResourceController {

    private final DigitalResourceService resourceService;
    private final AccessLogRepository accessLogRepository;
    private final JdbcTemplate jdbcTemplate;

    public DigitalResourceController(DigitalResourceService resourceService,
                                     AccessLogRepository accessLogRepository,
                                     JdbcTemplate jdbcTemplate) {
        this.resourceService = resourceService;
        this.accessLogRepository = accessLogRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping
    public String index(@RequestParam(defaultValue = "") String q,
                        @RequestParam(required = false) Long categoryId,
                        @RequestParam(defaultValue = "") String format,
                        @RequestParam(defaultValue = "0") int page,
                        Authentication auth,
                        Model model) {
        boolean isStaff = auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN") || a.getAuthority().equals("ROLE_LIBRARIAN"));

        var data = resourceService.search(q, categoryId, format, !isStaff, page);

        Map<Long, Long> viewCounts = new HashMap<>();
        for (DigitalResource d : data.getContent()) {
            viewCounts.put(d.getId(), accessLogRepository.countByResourceId(d.getId()));
        }

        var authors = jdbcTemplate.queryForList("SELECT id, name FROM authors");
        var categories = jdbcTemplate.queryForList("SELECT id, name FROM categories");

        model.addAttribute("view", "resources");
        model.addAttribute("data", data);
        model.addAttribute("q", q);
        model.addAttribute("categoryId", categoryId);
        model.addAttribute("format", format);
        model.addAttribute("categories", categories);
        model.addAttribute("authorNames", toMap(authors));
        model.addAttribute("categoryNames", toMap(categories));
        model.addAttribute("viewCounts", viewCounts);
        return "index";
    }

    @PostMapping("/save")
    public String save(@RequestParam(required = false) Long id,
                       @RequestParam String title,
                       @RequestParam(required = false) String authorName,
                       @RequestParam(required = false) Long categoryId,
                       @RequestParam(required = false) String description,
                       @RequestParam(defaultValue = "true") boolean active,
                       @RequestParam(required = false) MultipartFile file,
                       RedirectAttributes ra) {
    	System.out.println(">>> DA VAO DUOC HAM SAVE: " + title);
        try {
            resourceService.save(id, title, authorName, categoryId, description, active, file);
            ra.addFlashAttribute("success", id == null ? "Tải lên tài liệu số thành công!" : "Cập nhật tài liệu số thành công!");
        } catch (Exception e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/resources";
    }
    
    @ExceptionHandler(org.springframework.web.multipart.MultipartException.class)
    public String handleMultipartError(Exception e, RedirectAttributes ra) {
        ra.addFlashAttribute("error", "Lỗi tải tệp lên: " + e.getMessage());
        return "redirect:/resources";
    }

    @GetMapping("/{id}/view")
    public ResponseEntity<Resource> viewFile(@PathVariable Long id, Principal principal) {
        return serveFile(id, principal, true);
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<Resource> downloadFile(@PathVariable Long id, Principal principal) {
        return serveFile(id, principal, false);
    }

    private ResponseEntity<Resource> serveFile(Long id, Principal principal, boolean inline) {
        try {
            DigitalResource res = resourceService.findById(id);
            Path path = resourceService.resolveFilePath(res);
            if (!Files.exists(path)) {
                return ResponseEntity.notFound().build();
            }
            resourceService.recordAccess(id, principal != null ? principal.getName() : null);

            Resource fileResource = new UrlResource(path.toUri());
            String contentType = Files.probeContentType(path);
            if (contentType == null) contentType = "application/octet-stream";

            String disposition = (inline ? "inline" : "attachment") + "; filename=\"" + path.getFileName().toString() + "\"";
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(contentType))
                    .header(HttpHeaders.CONTENT_DISPOSITION, disposition)
                    .body(fileResource);
        } catch (Exception e) {
            return ResponseEntity.internalServerError().build();
        }
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes ra) {
        try {
            resourceService.delete(id);
            ra.addFlashAttribute("success", "Đã xóa tài liệu số!");
        } catch (Exception e) {
            ra.addFlashAttribute("error", "Không thể xóa tài liệu số");
        }
        return "redirect:/resources";
    }

    @SuppressWarnings("rawtypes")
    private Map<Long, String> toMap(List rows) {
        Map<Long, String> map = new HashMap<>();
        for (Object obj : rows) {
            Map r = (Map) obj;
            map.put(((Number) r.get("id")).longValue(), (String) r.get("name"));
        }
        return map;
    }
}