package backend.ms_security.user.api;

import backend.ms_security.user.application.PhotoService;
import backend.ms_security.user.application.port.out.PhotoUpload;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/photos")
public class PhotoController {

    private final PhotoService photoService;

    public PhotoController(PhotoService photoService) {
        this.photoService = photoService;
    }

    @PostMapping("/upload")
    public ResponseEntity<?> uploadPhoto(@RequestParam("file") MultipartFile file) {
        PhotoUpload photo = new PhotoUpload(file.getOriginalFilename(), file.getContentType(), file.getSize(),
                file::getInputStream);
        String url = photoService.uploadPhoto(photo);
        return ResponseEntity.ok(Map.of("url", url));
    }

    @DeleteMapping("/delete")
    public ResponseEntity<?> deletePhoto(@RequestParam("url") String url) {
        photoService.deletePhoto(url);
        return ResponseEntity.ok(Map.of("message", "Foto eliminada correctamente"));
    }
}