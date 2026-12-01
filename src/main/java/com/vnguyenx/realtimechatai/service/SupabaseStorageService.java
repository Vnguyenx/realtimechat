package com.vnguyenx.realtimechatai.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.UUID;

@Service
public class SupabaseStorageService {

    @Value("${supabase.url}")
    private String supabaseUrl;

    @Value("${supabase.service-role-key}")
    private String serviceRoleKey;

    @Value("${supabase.storage.bucket.avatars}")
    private String avatarsBucket;

    @Value("${supabase.storage.bucket.chat-images}")
    private String chatImagesBucket;

    private final RestClient restClient = buildClient();

    // Có timeout để không treo request khi Supabase chậm
    private static RestClient buildClient() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5_000);
        factory.setReadTimeout(20_000);
        return RestClient.builder().requestFactory(factory).build();
    }

    public String uploadAvatar(MultipartFile file) {
        return uploadFile(file, avatarsBucket);
    }

    public String uploadChatImage(MultipartFile file) {
        return uploadFile(file, chatImagesBucket);
    }

    // Logic upload DÙNG CHUNG cho mọi loại ảnh, chỉ khác bucket đích
    public String uploadFile(MultipartFile file, String bucket) {
        String contentType = file.getContentType();
        if (contentType == null) {
            throw new IllegalArgumentException("Không xác định được loại file");
        }

        // Tên file duy nhất; đuôi file suy ra từ content-type đã kiểm tra, không lấy từ tên client gửi
        String fileName = UUID.randomUUID() + extensionFor(contentType);

        // Cấu trúc chuẩn: {supabaseUrl}/storage/v1/object/{bucket}/{tên file}
        String uploadUrl = supabaseUrl + "/storage/v1/object/" + bucket + "/" + fileName;

        try {
            restClient.post()
                    .uri(uploadUrl)
                    .header("Authorization", "Bearer " + serviceRoleKey)
                    .header("apikey", serviceRoleKey)
                    .contentType(MediaType.parseMediaType(contentType))
                    .body(file.getBytes())
                    .retrieve()
                    .toBodilessEntity();
        } catch (IOException e) {
            throw new IllegalArgumentException("Lỗi đọc file");
        } catch (RestClientException e) {
            // Không đưa chi tiết lỗi của Supabase ra cho client
            throw new IllegalArgumentException("Không tải được ảnh lên, vui lòng thử lại sau");
        }

        // Bucket là Public nên URL truy cập có cấu trúc cố định
        return supabaseUrl + "/storage/v1/object/public/" + bucket + "/" + fileName;
    }

    private String extensionFor(String contentType) {
        return switch (contentType.toLowerCase()) {
            case "image/jpeg" -> ".jpg";
            case "image/png" -> ".png";
            case "image/webp" -> ".webp";
            default -> "";
        };
    }
}