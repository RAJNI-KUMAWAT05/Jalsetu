package com.jalsetu.report;

import com.jalsetu.common.BadRequestException;
import com.jalsetu.common.ResourceNotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Set;
import java.util.UUID;

@Service
public class FileStorageService {

    private static final Set<String> ALLOWED_TYPES = Set.of(
            "image/jpeg", "image/jpg", "image/png", "image/webp"
    );
    private static final long MAX_FILE_SIZE_BYTES = 5L * 1024L * 1024L;
    private static final long MAX_VIDEO_SIZE_BYTES = 30L * 1024L * 1024L;

    private final Path uploadRoot;

    public FileStorageService(@Value("${app.upload.dir}") String uploadDir) throws IOException {
        this.uploadRoot = Paths.get(uploadDir).toAbsolutePath().normalize();
        Files.createDirectories(this.uploadRoot);
    }

    public StoredFile storeImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Image file must not be empty");
        }
        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new BadRequestException("File exceeds maximum allowed size of 5 MB");
        }
        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_TYPES.contains(contentType.toLowerCase())) {
            throw new BadRequestException("Only JPEG, PNG, and WebP images are allowed");
        }

        byte[] header = new byte[12];
        int bytesRead;
        try (InputStream is = file.getInputStream()) {
            bytesRead = is.read(header);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read uploaded file", ex);
        }

        String detectedExt = detectImageExtension(header, bytesRead);
        if (detectedExt == null) {
            throw new BadRequestException("Invalid image file signature. Only genuine JPEG, PNG, and WebP files are accepted.");
        }

        String safeFileName = UUID.randomUUID() + detectedExt;
        Path target = uploadRoot.resolve(safeFileName).normalize();
        if (!target.startsWith(uploadRoot)) {
            throw new BadRequestException("Invalid file path");
        }

        try (InputStream is = file.getInputStream()) {
            Files.copy(is, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to store uploaded file", ex);
        }

        String originalName = file.getOriginalFilename() != null ? file.getOriginalFilename() : safeFileName;
        return new StoredFile(safeFileName, originalName, contentType, file.getSize(), target.toString());
    }

    public StoredFile storeMedia(MultipartFile file) {
        String type = file == null || file.getContentType() == null ? "" : file.getContentType().toLowerCase();
        return type.startsWith("video/") ? storeVideo(file) : storeImage(file);
    }

    public StoredFile storeVideo(MultipartFile file) {
        if (file == null || file.isEmpty()) throw new BadRequestException("Video file must not be empty");
        if (file.getSize() > MAX_VIDEO_SIZE_BYTES) throw new BadRequestException("Video exceeds maximum allowed size of 30 MB");
        String type = file.getContentType() == null ? "" : file.getContentType().toLowerCase();
        if (!Set.of("video/mp4", "video/webm", "video/quicktime").contains(type))
            throw new BadRequestException("Only MP4, WebM, and MOV videos are allowed");
        byte[] header = new byte[12]; int n;
        try (InputStream in=file.getInputStream()) { n=in.read(header); }
        catch(IOException ex){ throw new IllegalStateException("Failed to read uploaded video",ex); }
        String ext = null;
        if (n >= 12 && header[4]=='f' && header[5]=='t' && header[6]=='y' && header[7]=='p') ext=".mp4";
        else if(n >= 4 && header[0]==0x1A && header[1]==0x45 && header[2]==(byte)0xDF && header[3]==(byte)0xA3) ext=".webm";
        if(ext==null) throw new BadRequestException("Invalid video file signature; accepted formats are MP4 and WebM");
        String name=UUID.randomUUID()+ext; Path target=uploadRoot.resolve(name).normalize();
        try(InputStream in=file.getInputStream()){ Files.copy(in,target,StandardCopyOption.REPLACE_EXISTING); }
        catch(IOException ex){ throw new IllegalStateException("Failed to store uploaded video",ex); }
        String original=file.getOriginalFilename()!=null?file.getOriginalFilename():name;
        return new StoredFile(name,original,type,file.getSize(),target.toString());
    }

    private String detectImageExtension(byte[] h, int len) {
        if (len >= 3 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF) {
            return ".jpg";
        }
        if (len >= 8 && (h[0] & 0xFF) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G'
                && h[4] == 0x0D && h[5] == 0x0A && h[6] == 0x1A && h[7] == 0x0A) {
            return ".png";
        }
        if (len >= 12 && h[0] == 'R' && h[1] == 'I' && h[2] == 'F' && h[3] == 'F'
                && h[8] == 'W' && h[9] == 'E' && h[10] == 'B' && h[11] == 'P') {
            return ".webp";
        }
        return null;
    }

    public Resource loadAsResource(String fileName) {
        try {
            Path filePath = uploadRoot.resolve(fileName).normalize();
            if (!filePath.startsWith(uploadRoot)) {
                throw new BadRequestException("Invalid file name");
            }
            Resource resource = new UrlResource(filePath.toUri());
            if (!resource.exists() || !resource.isReadable()) {
                throw new ResourceNotFoundException("File not found: " + fileName);
            }
            return resource;
        } catch (MalformedURLException ex) {
            throw new BadRequestException("Invalid file URL");
        }
    }

    public record StoredFile(
            String fileName,
            String originalFileName,
            String contentType,
            long fileSize,
            String storagePath
    ) {}
}
