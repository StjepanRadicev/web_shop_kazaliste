package com.ecommerce.project.service;

import com.cloudinary.Cloudinary;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class FileServiceImpl implements FileService {

    private final Cloudinary cloudinary;

    public FileServiceImpl(Cloudinary cloudinary) {
        this.cloudinary = cloudinary;
    }

    @Override
    public String uploadImage(String path, MultipartFile file) throws IOException {

        Map<String, Object> options = new HashMap<>();
        options.put("folder", "theatre/performances");
        options.put("resource_type", "image");

        Map<?, ?> uploadResult = cloudinary.uploader().upload(
                file.getBytes(),
                options
        );

        return (String) uploadResult.get("secure_url");
    }


    @Override
    public void deleteImage(String imageUrl) throws IOException {

        if (imageUrl == null || imageUrl.isBlank()) {
            return;
        }

        String marker = "/image/upload/";
        int markerIndex = imageUrl.indexOf(marker);

        if (markerIndex == -1) {
            throw new IOException("Neispravan Cloudinary URL.");
        }

        String imagePath = imageUrl.substring(markerIndex + marker.length());

        // Ukloni verziju, npr. v1234567890/
        imagePath = imagePath.replaceFirst("^v\\d+/", "");

        // Ukloni ekstenziju datoteke
        int lastDot = imagePath.lastIndexOf(".");
        if (lastDot != -1) {
            imagePath = imagePath.substring(0, lastDot);
        }

        Map<String, Object> result = cloudinary.uploader().destroy(
                imagePath,
                Map.of("resource_type", "image", "invalidate", true)
        );

        if (!"ok".equals(result.get("result"))) {
            throw new IOException(
                    "Brisanje fotografije na Cloudinaryju nije uspjelo: "
                            + result.get("result")
            );
        }
    }
}