package com.quantumtrace.storage.service;

import com.quantumtrace.common.exception.ResourceNotFoundException;
import com.quantumtrace.common.exception.StorageException;
import io.minio.GetObjectArgs;
import io.minio.MinioClient;
import io.minio.ObjectWriteResponse;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.StatObjectArgs;
import io.minio.errors.ErrorResponseException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.Set;

@Service
public class MinioObjectStorageService implements ObjectStorageService {

    private static final Logger log = LoggerFactory.getLogger(MinioObjectStorageService.class);
    private static final Set<String> NOT_FOUND_CODES = Set.of("NoSuchKey", "NoSuchObject", "NoSuchBucket");

    private final MinioClient minioClient;

    public MinioObjectStorageService(MinioClient minioClient) {
        this.minioClient = minioClient;
    }

    @Override
    public StoredObject upload(String bucket, String objectKey, byte[] content, String contentType) {
        validateBucketAndKey(bucket, objectKey);
        if (content == null) {
            throw new IllegalArgumentException("Object content must not be null");
        }
        String resolvedContentType = (contentType == null || contentType.isBlank())
                ? "application/octet-stream"
                : contentType;

        try (InputStream stream = new ByteArrayInputStream(content)) {
            ObjectWriteResponse response = minioClient.putObject(
                    PutObjectArgs.builder()
                            .bucket(bucket)
                            .object(objectKey)
                            .stream(stream, content.length, -1)
                            .contentType(resolvedContentType)
                            .build()
            );
            log.debug("Uploaded object '{}/{}' ({} bytes)", bucket, objectKey, content.length);
            return new StoredObject(bucket, objectKey, content.length, response.etag(), resolvedContentType);
        } catch (Exception ex) {
            throw new StorageException("Failed to upload object '" + objectKey + "' to bucket '" + bucket + "'", ex);
        }
    }

    @Override
    public byte[] download(String bucket, String objectKey) {
        validateBucketAndKey(bucket, objectKey);
        try (InputStream stream = minioClient.getObject(
                GetObjectArgs.builder()
                        .bucket(bucket)
                        .object(objectKey)
                        .build()
        )) {
            byte[] bytes = stream.readAllBytes();
            log.debug("Downloaded object '{}/{}' ({} bytes)", bucket, objectKey, bytes.length);
            return bytes;
        } catch (ErrorResponseException ex) {
            if (isNotFound(ex)) {
                throw new ResourceNotFoundException("Evidence object not found: " + bucket + "/" + objectKey);
            }
            throw new StorageException("Failed to download object '" + objectKey + "' from bucket '" + bucket + "'", ex);
        } catch (Exception ex) {
            throw new StorageException("Failed to download object '" + objectKey + "' from bucket '" + bucket + "'", ex);
        }
    }

    @Override
    public boolean exists(String bucket, String objectKey) {
        validateBucketAndKey(bucket, objectKey);
        try {
            minioClient.statObject(
                    StatObjectArgs.builder()
                            .bucket(bucket)
                            .object(objectKey)
                            .build()
            );
            return true;
        } catch (ErrorResponseException ex) {
            if (isNotFound(ex)) {
                return false;
            }
            throw new StorageException("Failed to check existence of object '" + objectKey + "' in bucket '" + bucket + "'", ex);
        } catch (Exception ex) {
            throw new StorageException("Failed to check existence of object '" + objectKey + "' in bucket '" + bucket + "'", ex);
        }
    }

    @Override
    public void delete(String bucket, String objectKey) {
        validateBucketAndKey(bucket, objectKey);
        try {
            minioClient.removeObject(
                    RemoveObjectArgs.builder()
                            .bucket(bucket)
                            .object(objectKey)
                            .build()
            );
            log.debug("Deleted object '{}/{}'", bucket, objectKey);
        } catch (ErrorResponseException ex) {
            if (isNotFound(ex)) {
                log.debug("Object '{}/{}' already absent during delete", bucket, objectKey);
                return;
            }
            throw new StorageException("Failed to delete object '" + objectKey + "' from bucket '" + bucket + "'", ex);
        } catch (Exception ex) {
            throw new StorageException("Failed to delete object '" + objectKey + "' from bucket '" + bucket + "'", ex);
        }
    }

    private void validateBucketAndKey(String bucket, String objectKey) {
        if (bucket == null || bucket.isBlank()) {
            throw new IllegalArgumentException("Bucket name must not be blank");
        }
        if (objectKey == null || objectKey.isBlank()) {
            throw new IllegalArgumentException("Object key must not be blank");
        }
    }

    private boolean isNotFound(ErrorResponseException ex) {
        return ex.errorResponse() != null && NOT_FOUND_CODES.contains(ex.errorResponse().code());
    }
}
