package org.sopt.makers.operation.client.s3;

import java.io.IOException;
import org.springframework.web.multipart.MultipartFile;

public interface S3Service {
    String createPreSignedUrlForPutObject(String bucketName, String fileName);

    /** Content-Type을 서명에 포함한다. 업로드할 때 같은 Content-Type 헤더를 보내야 한다. */
    String createPreSignedUrlForPutObject(String bucketName, String fileName, String contentType);

    String getUrl(String bucketName, String fileName);

    void deleteFile(String bucketName, String fileName);

    String uploadImage(String directoryPath, MultipartFile image ,String bucketName) throws IOException;
}
